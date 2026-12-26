package pl.piomin.services.myaward.shared.auth

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Serialization of [Tokens] for the platform secure stores. Parsing never throws: anything that is
 * not a complete token record (blank, not JSON, access token missing or blank) reads as "no
 * tokens", so a damaged store entry degrades to a signed-out state instead of a crash.
 */
object TokensJson {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Stored(
        val accessToken: String,
        val idToken: String? = null,
        val refreshToken: String? = null,
        val expiresAtEpochSeconds: Long = 0,
    )

    fun encode(tokens: Tokens): String =
        json.encodeToString(
            Stored.serializer(),
            Stored(tokens.accessToken, tokens.idToken, tokens.refreshToken, tokens.expiresAtEpochSeconds),
        )

    fun decode(text: String): Tokens? {
        if (text.isBlank()) return null
        val stored =
            try {
                json.decodeFromString(Stored.serializer(), text)
            } catch (_: SerializationException) {
                return null
            } catch (_: IllegalArgumentException) {
                return null
            }
        if (stored.accessToken.isBlank()) return null
        return Tokens(stored.accessToken, stored.idToken, stored.expiresAtEpochSeconds, stored.refreshToken)
    }
}
