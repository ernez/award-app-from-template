package pl.piomin.services.myaward.customer

import org.koin.core.module.Module
import org.koin.dsl.module
import pl.piomin.services.myaward.shared.auth.AppIdentity
import pl.piomin.services.myaward.shared.auth.AuthConfig
import pl.piomin.services.myaward.shared.di.sharedModule

/**
 * The OIDC configuration of the Customer app. Client id, redirect and role come from
 * [AppIdentity.CUSTOMER] (checked against the realm file by a JVM test); only the issuer is supplied
 * by the host, from its build-time configuration (deploy-portability).
 */
fun customerAuthConfig(issuer: String): AuthConfig {
    val identity = AppIdentity.CUSTOMER
    return AuthConfig(
        issuer = issuer,
        clientId = identity.clientId,
        redirectUri = identity.redirectUri,
        requiredRole = identity.role,
    )
}

/**
 * Koin module of the Customer app over [sharedModule], which declares the session view model. The
 * host adds the platform pieces the shared module cannot create itself: a `CodeAuthFlowFactory`
 * and a `TokenStore`.
 *
 * @param issuer OIDC issuer URL, the same value the API validates tokens against.
 * @param apiBaseUrl origin of the API.
 * @param enableLogging true only in debug builds.
 * @param onSignedOut called when the bearer client had to end the session.
 */
fun customerModule(
    issuer: String,
    apiBaseUrl: String,
    enableLogging: Boolean = false,
    onSignedOut: suspend () -> Unit = {},
): Module =
    module {
        includes(sharedModule(customerAuthConfig(issuer), apiBaseUrl, enableLogging, onSignedOut))
    }
