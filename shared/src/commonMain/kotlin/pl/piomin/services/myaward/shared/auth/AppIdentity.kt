package pl.piomin.services.myaward.shared.auth

/**
 * The identity of one mobile app in the realm: its public client, the custom scheme of its
 * redirect and the one role it accepts (D-02). The values exist once, here; the apps build their
 * [AuthConfig] from them, and a JVM test compares them with `deploy/keycloak/myaward-realm.json`
 * so a drift between the realm and the apps fails the build.
 *
 * @property clientId public OIDC client registered in the realm for this app.
 * @property redirectScheme custom URL scheme (also the Android application id) of the redirect.
 * @property role the only realm role this app accepts.
 */
data class AppIdentity(
    val clientId: String,
    val redirectScheme: String,
    val role: Role,
) {
    /** The redirect registered for the client: the scheme plus the fixed callback path. */
    val redirectUri: String get() = "$redirectScheme://$REDIRECT_PATH"

    companion object {
        private const val REDIRECT_PATH = "oauth/callback"

        val CUSTOMER =
            AppIdentity(
                clientId = "myaward-customer",
                redirectScheme = "pl.piomin.services.myaward.customer",
                role = Role.CUSTOMER,
            )

        val SHOPPER =
            AppIdentity(
                clientId = "myaward-shopper",
                redirectScheme = "pl.piomin.services.myaward.shopper",
                role = Role.SHOPPER,
            )
    }
}
