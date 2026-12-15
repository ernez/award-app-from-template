package pl.piomin.services.myaward.shared.session

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Hand-off from the bearer client to the session view model: the client ends the session (refresh
 * rejected for good, tokens cleared) and the view model must leave SignedIn, otherwise the screen
 * would keep showing a signed-in user whose every call fails.
 *
 * [notifyEnded] never suspends, so it can be called from the sign-out callback of the HTTP client.
 * [events] has a single consumer, the session view model; several pending signals collapse to one.
 * A signal raised before the view model exists is kept and is harmless: `SessionViewModel.signedOut`
 * does nothing outside SignedIn. Carries no token or claim.
 */
internal class SessionEndSignal {
    private val channel = Channel<Unit>(Channel.CONFLATED)

    /** Tells the consumer that the session was ended outside the view model. */
    fun notifyEnded() {
        channel.trySend(Unit)
    }

    /** One element per (collapsed) [notifyEnded]. */
    val events: Flow<Unit> = channel.receiveAsFlow()
}
