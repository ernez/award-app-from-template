package pl.piomin.services.myaward.shared.session

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import pl.piomin.services.myaward.api.generated.apis.MeApi
import pl.piomin.services.myaward.shared.api.ApiClientFactory
import pl.piomin.services.myaward.shared.api.ApiMeRepository
import pl.piomin.services.myaward.shared.api.installBearerAuth
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.Tokens
import pl.piomin.services.myaward.shared.auth.unsignedJwt
import pl.piomin.services.myaward.shared.fakes.FakeAuthClient
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * [SessionViewModel] over the real [ApiMeRepository] and [installBearerAuth] with a mock server
 * (WR-02): what a failed refresh does to the stored session must be decided consistently by the
 * two layers. Only the identity provider ([FakeAuthClient]) and the server (MockEngine) are faked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionRefreshIntegrationTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val expired = Tokens(accessJwt("expired"), "id-token", 0, "refresh-1")
    private val renewed = Tokens(accessJwt("renewed"), "id-token", 0, "refresh-2")

    private fun accessJwt(marker: String) = unsignedJwt("""{"marker":"$marker","realm_access":{"roles":["customer"]}}""")

    private class Rig(
        val auth: FakeAuthClient,
        val store: FakeTokenStore,
        val requests: MutableList<HttpRequestData>,
        val signedOutSignals: IntArray,
        val vm: SessionViewModel,
    )

    /** The API accepts only the renewed access token; every other bearer gets 401. */
    private fun TestScope.rig(
        auth: FakeAuthClient,
        stored: Tokens? = expired,
    ): Rig {
        val store = FakeTokenStore(stored)
        val requests = mutableListOf<HttpRequestData>()
        val signedOutSignals = intArrayOf(0)
        val engine =
            MockEngine { request ->
                requests += request
                if (request.headers[HttpHeaders.Authorization] == "Bearer ${renewed.accessToken}") {
                    respond("""{"subject":"s-1","displayName":"Ana","roles":["customer"]}""", HttpStatusCode.OK, json)
                } else {
                    respond("", HttpStatusCode.Unauthorized)
                }
            }
        val client =
            ApiClientFactory.create(BASE_URL, engine) {
                installBearerAuth(BASE_URL, store, auth) { signedOutSignals[0]++ }
            }
        val vm =
            SessionViewModel(
                auth,
                store,
                ApiMeRepository(MeApi(BASE_URL, client)),
                RoleGate(Role.CUSTOMER),
                StandardTestDispatcher(testScheduler),
            )
        return Rig(auth, store, requests, signedOutSignals, vm)
    }

    @Test
    fun `an expired token that refreshes restores the session with the renewed tokens`() = runTest {
        val r = rig(FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Success(renewed))))

        r.vm.restore()
        r.vm.settled()

        assertIs<SessionState.SignedIn>(r.vm.state.value)
        assertEquals(renewed, r.store.load())
        assertEquals(1, r.auth.refreshCalls)
        assertEquals(0, r.signedOutSignals[0])
    }

    @Test
    fun `a refresh that failed only on the network keeps the stored session and shows a retryable failure`() = runTest {
        val r = rig(FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("network"))))

        r.vm.restore()
        r.vm.settled()

        assertEquals(SessionState.Failed("network"), r.vm.state.value)
        assertEquals(expired, r.store.load(), "the refresh token must survive an outage")
        assertEquals(0, r.signedOutSignals[0])
        assertEquals(0, r.auth.signInCalls, "no browser round trip")
    }

    @Test
    fun `after the network failure a retry succeeds without the browser once the provider is back`() = runTest {
        val r =
            rig(
                FakeAuthClient(
                    refreshOutcomes = listOf(AuthOutcome.Failed("network"), AuthOutcome.Success(renewed)),
                ),
            )
        r.vm.restore()
        r.vm.settled()
        assertEquals(SessionState.Failed("network"), r.vm.state.value)

        r.vm.restore()
        r.vm.settled()

        assertIs<SessionState.SignedIn>(r.vm.state.value)
        assertEquals(renewed, r.store.load())
        assertEquals(0, r.auth.signInCalls)
    }

    @Test
    fun `a refresh token the provider rejects ends the session and clears the store`() = runTest {
        val r = rig(FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("access_denied"))))

        r.vm.restore()
        r.vm.settled()

        assertEquals(SessionState.Failed("unauthorized"), r.vm.state.value)
        assertNull(r.store.load())
        assertEquals(1, r.signedOutSignals[0])
    }

    @Test
    fun `a rejected token with nothing to refresh with ends the session`() = runTest {
        val r = rig(FakeAuthClient(refreshOutcomes = listOf(AuthOutcome.Failed("access_denied"))), stored = expired.copy(refreshToken = null))

        r.vm.restore()
        r.vm.settled()

        assertEquals(SessionState.Failed("unauthorized"), r.vm.state.value)
        assertNull(r.store.load())
    }

    /**
     * The mock engine answers on its own dispatcher, so the test scheduler cannot be advanced to
     * idle; wait for the state to leave SigningIn instead (runTest keeps processing meanwhile).
     */
    private suspend fun SessionViewModel.settled(): SessionState = state.first { it != SessionState.SigningIn }

    private companion object {
        const val BASE_URL = "http://api.test"
    }
}
