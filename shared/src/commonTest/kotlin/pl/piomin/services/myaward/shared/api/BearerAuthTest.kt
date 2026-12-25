package pl.piomin.services.myaward.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.Tokens
import pl.piomin.services.myaward.shared.fakes.FakeAuthClient
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class BearerAuthTest {
    private val oldTokens = Tokens("old-access", null, 0, "old-refresh")
    private val newTokens = Tokens("new-access", null, 0, "new-refresh")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private class Rig(
        val client: HttpClient,
        val seen: MutableList<HttpRequestData>,
        val signedOut: IntArray,
    ) {
        val authorizations: List<String?> get() = seen.map { it.headers[HttpHeaders.Authorization] }
    }

    private fun rig(
        store: FakeTokenStore,
        auth: FakeAuthClient,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Rig {
        val seen = mutableListOf<HttpRequestData>()
        val signedOut = intArrayOf(0)
        val engine = MockEngine { request ->
            seen += request
            handler(request)
        }
        val client = ApiClientFactory.create(BASE_URL, engine) {
            installBearerAuth(BASE_URL, store, auth) { signedOut[0]++ }
        }
        return Rig(client, seen, signedOut)
    }

    /** 401 for the old token, 200 for the new one. */
    private val acceptNewTokenOnly: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { request ->
        if (request.headers[HttpHeaders.Authorization] == "Bearer new-access") {
            respond("{}", HttpStatusCode.OK, json)
        } else {
            respond("", HttpStatusCode.Unauthorized)
        }
    }

    @Test
    fun `a stored access token is sent as a bearer on every request`() = runTest {
        val r = rig(FakeTokenStore(oldTokens), FakeAuthClient()) { respond("{}", HttpStatusCode.OK, json) }

        r.client.get("$BASE_URL/api/me")
        r.client.get("$BASE_URL/api/other")

        assertEquals(listOf("Bearer old-access", "Bearer old-access"), r.authorizations)
    }

    @Test
    fun `a 401 refreshes exactly once retries with the new token and saves it`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Success(newTokens)))
        val r = rig(store, auth, acceptNewTokenOnly)

        val response = r.client.get("$BASE_URL/api/me")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1, auth.refreshCalls)
        assertEquals(listOf("Bearer old-access", "Bearer new-access"), r.authorizations)
        assertEquals(newTokens, store.load())
        assertEquals(0, r.signedOut[0])
    }

    @Test
    fun `after a refresh the next request already uses the new token without refreshing again`() = runTest {
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Success(newTokens)))
        val r = rig(FakeTokenStore(oldTokens), auth, acceptNewTokenOnly)

        r.client.get("$BASE_URL/api/me")
        r.client.get("$BASE_URL/api/me")

        assertEquals(1, auth.refreshCalls)
        assertEquals("Bearer new-access", r.authorizations.last())
    }

    @Test
    fun `a failing refresh clears the store signs out once and surfaces Unauthorized`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("access_denied")))
        val r = rig(store, auth) { respond("", HttpStatusCode.Unauthorized) }

        val failure = assertFailsWith<ApiException> { r.client.get("$BASE_URL/api/me") }

        assertIs<ApiError.Unauthorized>(failure.error)
        assertEquals(1, auth.refreshCalls)
        assertEquals(1, r.signedOut[0])
        assertNull(store.load())
        assertEquals(1, r.seen.size, "no retry after a failed refresh")
    }

    @Test
    fun `a refresh that was cancelled by the user also signs out`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Cancelled))
        val r = rig(store, auth) { respond("", HttpStatusCode.Unauthorized) }

        assertFailsWith<ApiException> { r.client.get("$BASE_URL/api/me") }

        assertEquals(1, r.signedOut[0])
        assertNull(store.load())
    }

    @Test
    fun `a refresh that throws is treated as a failed refresh`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val throwing = object : pl.piomin.services.myaward.shared.auth.AuthClient {
            var calls = 0

            override suspend fun signIn(): AuthOutcome = AuthOutcome.Cancelled

            override suspend fun refresh(): AuthOutcome {
                calls++
                throw IllegalStateException("boom")
            }

            override suspend fun signOut(idTokenHint: String?) = Unit
        }
        val signedOut = intArrayOf(0)
        val engine = MockEngine { respond("", HttpStatusCode.Unauthorized) }
        val client = ApiClientFactory.create(BASE_URL, engine) {
            installBearerAuth(BASE_URL, store, throwing) { signedOut[0]++ }
        }

        assertFailsWith<ApiException> { client.get("$BASE_URL/api/me") }

        assertEquals(1, throwing.calls)
        assertEquals(1, signedOut[0])
        assertNull(store.load())
    }

    @Test
    fun `a refresh that only failed on the network keeps the session`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("network")))
        val r = rig(store, auth) { respond("", HttpStatusCode.Unauthorized) }

        // Not a 401: the caller must be able to tell "retry later" from "the session was rejected".
        assertFailsWith<RefreshUnavailableException> { r.client.get("$BASE_URL/api/me") }

        assertEquals(oldTokens, store.load())
        assertEquals(0, r.signedOut[0])
        assertEquals(1, r.seen.size, "no retry without a new token")
    }

    @Test
    fun `a refresh that could not read the token store keeps the session like a network failure`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("store_unavailable")))
        val r = rig(store, auth) { respond("", HttpStatusCode.Unauthorized) }

        assertFailsWith<RefreshUnavailableException> { r.client.get("$BASE_URL/api/me") }

        assertEquals(oldTokens, store.load())
        assertEquals(0, r.signedOut[0])
        assertEquals(1, r.seen.size, "no retry without a new token")
    }

    @Test
    fun `a refresh that failed on the network does not surface as Unauthorized`() = runTest {
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("network")))
        val r = rig(FakeTokenStore(oldTokens), auth) { respond("", HttpStatusCode.Unauthorized) }

        val failure = runCatching { r.client.get("$BASE_URL/api/me") }.exceptionOrNull()

        assertIs<RefreshUnavailableException>(failure)
    }

    @Test
    fun `a second 401 after a successful refresh surfaces Unauthorized without another refresh`() = runTest {
        val store = FakeTokenStore(oldTokens)
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Success(newTokens)))
        val r = rig(store, auth) { respond("", HttpStatusCode.Unauthorized) }

        val failure = assertFailsWith<ApiException> { r.client.get("$BASE_URL/api/me") }

        assertIs<ApiError.Unauthorized>(failure.error)
        assertEquals(1, auth.refreshCalls)
        assertEquals(2, r.seen.size, "one original request and one retry, no loop")
    }

    @Test
    fun `with no stored tokens the request has no header and a 401 does not refresh`() = runTest {
        val auth = FakeAuthClient()
        val r = rig(FakeTokenStore(), auth) { respond("", HttpStatusCode.Unauthorized) }

        val failure = assertFailsWith<ApiException> { r.client.get("$BASE_URL/api/me") }

        assertIs<ApiError.Unauthorized>(failure.error)
        assertEquals(listOf<String?>(null), r.authorizations)
        assertEquals(0, auth.refreshCalls)
        assertEquals(0, r.signedOut[0])
    }

    @Test
    fun `the token is not sent to a host other than the API`() = runTest {
        val r = rig(FakeTokenStore(oldTokens), FakeAuthClient()) { respond("{}", HttpStatusCode.OK, json) }

        r.client.get("https://other.example.test/anything")

        assertEquals(listOf<String?>(null), r.authorizations)
    }

    @Test
    fun `a failing store clear during sign-out still signals the sign-out`() = runTest {
        val failingStore = object : pl.piomin.services.myaward.shared.auth.TokenStore {
            override suspend fun load(): Tokens? = oldTokens

            override suspend fun save(tokens: Tokens) = Unit

            override suspend fun clear() = throw IllegalStateException("keystore")
        }
        val auth = FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("access_denied")))
        val signedOut = intArrayOf(0)
        val client = ApiClientFactory.create(BASE_URL, MockEngine { respond("", HttpStatusCode.Unauthorized) }) {
            installBearerAuth(BASE_URL, failingStore, auth) { signedOut[0]++ }
        }

        assertFailsWith<ApiException> { client.get("$BASE_URL/api/me") }

        assertEquals(1, signedOut[0])
    }

    private companion object {
        const val BASE_URL = "http://api.test"
    }
}
