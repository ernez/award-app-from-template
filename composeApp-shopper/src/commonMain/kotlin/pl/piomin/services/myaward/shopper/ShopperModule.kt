package pl.piomin.services.myaward.shopper

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pl.piomin.services.myaward.shared.auth.AppIdentity
import pl.piomin.services.myaward.shared.auth.AuthConfig
import pl.piomin.services.myaward.shared.di.sharedModule
import pl.piomin.services.myaward.shared.scanner.QrScanner
import pl.piomin.services.myaward.shared.scanner.ScannerTestViewModel
import pl.piomin.services.myaward.shopper.scanner.KScanQrScanner

/**
 * The OIDC configuration of the Shopper app. Client id, redirect and role come from
 * [AppIdentity.SHOPPER] (checked against the realm file by a JVM test); only the issuer is supplied
 * by the host, from its build-time configuration (deploy-portability).
 */
fun shopperAuthConfig(issuer: String): AuthConfig {
    val identity = AppIdentity.SHOPPER
    return AuthConfig(
        issuer = issuer,
        clientId = identity.clientId,
        redirectUri = identity.redirectUri,
        requiredRole = identity.role,
    )
}

/**
 * Koin module of the Shopper app over [sharedModule]. The host adds the platform pieces the shared
 * module cannot create itself: a `CodeAuthFlowFactory` and a `TokenStore`.
 *
 * @param issuer OIDC issuer URL, the same value the API validates tokens against.
 * @param apiBaseUrl origin of the API.
 * @param enableLogging true only in debug builds.
 * @param onSignedOut called when the bearer client had to end the session.
 */
fun shopperModule(
    issuer: String,
    apiBaseUrl: String,
    enableLogging: Boolean = false,
    onSignedOut: suspend () -> Unit = {},
): Module =
    module {
        includes(sharedModule(shopperAuthConfig(issuer), apiBaseUrl, enableLogging, onSignedOut))
        // The scanner library sits behind the shared interface (D-11); replacing it changes this line only.
        single<QrScanner> { KScanQrScanner() }
        viewModel { ScannerTestViewModel() }
    }
