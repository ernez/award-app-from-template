package pl.piomin.services.myaward.shared.auth

/**
 * Everything the sign-in needs that differs between environments and between the two apps.
 * Supplied by each app from its own build configuration; nothing here has a default for a host or
 * a client id, so no endpoint can be baked into shared code (kmp-conventions, deploy-portability).
 *
 * @property issuer OIDC issuer URL; the discovery document is read from it.
 * @property clientId public client of the app (`myaward-customer` or `myaward-shopper`).
 * @property redirectUri custom-scheme redirect registered for the client.
 * @property requiredRole the one role this app accepts (D-02).
 * @property scopes requested scopes. `offline_access` is not requested by default: the realm does
 *   not grant it to these clients unless it is added deliberately.
 * @property postLogoutRedirectUri where the browser returns after the identity-provider sign-out.
 */
data class AuthConfig(
    val issuer: String,
    val clientId: String,
    val redirectUri: String,
    val requiredRole: Role,
    val scopes: List<String> = listOf("openid", "profile", "email"),
    val postLogoutRedirectUri: String = redirectUri,
)
