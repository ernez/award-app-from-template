package pl.piomin.services.myaward.shared.fakes

import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.auth.Tokens

/**
 * In-memory [TokenStore] for tests only whose [load] can be switched to fail, like a secure store that
 * is locked or briefly unavailable (iOS Keychain before first unlock). Counts every call, so a test
 * can assert that nothing was saved or cleared while the store was unreadable.
 */
class FailingLoadTokenStore(initial: Tokens? = null) : TokenStore {
    private var current: Tokens? = initial

    /** While true, [load] throws. */
    var failLoads: Boolean = false

    var loadCalls: Int = 0
        private set
    var saveCalls: Int = 0
        private set
    var clearCalls: Int = 0
        private set

    override suspend fun load(): Tokens? {
        loadCalls++
        if (failLoads) throw IllegalStateException("store unavailable")
        return current
    }

    override suspend fun save(tokens: Tokens) {
        saveCalls++
        current = tokens
    }

    override suspend fun clear() {
        clearCalls++
        current = null
    }
}
