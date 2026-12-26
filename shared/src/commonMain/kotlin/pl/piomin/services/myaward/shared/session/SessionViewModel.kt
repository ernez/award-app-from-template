package pl.piomin.services.myaward.shared.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.piomin.services.myaward.shared.api.ApiError
import pl.piomin.services.myaward.shared.api.ApiResult
import pl.piomin.services.myaward.shared.api.MeRepository
import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthOutcome
import pl.piomin.services.myaward.shared.auth.GateDecision
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.auth.RoleGate
import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.auth.Tokens

/**
 * Runs the sign-in of one app: system-browser sign-in through [AuthClient], the app-side role
 * check ([RoleGate], D-02), token persistence and the profile load from `GET /api/me`.
 *
 * Rules that hold on every path: tokens are saved only after the gate admitted them; a refused
 * or rejected session leaves no tokens behind; the profile shown comes from the server, never
 * from a token claim; nothing about tokens or claims is logged; failure codes are stable machine
 * codes, never provider or server text.
 *
 * @param sessionEnded emits when the bearer client ended the session outside this view model (the
 *   refresh was rejected for good and the tokens were cleared); each element acts like [signedOut].
 */
class SessionViewModel(
    private val authClient: AuthClient,
    private val tokenStore: TokenStore,
    private val meRepository: MeRepository,
    private val roleGate: RoleGate,
    dispatcher: CoroutineDispatcher,
    sessionEnded: Flow<Unit> = emptyFlow(),
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    private val mutableState = MutableStateFlow<SessionState>(SessionState.SignedOut)

    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch { sessionEnded.collect { signedOut() } }
    }

    /** Opens the system browser for sign-in. Ignored while a sign-in is already running. */
    fun signIn() {
        if (!beginSigningIn()) return
        viewModelScope.launch {
            guarded {
                when (val outcome = authClient.signIn()) {
                    is AuthOutcome.Cancelled -> mutableState.value = SessionState.SignedOut
                    is AuthOutcome.Failed -> mutableState.value = SessionState.Failed(outcome.code)
                    is AuthOutcome.Success -> admit(outcome.tokens, signedInNow = true)
                }
            }
        }
    }

    /** Picks up a stored session without opening the browser. */
    fun restore() {
        if (!beginSigningIn()) return
        viewModelScope.launch {
            guarded {
                val stored = tokenStore.load()
                if (stored == null) {
                    mutableState.value = SessionState.SignedOut
                } else {
                    admit(stored, signedInNow = false)
                }
            }
        }
    }

    /**
     * The session was ended elsewhere (the bearer client cleared the tokens after a refresh the identity
     * provider rejected): moves SignedIn to SignedOut and does nothing in any other state, so a running
     * sign-in or a failure code is never overwritten. It does not clear tokens or call the identity
     * provider: the tokens are already gone and the refresh token is already rejected.
     */
    fun signedOut() {
        mutableState.update { if (it is SessionState.SignedIn) SessionState.SignedOut else it }
    }

    /** Signs out locally first, then ends the identity-provider session if it can be reached. */
    fun signOut() {
        viewModelScope.launch {
            // Read before the wipe: after an app restart this stored copy is the only one left, and
            // the provider needs it as id_token_hint to end the browser session. Never logged.
            val idTokenHint = storedIdTokenOrNull()
            clearTokens()
            endRemoteSession(idTokenHint)
            mutableState.value = SessionState.SignedOut
        }
    }

    /** Any unexpected failure ends in a stable code instead of leaving the screen on SigningIn. */
    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mutableState.value = SessionState.Failed(CODE_UNKNOWN)
        }
    }

    private fun beginSigningIn(): Boolean {
        if (mutableState.value == SessionState.SigningIn) return false
        mutableState.value = SessionState.SigningIn
        return true
    }

    private suspend fun admit(
        tokens: Tokens,
        signedInNow: Boolean,
    ) {
        when (val decision = roleGate.evaluate(tokens.accessToken)) {
            is GateDecision.Allowed -> {
                if (signedInNow) tokenStore.save(tokens)
                loadProfile()
            }
            is GateDecision.WrongRole -> refuse(decision.actual, tokens, signedInNow)
            is GateDecision.Unreadable -> refuse(emptySet(), tokens, signedInNow)
        }
    }

    private suspend fun refuse(
        actual: Set<Role>,
        tokens: Tokens,
        signedInNow: Boolean,
    ) {
        clearTokens()
        if (signedInNow) {
            // Ends the identity-provider session so another user can sign in on this device.
            endRemoteSession(tokens.idToken)
            mutableState.value = SessionState.Refused(roleGate.required, actual)
        } else {
            // A stale session of the wrong role (for example from before an update) is dropped quietly.
            mutableState.value = SessionState.SignedOut
        }
    }

    private suspend fun loadProfile() {
        when (val result = meRepository.me()) {
            is ApiResult.Success -> mutableState.value = SessionState.SignedIn(result.value)
            is ApiResult.Failure ->
                when (result.error) {
                    is ApiError.Unauthorized -> rejectSession(CODE_UNAUTHORIZED)
                    is ApiError.Forbidden -> rejectSession(CODE_FORBIDDEN)
                    // Tokens are kept on a transient failure so a retry does not need the browser.
                    is ApiError.Network -> mutableState.value = SessionState.Failed(CODE_NETWORK)
                    is ApiError.Malformed -> mutableState.value = SessionState.Failed(CODE_MALFORMED)
                    else -> mutableState.value = SessionState.Failed(CODE_SERVER)
                }
        }
    }

    private suspend fun rejectSession(code: String) {
        clearTokens()
        mutableState.value = SessionState.Failed(code)
    }

    private suspend fun clearTokens() {
        try {
            tokenStore.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nothing more can be done locally; the state still moves on and holds no tokens in memory.
        }
    }

    private suspend fun storedIdTokenOrNull(): String? =
        try {
            tokenStore.load()?.idToken
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun endRemoteSession(idTokenHint: String?) {
        try {
            authClient.signOut(idTokenHint)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Local sign-out must succeed offline; the remote call is best effort.
        }
    }

    private companion object {
        const val CODE_UNKNOWN = "unknown"
        const val CODE_UNAUTHORIZED = "unauthorized"
        const val CODE_FORBIDDEN = "forbidden"
        const val CODE_NETWORK = "network"
        const val CODE_MALFORMED = "malformed"
        const val CODE_SERVER = "server"
    }
}
