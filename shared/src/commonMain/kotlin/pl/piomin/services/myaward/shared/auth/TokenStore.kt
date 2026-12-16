package pl.piomin.services.myaward.shared.auth

/**
 * Persistence of the [Tokens]. Implementations must use platform secure storage (Android
 * Keystore backed storage, iOS Keychain); tokens never go to plain preferences or user defaults
 * (kmp-conventions, Auth rule).
 */
interface TokenStore {
    suspend fun load(): Tokens?

    suspend fun save(tokens: Tokens)

    suspend fun clear()
}
