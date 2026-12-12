package pl.piomin.services.myaward.shared.fakes

import pl.piomin.services.myaward.shared.auth.AuthClient
import pl.piomin.services.myaward.shared.auth.AuthOutcome

/** Scripted [AuthClient]: each call returns the next scripted outcome (the last one repeats) and is counted. */
class FakeAuthClient(
    signInOutcomes: List<AuthOutcome> = listOf(AuthOutcome.Cancelled),
    refreshOutcomes: List<AuthOutcome> = listOf(AuthOutcome.Cancelled),
) : AuthClient {
    private val signInScript = signInOutcomes
    private val refreshScript = refreshOutcomes

    var signInCalls: Int = 0
        private set
    var refreshCalls: Int = 0
        private set
    var signOutCalls: Int = 0
        private set

    override suspend fun signIn(): AuthOutcome = signInScript[minOf(signInCalls++, signInScript.lastIndex)]

    override suspend fun refresh(): AuthOutcome = refreshScript[minOf(refreshCalls++, refreshScript.lastIndex)]

    /** The `idTokenHint` of every sign-out call, in order. */
    val signOutHints: MutableList<String?> = mutableListOf()

    override suspend fun signOut(idTokenHint: String?) {
        signOutCalls++
        signOutHints += idTokenHint
    }
}
