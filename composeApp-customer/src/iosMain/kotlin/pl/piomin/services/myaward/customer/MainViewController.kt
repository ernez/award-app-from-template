package pl.piomin.services.myaward.customer

import androidx.compose.ui.window.ComposeUIViewController
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import org.publicvalue.multiplatform.oidc.appsupport.IosCodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import pl.piomin.services.myaward.shared.auth.AppIdentity
import pl.piomin.services.myaward.shared.auth.IosKeychainTokenStore
import pl.piomin.services.myaward.shared.auth.TokenStore
import platform.UIKit.UIViewController

/**
 * Entry point the (not yet authored) Xcode host calls to get the Compose UI of the Customer app.
 * The issuer and API base URL come from the host's build configuration, never from this module.
 *
 * Compiles only on macOS and is not built or run on the Windows machine; the macOS CI job is the
 * iOS check (plan 01-11 reports iOS sign-in as not run).
 */
fun MainViewController(
    issuer: String,
    apiBaseUrl: String,
): UIViewController {
    if (KoinPlatform.getKoinOrNull() == null) {
        startKoin {
            modules(
                module {
                    single<TokenStore> { IosKeychainTokenStore(service = AppIdentity.CUSTOMER.redirectScheme) }
                    single<CodeAuthFlowFactory> { IosCodeAuthFlowFactory() }
                },
                customerModule(issuer = issuer, apiBaseUrl = apiBaseUrl),
            )
        }
    }
    return ComposeUIViewController { CustomerApp(viewModel = koinViewModel()) }
}
