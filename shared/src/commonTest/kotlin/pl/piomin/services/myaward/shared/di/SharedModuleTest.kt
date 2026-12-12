package pl.piomin.services.myaward.shared.di

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.EndSessionFlow
import pl.piomin.services.myaward.shared.api.MeRepository
import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthConfig
import pl.piomin.services.myaward.shared.auth.OidcAuthClient
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.fakes.FakeTokenStore
import pl.piomin.services.myaward.shared.session.SessionState
import pl.piomin.services.myaward.shared.session.SessionViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SharedModuleTest {
    private val config =
        AuthConfig(
            issuer = "https://issuer.test/realms/myaward",
            clientId = "myaward-shopper",
            redirectUri = "pl.example.shopper://oauth/callback",
            requiredRole = Role.SHOPPER,
        )

    private val platformModule =
        module {
            single<TokenStore> { FakeTokenStore() }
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
}
