package pl.piomin.services.myaward.customer.android

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.publicvalue.multiplatform.oidc.appsupport.AndroidCodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import pl.piomin.services.myaward.customer.BuildConfig
import pl.piomin.services.myaward.customer.customerModule
import pl.piomin.services.myaward.shared.auth.AndroidSecureTokenStore
import pl.piomin.services.myaward.shared.auth.TokenStore

/**
 * Starts Koin with the shared layer and the Android platform pieces: the Keystore-backed token
 * store and the Custom Tabs sign-in flow factory (registered with the activity in [MainActivity]).
 * Issuer and API origin come from the build configuration only.
 */
class CustomerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@CustomerApplication)
            modules(
                module {
                    single<TokenStore> { AndroidSecureTokenStore(androidContext()) }
                    // One instance only; MainActivity registers itself with it so the browser can be started.
                    single<CodeAuthFlowFactory> { AndroidCodeAuthFlowFactory() }
                },
                customerModule(
                    issuer = BuildConfig.OIDC_ISSUER,
                    apiBaseUrl = BuildConfig.API_BASE_URL,
                    enableLogging = BuildConfig.DEBUG,
                ),
            )
        }
    }
}
