package pl.piomin.services.myaward.shared.di

import co.touchlab.kermit.Logger
import co.touchlab.kermit.StaticConfig
import co.touchlab.kermit.platformLogWriter
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pl.piomin.services.myaward.api.generated.apis.MeApi
import pl.piomin.services.myaward.shared.api.ApiClientFactory
import pl.piomin.services.myaward.shared.api.ApiMeRepository
import pl.piomin.services.myaward.shared.api.MeRepository
import pl.piomin.services.myaward.shared.api.installBearerAuth
import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthConfig
import pl.piomin.services.myaward.shared.auth.OidcAuthClient
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.session.SessionEndSignal
import pl.piomin.services.myaward.shared.session.SessionViewModel
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory

/**
 * The shared layer of one app. Each app adds its own module for the platform pieces this one needs
 * and cannot create itself: a [CodeAuthFlowFactory] (Android registers its activity, iOS uses the
 * web authentication session) and a [TokenStore] (encrypted storage on Android, Keychain on iOS).
 *
 * @param config issuer, client id, redirect and required role of the app; nothing is hard-coded here.
 * @param apiBaseUrl origin of the API; supplied by the app's build configuration.
 * @param enableLogging false in release builds: the logger then has no writer at all, so a log call
 *   anywhere is a no-op. Shared code logs no token, claim or response body in any case.
 * @param onSignedOut additional hook, called once when the bearer client had to end the session because the
 *   refresh failed for good. The session view model is always signed out first, through an internal signal,
 *   so an app does not need this hook for its sign-in screen to appear.
 * @param viewModelDispatcher dispatcher of the session view model; null selects the main dispatcher.
 * @param authDispatcher dispatcher for the token refresh calls.
 * @param httpEngine test seam: an engine for the API client; production hosts never set it, null selects the
 *   platform engine.
 */
fun sharedModule(
    config: AuthConfig,
    apiBaseUrl: String,
    enableLogging: Boolean = false,
    onSignedOut: suspend () -> Unit = {},
    viewModelDispatcher: CoroutineDispatcher? = null,
    authDispatcher: CoroutineDispatcher = Dispatchers.Default,
    httpEngine: HttpClientEngine? = null,
): Module =
    module {
        single { config }
        single { RoleGate(config.requiredRole) }
        single {
            Logger(
                config = StaticConfig(logWriterList = if (enableLogging) listOf(platformLogWriter()) else emptyList()),
                tag = "myaward",
            )
        }
        single<AuthClient> {
            OidcAuthClient(
                config = get<AuthConfig>(),
                flowFactory = get<CodeAuthFlowFactory>(),
                tokenStore = get<TokenStore>(),
                dispatcher = authDispatcher,
            )
        }
        single { SessionEndSignal() }
        single<HttpClient> {
            val sessionEnd = get<SessionEndSignal>()
            ApiClientFactory.create(apiBaseUrl, httpEngine) {
                installBearerAuth(apiBaseUrl, get<TokenStore>(), get<AuthClient>()) {
                    // First the session view model, then the app's own hook.
                    sessionEnd.notifyEnded()
                    onSignedOut()
                }
            }
        }
        single { MeApi(apiBaseUrl, get<HttpClient>()) }
        single<MeRepository> { ApiMeRepository(get<MeApi>()) }
        viewModel {
            SessionViewModel(
                authClient = get<AuthClient>(),
                tokenStore = get<TokenStore>(),
                meRepository = get<MeRepository>(),
                roleGate = get<RoleGate>(),
                dispatcher = viewModelDispatcher ?: Dispatchers.Main.immediate,
                sessionEnded = get<SessionEndSignal>().events,
            )
        }
    }
