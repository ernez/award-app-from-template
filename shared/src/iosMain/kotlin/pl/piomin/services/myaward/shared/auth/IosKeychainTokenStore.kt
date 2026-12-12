package pl.piomin.services.myaward.shared.auth

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * [TokenStore] on iOS: one Keychain generic-password item holding the serialized tokens, with
 * accessibility `AfterFirstUnlockThisDeviceOnly` (readable by the app after the first unlock, never
 * migrated to another device or into a backup). Nothing goes to user defaults or to files.
 *
 * An entry that cannot be parsed reads as "no tokens". A Keychain error on write is raised as an
 * exception carrying only the OSStatus number, never a value.
 *
 * Compiled and run only on macOS (the CI job); not compiled to a runnable binary or run on the
 * Windows development machine.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosKeychainTokenStore(
    private val service: String,
    private val account: String = DEFAULT_ACCOUNT,
) : TokenStore {
    private val mutex = Mutex()

    override suspend fun load(): Tokens? =
        mutex.withLock {
            val data = readData() ?: return@withLock null
            val bytes = data.toByteArray()
            TokensJson.decode(bytes.decodeToString()) ?: run {
                deleteItem()
                null
            }
        }

    override suspend fun save(tokens: Tokens) {
        mutex.withLock {
            val bytes = TokensJson.encode(tokens).encodeToByteArray()
            deleteItem()
            val status =
                withQuery { query, retained ->
                    retained += CFBridgingRetain(bytes.toNSData())
                    CFDictionaryAddValue(query, kSecValueData, retained.last())
                    CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
                    SecItemAdd(query, null)
                }
            check(status == errSecSuccess) { "Keychain write failed with status $status" }
        }
    }

    override suspend fun clear() {
        mutex.withLock { deleteItem() }
    }

    override fun toString(): String = "IosKeychainTokenStore"

    private fun readData(): NSData? =
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status =
                withQuery { query, _ ->
                    CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
                    CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
                    SecItemCopyMatching(query, result.ptr)
                }
            when (status) {
                errSecSuccess -> CFBridgingRelease(result.value) as? NSData
                errSecItemNotFound -> null
                else -> null
            }
        }

    private fun deleteItem() {
        withQuery { query, _ -> SecItemDelete(query) }
    }

    /** Builds the query for this item, runs [block] and releases everything that was retained. */
    private fun <R> withQuery(block: (CFMutableDictionaryRef?, MutableList<kotlinx.cinterop.COpaquePointer?>) -> R): R {
        val retained = mutableListOf<kotlinx.cinterop.COpaquePointer?>()
        // Null callbacks: the dictionary does not retain, so every value below is kept alive in [retained].
        val query = CFDictionaryCreateMutable(null, 0, null, null)
        try {
            retained += CFBridgingRetain(service)
            retained += CFBridgingRetain(account)
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, retained[0])
            CFDictionaryAddValue(query, kSecAttrAccount, retained[1])
            return block(query, retained)
        } finally {
            retained.forEach { if (it != null) CFRelease(it) }
            CFRelease(query)
        }
    }

    private fun ByteArray.toNSData(): NSData =
        if (isEmpty()) {
            NSData()
        } else {
            usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
        }

    private fun NSData.toByteArray(): ByteArray {
        val count = length.toInt()
        return if (count == 0) ByteArray(0) else bytes!!.readBytes(count)
    }

    private companion object {
        const val DEFAULT_ACCOUNT = "oidc-tokens"
    }
}
