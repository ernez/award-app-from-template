package pl.piomin.services.myaward.shared.auth

/** Result of a sign-in or refresh. [Failed.code] is a stable machine-readable code, never provider text. */
sealed interface AuthOutcome {
    data class Success(val tokens: Tokens) : AuthOutcome

    /** The user closed the system browser or declined. */
    data object Cancelled : AuthOutcome

    data class Failed(val code: String) : AuthOutcome
}

/**
 * Authorization Code with PKCE through the system browser. The two apps depend on this interface
 * only, so the library behind it (kmp-oidc, or AppAuth as the fallback) can be replaced without
 * touching callers (D-11, D-16). Exposes no platform type.
 */
interface AuthClient {
    suspend fun signIn(): AuthOutcome

    suspend fun refresh(): AuthOutcome

    /**
     * Ends the identity-provider session. [idTokenHint] is the ID token the caller read from the
     * token store before wiping it; without it the provider may not identify the session to end
     * (it is the `id_token_hint` of the end-session request). Best effort: never throws except
     * for cancellation.
     */
    suspend fun signOut(idTokenHint: String? = null)
}
