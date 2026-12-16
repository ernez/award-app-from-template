package pl.piomin.services.myaward.shared.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * [TokenStore] on Android: the serialized tokens are encrypted with AES-256-GCM under a key that
 * lives in the Android Keystore (never exported) and the ciphertext is written to a file in the
 * app's no-backup directory. Nothing is ever stored in plain preferences or as plain text, so the
 * refresh token is protected at rest even on a device whose file system is read.
 *
 * A file that cannot be decrypted (key lost after a restore or a device reset, corrupted bytes)
 * reads as "no tokens" and is deleted: the user signs in again instead of the app crashing.
 * Nothing is logged and no token appears in [toString].
 *
 * Only compiled for Android here; it is exercised on a device in the later device checks, not by
 * the JVM unit tests (the Keystore does not exist on the JVM).
 */
class AndroidSecureTokenStore(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
    fileName: String = DEFAULT_FILE_NAME,
) : TokenStore {
    private val file = AtomicFile(File(context.applicationContext.noBackupFilesDir, fileName))
    private val mutex = Mutex()

    override suspend fun load(): Tokens? =
        mutex.withLock {
            withContext(dispatcher) {
                if (!file.baseFile.exists()) return@withContext null
                try {
                    val bytes = file.readFully()
                    TokensJson.decode(decrypt(bytes).decodeToString()) ?: discard()
                } catch (_: GeneralSecurityException) {
                    discard()
                } catch (_: IOException) {
                    discard()
                } catch (_: IllegalArgumentException) {
                    discard()
                }
            }
        }

    override suspend fun save(tokens: Tokens) {
        mutex.withLock {
            withContext(dispatcher) {
                val sealed = encrypt(TokensJson.encode(tokens).encodeToByteArray())
                val stream = file.startWrite()
                try {
                    stream.write(sealed)
                    file.finishWrite(stream)
                } catch (e: IOException) {
                    file.failWrite(stream)
                    throw e
                }
            }
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            withContext(dispatcher) { file.delete() }
        }
    }

    override fun toString(): String = "AndroidSecureTokenStore"

    private fun discard(): Tokens? {
        file.delete()
        return null
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "unexpected IV length" }
        return iv + cipher.doFinal(plain)
    }

    private fun decrypt(sealed: ByteArray): ByteArray {
        require(sealed.size > IV_BYTES) { "stored value too short" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DEFAULT_KEY_ALIAS = "myaward_token_store_key"
        const val DEFAULT_FILE_NAME = "myaward_tokens.bin"
        const val KEY_BITS = 256
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
