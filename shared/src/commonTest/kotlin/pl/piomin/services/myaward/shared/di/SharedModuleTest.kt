package pl.piomin.services.myaward.shared.di

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.EndSessionFlow
import pl.piomin.services.myaward.shared.api.ApiError
import pl.piomin.services.myaward.shared.api.ApiResult
import pl.piomin.services.myaward.shared.api.MeRepository
import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthConfig
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.OidcAuthClient
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.auth.Tokens
import pl.piomin.services.myaward.shared.auth.jwtWithRoles
import pl.piomin.services.myaward.shared.fakes.FakeAuthClient
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import pl.piomin.services.myaward.shared.session.SessionState
import pl.piomin.services.myaward.shared.session.SessionViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SharedModuleTest {
    private val config =
        AuthConfig(
            issuer = "https://issuer.test/realms/myaward",
            clientId = "myaward-shopper",
            redirectUri = "pl.example.shopper://oauth/callback",
            requiredRole = Role.SHOPPER,
        )

    private val platformModule = platformModuleWith(FakeTokenStore())

    private fun platformModuleWith(store: TokenStore) =
        module {
            single<TokenStore> { store }
            single<CodeAuthFlowFactory> {
                object : CodeAuthFlowFactory {
                    override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = error("unused")

                    override fun createEndSessionFlow(client: OpenIdConnectClient): EndSessionFlow = error("unused")
                }
            }
        }

    @Test
    fun `the module resolves the whole graph once the app supplies its platform pieces`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val koin =
            koinApplication {
                modules(platformModule, sharedModule(config, "https://api.example.test", viewModelDispatcher = dispatcher))
            }.koin

        assertIs<OidcAuthClient>(koin.get<AuthClient>())
        assertIs<MeRepository>(koin.get<MeRepository>())
        assertSame(koin.get<HttpClient>(), koin.get<HttpClient>())
        assertEquals(Role.SHOPPER, koin.get<RoleGate>().required)
        assertEquals(config, koin.get<AuthConfig>())
        assertEquals(SessionState.SignedOut, koin.get<SessionViewModel>().state.value)
    }

    @Test
    fun `the logger has no writer unless logging is enabled`() {
        val quiet = koinApplication { modules(platformModule, sharedModule(config, "https://api.example.test")) }.koin
        val verbose =
            koinApplication {
                modules(platformModule, sharedModule(config, "https://api.example.test", enableLogging = true))
            }.koin

        assertTrue(quiet.get<Logger>().config.logWriterList.isEmpty())
        assertEquals(1, verbose.get<Logger>().config.logWriterList.size)
    }

    // ---- the bearer client ends the session: the view model must follow (PR 3 review, finding 2) ----

    private val tokens = Tokens(jwtWithRoles("shopper"), "id-token", 0, "refresh-1")

    private class SignedInRig(
        val koin: Koin,
        val store: FakeTokenStore,
        val vm: SessionViewModel,
        val hookCalls: IntArray,
    )

    /**
     * The whole graph over a MockEngine API that answers the profile once and then 401 to every call, with the
     * view model already SignedIn. Only the identity provider ([FakeAuthClient]) and the server are faked.
     */
    private suspend fun TestScope.signedIn(refresh: AuthOutcome): SignedInRig {
        val store = FakeTokenStore(tokens)
        val hookCalls = intArrayOf(0)
        val served = intArrayOf(0)
        val engine =
            MockEngine {
                if (served[0]++ == 0) {
                    respond(
                        """{"subject":"s-1","displayName":"Ana","roles":["shopper"]}""",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                } else {
                    respond("", HttpStatusCode.Unauthorized)
                }
            }
        val koin =
            koinApplication {
                modules(
                    platformModuleWith(store),
                    sharedModule(
                        config,
                        "http://api.test",
                        onSignedOut = { hookCalls[0]++ },
                        viewModelDispatcher = StandardTestDispatcher(testScheduler),
                        httpEngine = engine,
                    ),
                    module { single<AuthClient> { FakeAuthClient(refreshOutcomes = listOf(refresh)) } },
                )
            }.koin
        val vm = koin.get<SessionViewModel>()
        vm.restore()
        vm.state.first { it != SessionState.SigningIn }
        assertIs<SessionState.SignedIn>(vm.state.value)
        return SignedInRig(koin, store, vm, hookCalls)
    }

    @Test
    fun `a refresh the provider rejects for good signs the session view model out without any app wiring`() = runTest {
        val r = signedIn(AuthOutcome.Failed("invalid_grant"))

        val result = r.koin.get<MeRepository>().me()
        advanceUntilIdle()

        assertEquals(ApiResult.Failure(ApiError.Unauthorized()), result)
        assertEquals(SessionState.SignedOut, r.vm.state.value)
        assertNull(r.store.load())
        assertEquals(1, r.hookCalls[0], "the app hook still runs, once")
    }

    @Test
    fun `a refresh that failed only on the network keeps the session and the tokens and leaves the hook uncalled`() = runTest {
        val r = signedIn(AuthOutcome.Failed("network"))

        val result = r.koin.get<MeRepository>().me()
        advanceUntilIdle()

        assertEquals(ApiResult.Failure(ApiError.Network), result)
        assertIs<SessionState.SignedIn>(r.vm.state.value)
        assertNotNull(r.store.load())
        assertEquals(0, r.hookCalls[0])
    }
}
