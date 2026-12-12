package pl.piomin.services.myaward.shared.auth

/** Decision of a [RoleGate]. */
sealed interface GateDecision {
    /** The token names the required role; [roles] is everything it names. */
    data class Allowed(val roles: Set<Role>) : GateDecision

    /** The token is readable but lacks the [required] role; [actual] is what it does carry. */
    data class WrongRole(val required: Role, val actual: Set<Role>) : GateDecision

    /** The token could not be read; never treated as allowed. */
    data object Unreadable : GateDecision
}

/**
 * App-side half of D-02: each app accepts only its own role and refuses a signed-in user whose
 * token lacks it. This looks at unverified claims (see [ClaimParser]) and only decides what the
 * app shows; the server remains authoritative. Reads no platform state and logs nothing.
 */
class RoleGate(private val required: Role) {
    fun evaluate(accessToken: String): GateDecision =
        when (val claims = ClaimParser.parse(accessToken)) {
            is ClaimsResult.Unreadable -> GateDecision.Unreadable
            is ClaimsResult.Parsed ->
                if (required in claims.roles) {
                    GateDecision.Allowed(claims.roles)
                } else {
                    GateDecision.WrongRole(required, claims.roles)
                }
        }
}
