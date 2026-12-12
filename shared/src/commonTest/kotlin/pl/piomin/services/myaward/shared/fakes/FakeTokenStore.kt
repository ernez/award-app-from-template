package pl.piomin.services.myaward.shared.fakes

import pl.piomin.services.myaward.shared.auth.TokenStore
import pl.piomin.services.myaward.shared.auth.Tokens

/** In-memory [TokenStore] for tests only; real implementations use platform secure storage. */
class FakeTokenStore(initial: Tokens? = null) : TokenStore {
    private var current: Tokens? = initial

    override suspend fun load(): Tokens? = current

    override suspend fun save(tokens: Tokens) {
        current = tokens
    }

    override suspend fun clear() {
        current = null
    }
}
