package pl.piomin.services.myaward.shared.auth

/**
 * Token set of a signed-in session. [toString] is redacted on purpose: a token must never end up
 * in a log line, a crash report or a test failure message by accident.
 */
data class Tokens(
    val accessToken: String,
    val idToken: String?,
    val expiresAtEpochSeconds: Long,
) {
    override fun toString(): String = "Tokens(expiresAtEpochSeconds=$expiresAtEpochSeconds, <redacted>)"
}
