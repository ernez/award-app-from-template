package pl.piomin.services.myaward.shared.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64

/** Outcome of reading the claims of an access token without verifying it. */
sealed interface ClaimsResult {
    /** The token had a readable payload; [roles] holds the known roles it names (possibly none). */
    data class Parsed(val roles: Set<Role>) : ClaimsResult

    /** The token is not a three-part JWT with a JSON object payload. */
    data object Unreadable : ClaimsResult
}

/**
 * Reads `realm_access.roles` from the payload of a JWT access token.
 *
 * The token signature is NOT verified here and cannot be: the result is unverified claims, good
 * for user-interface decisions only (which screen to show, whether to refuse a wrong-role sign-in
 * early) and never for authorization. The server validates signature, issuer, audience and role on
 * every request and stays authoritative (D-02).
 */
object ClaimParser {
    private const val JWT_PARTS = 3
    private const val PAYLOAD_INDEX = 1

    // Keycloak emits unpadded Base64URL; accept padding too.
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

    fun parse(accessToken: String): ClaimsResult {
        val parts = accessToken.split('.')
        if (parts.size != JWT_PARTS) return ClaimsResult.Unreadable

        val payload =
            try {
                Json.parseToJsonElement(base64.decode(parts[PAYLOAD_INDEX]).decodeToString())
            } catch (_: IllegalArgumentException) {
                // Invalid Base64, and invalid JSON too: SerializationException is an IllegalArgumentException.
                return ClaimsResult.Unreadable
            }
        if (payload !is JsonObject) return ClaimsResult.Unreadable

        val roles: List<JsonElement> = (payload["realm_access"] as? JsonObject)?.get("roles") as? JsonArray ?: emptyList()
        val known =
            roles
                .mapNotNull { element -> (element as? JsonPrimitive)?.takeIf { it.isString }?.content }
                .mapNotNull(Role::fromClaim)
                .toSet()
        return ClaimsResult.Parsed(known)
    }
}
