package pl.piomin.services.myaward.shared.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.EndSessionFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import org.publicvalue.multiplatform.oidc.types.remote.AccessTokenResponse
import org.publicvalue.multiplatform.oidc.types.remote.ErrorResponse
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalSerializationApi::class)
class OidcAuthClientTest {
    private val config =
        AuthConfig(
            issuer = "https://issuer.test/realms/myaward",
            clientId = "myaward-customer",
            redirectUri = "pl.example.customer://oauth/callback",
            requiredRole = Role.CUSTOMER,
        )

    private class FakeFlows(
        val login: suspend () -> AccessTokenResponse = { error("login not scripted") },
        val logout: suspend (String?) -> Unit = {},
    ) : CodeAuthFlowFactory {
        var logoutIdTokens = mutableListOf<String?>()

        override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow =
            object : CodeAuthFlow {
                override suspend fun getAccessToken(
                    configureAuthUrl: (URLBuilder.() -> Unit)?,
                    configureTokenExchange: (HttpRequestBuilder.() -> Unit)?,
                ): AccessTokenResponse = login()

                override suspend fun startLogin(configureAuthUrl: (URLBuilder.() -> Unit)?): AuthCodeRequest = error("unused")

                override suspend fun canContinueLogin(): Boolean = false

                override suspend fun continueLogin(configureTokenExchange: (HttpRequestBuilder.() -> Unit)?): AccessTokenResponse =
                    error("unused")
            }

        override fun createEndSessionFlow(client: OpenIdConnectClient): EndSessionFlow =
            object : EndSessionFlow {
                override suspend fun endSession(
                    idToken: String?,
                    configureEndSessionUrl: (URLBuilder.() -> Unit)?,
                ) {
                    logoutIdTokens += idToken
                    logout(idToken)
                }

                override suspend fun startLogout(
                    idToken: String?,
                    configureEndSessionUrl: (URLBuilder.() -> Unit)?,
                ) = error("unused")

                override suspend fun canContinueLogout(): Boolean = false

                override suspend fun continueLogout() = error("unused")
            }
    }

    private fun response(
        access: String = "access-1",
        id: String? = "id-1",
        refresh: String? = "refresh-1",
        expiresIn: Int? = 300,
    ) = AccessTokenResponse(
        access_token = access,
        id_token = id,
        refresh_token = refresh,
        expires_in = expiresIn,
        received_at = 1_000,
    )

    private fun TestScope.client(
        flows: CodeAuthFlowFactory = FakeFlows(),
        store: FakeTokenStore = FakeTokenStore(),
        http: HttpClient = httpClient { respond("", HttpStatusCode.NotFound) },
    ) = OidcAuthClient(config, flows, store, StandardTestDispatcher(testScheduler), http)

    private fun httpClient(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): HttpClient =
        HttpClient(MockEngine(handler)) {
            // Same settings as the library default client, so error bodies without optional fields parse.
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                    },
                )
            }
        }

    // ---- sign-in ----

    @Test
    fun `a completed browser flow maps to tokens with the refresh token and expiry`() = runTest {
        val outcome = client(FakeFlows(login = { response() })).signIn()

        assertEquals(AuthOutcome.Success(Tokens("access-1", "id-1", 1_300, "refresh-1")), outcome)
    }

    @Test
    fun `a closed browser is Cancelled`() = runTest {
        val outcome = client(FakeFlows(login = { throw OpenIdConnectException.AuthenticationCancelled() })).signIn()

        assertEquals(AuthOutcome.Cancelled, outcome)
    }

    @Test
    fun `failures map to the stable codes`() = runTest {
        val cases: List<Pair<Throwable, String>> =
            listOf(
                OpenIdConnectException.AuthenticationFailure("access_denied") to "access_denied",
                OpenIdConnectException.AuthenticationFailure("Invalid state") to "invalid_response",
                OpenIdConnectException.DiscoveryFailure("no discovery", null) to "network",
                OpenIdConnectException.TechnicalFailure("x", IOException("down")) to "network",
                OpenIdConnectException.TechnicalFailure("x", IllegalStateException("odd")) to "unknown",
                OpenIdConnectException.TechnicalFailure("x", null) to "unknown",
                OpenIdConnectException.InvalidConfiguration("bad") to "unknown",
                OpenIdConnectException.InvalidUrl("u") to "invalid_response",
                OpenIdConnectException.UnsupportedFormat("f") to "invalid_response",
                tokenFailure(400, ErrorResponse.Error.invalid_grant) to "access_denied",
                tokenFailure(400, ErrorResponse.Error.invalid_request) to "invalid_response",
                tokenFailure(400, null) to "invalid_response",
                tokenFailure(503, null) to "network",
                IOException("socket") to "network",
                IllegalStateException("boom") to "unknown",
            )
        for ((failure, code) in cases) {
            val outcome = client(FakeFlows(login = { throw failure })).signIn()

            assertEquals(AuthOutcome.Failed(code), outcome, "for ${failure::class.simpleName}")
        }
    }

    @Test
    fun `coroutine cancellation is not swallowed`() = runTest {
        assertFailsWith<CancellationException> {
            client(FakeFlows(login = { throw CancellationException("stop") })).signIn()
        }
    }

    // ---- refresh ----

    private val discovery =
        """{"issuer":"https://issuer.test/realms/myaward",
        |"authorization_endpoint":"https://issuer.test/auth","token_endpoint":"https://issuer.test/token",
        |"end_session_endpoint":"https://issuer.test/logout"}""".trimMargin()

    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun tokenServer(token: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): HttpClient =
        httpClient { request ->
            if (request.method == HttpMethod.Get && request.url.encodedPath.endsWith("/.well-known/openid-configuration")) {
                respond(discovery, HttpStatusCode.OK, json)
            } else {
                token(request)
            }
        }

    private fun formOf(request: HttpRequestData): Parameters = (request.body as FormDataContent).formData

    @Test
    fun `refresh posts the stored refresh token and merges the response with the stored tokens`() = runTest {
        var form = Parameters.Empty
        val http =
            tokenServer { request ->
                form = formOf(request)
                respond("""{"access_token":"access-2","expires_in":300}""", HttpStatusCode.OK, json)
            }
        val stored = Tokens("access-1", "id-1", 1, "refresh-1")

        val outcome = client(store = FakeTokenStore(stored), http = http).refresh()

        val success = assertIs<AuthOutcome.Success>(outcome)
        assertEquals("access-2", success.tokens.accessToken)
        assertEquals("id-1", success.tokens.idToken, "id token kept when the response carries none")
        assertEquals("refresh-1", success.tokens.refreshToken, "refresh token kept when the response carries none")
        assertTrue(success.tokens.expiresAtEpochSeconds >= 300)
        assertEquals("refresh_token", form["grant_type"])
        assertEquals("myaward-customer", form["client_id"])
        assertEquals("refresh-1", form["refresh_token"])
    }

    @Test
    fun `refresh takes over a rotated refresh token`() = runTest {
        val http =
            tokenServer {
                respond("""{"access_token":"a2","refresh_token":"refresh-2","expires_in":60}""", HttpStatusCode.OK, json)
            }

        val outcome = client(store = FakeTokenStore(Tokens("a1", null, 1, "refresh-1")), http = http).refresh()

        assertEquals("refresh-2", assertIs<AuthOutcome.Success>(outcome).tokens.refreshToken)
    }

    @Test
    fun `refresh with no stored session or no refresh token fails without a request`() = runTest {
        var requests = 0
        val http = httpClient {
            requests++
            respond("", HttpStatusCode.NotFound)
        }

        val none = client(store = FakeTokenStore(), http = http).refresh()
        val noRefresh = client(store = FakeTokenStore(Tokens("a", null, 1)), http = http).refresh()

        assertEquals(AuthOutcome.Failed("access_denied"), none)
        assertEquals(AuthOutcome.Failed("access_denied"), noRefresh)
        assertEquals(0, requests)
    }

    @Test
    fun `a rejected refresh token is access_denied and a provider outage is network`() = runTest {
        val stored = FakeTokenStore(Tokens("a", null, 1, "r"))
        val rejected =
            tokenServer { respond("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest, json) }
        val outage = tokenServer { respond("", HttpStatusCode.ServiceUnavailable) }
        val unreachable = httpClient { throw IOException("no route") }

        assertEquals(AuthOutcome.Failed("access_denied"), client(store = stored, http = rejected).refresh())
        assertEquals(AuthOutcome.Failed("network"), client(store = stored, http = outage).refresh())
        assertEquals(AuthOutcome.Failed("network"), client(store = stored, http = unreachable).refresh())
    }

    // ---- sign-out ----

    @Test
    fun `sign-out sends the id token from this session even after the store was cleared`() = runTest {
        val flows = FakeFlows(login = { response() })
        val subject = client(flows)
        subject.signIn()

        subject.signOut()

        assertEquals(listOf<String?>("id-1"), flows.logoutIdTokens)
    }

    @Test
    fun `sign-out falls back to the stored id token after a restart`() = runTest {
        val flows = FakeFlows()
        val subject = client(flows, FakeTokenStore(Tokens("a", "stored-id", 1, "r")))

        subject.signOut()

        assertEquals(listOf<String?>("stored-id"), flows.logoutIdTokens)
    }

    @Test
    fun `sign-out sends the hint given by the caller when nothing is stored and nothing is in memory`() = runTest {
        val flows = FakeFlows()

        client(flows).signOut("hint-from-caller")

        assertEquals(listOf<String?>("hint-from-caller"), flows.logoutIdTokens)
    }

    @Test
    fun `sign-out without any id token still ends the session`() = runTest {
        val flows = FakeFlows()

        client(flows).signOut()

        assertEquals(listOf<String?>(null), flows.logoutIdTokens)
    }

    @Test
    fun `sign-out never throws for provider or browser failures but propagates cancellation`() = runTest {
        client(FakeFlows(logout = { throw OpenIdConnectException.AuthenticationCancelled() })).signOut()
        client(FakeFlows(logout = { throw IOException("offline") })).signOut()
        assertFailsWith<CancellationException> {
            client(FakeFlows(logout = { throw CancellationException("stop") })).signOut()
        }
    }

    @Test
    fun `sign-out survives a failing token store`() = runTest {
        val broken = object : TokenStore {
            override suspend fun load(): Tokens? = throw IllegalStateException("keystore")

            override suspend fun save(tokens: Tokens) = Unit

            override suspend fun clear() = Unit
        }
        val flows = FakeFlows()

        OidcAuthClient(config, flows, broken, StandardTestDispatcher(testScheduler)).signOut()

        assertNull(flows.logoutIdTokens.single())
    }

    private fun tokenFailure(
        status: Int,
        error: ErrorResponse.Error?,
    ) = OpenIdConnectException.UnsuccessfulTokenRequest(
        message = "failed",
        statusCode = HttpStatusCode.fromValue(status),
        errorResponse = error?.let { ErrorResponse(it, null, null, null) },
        cause = RuntimeException("http"),
    )
}
