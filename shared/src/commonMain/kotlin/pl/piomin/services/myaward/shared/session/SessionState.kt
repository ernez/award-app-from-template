package pl.piomin.services.myaward.shared.session

import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.model.Me

/** Where the sign-in of one app currently stands. */
sealed interface SessionState {
    data object SignedOut : SessionState

    data object SigningIn : SessionState

    /** Signed in with the right role; [me] is the profile as the server reports it. */
    data class SignedIn(val me: Me) : SessionState

    /** The user signed in but holds the wrong role for this app; no tokens were kept (D-02). */
    data class Refused(val required: Role, val actual: Set<Role>) : SessionState

    /** The sign-in or profile load failed; [code] is a stable machine code the UI maps to a message. */
    data class Failed(val code: String) : SessionState
}
