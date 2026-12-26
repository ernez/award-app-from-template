package pl.piomin.services.myaward.shared.auth

/**
 * Token set of a signed-in session. [toString] is redacted on purpose: no token may end up in a
 * log line, a crash report or a test failure message by accident.
 *
 * @property refreshToken the refresh token when the provider issued one; used only by the
 *   [AuthClient] to renew the access token.
 */
data class Tokens(
    val accessToken: String,
    val idToken: String?,
    val expiresAtEpochSeconds: Long,
    val refreshToken: String? = null,
) {
    override fun toString(): String = "Tokens(expiresAtEpochSeconds=$expiresAtEpochSeconds, <redacted>)"
}
