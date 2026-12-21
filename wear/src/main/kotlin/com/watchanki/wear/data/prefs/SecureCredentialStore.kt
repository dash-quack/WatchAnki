package com.watchanki.wear.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Immutable
data class AnkiCredentials(
    val username: String,
    val hkey: String,
    val syncEndpoint: String? = null,
)

/**
 * Encrypts AnkiWeb credentials (`hkey`, username, optional custom sync endpoint)
 * using an Android Keystore AES-256-GCM key.
 *
 * Defers SharedPreferences and Keystore I/O off the main thread during cold start.
 */
class SecureCredentialStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val loadLock = Any()
    @Volatile
    private var loaded = false
    @Volatile
    private var cachedKey: SecretKey? = null

    private val _credentials = MutableStateFlow<AnkiCredentials?>(null)
    val credentials: StateFlow<AnkiCredentials?> = _credentials.asStateFlow()

    val isAuthenticated: Boolean
        get() = get()?.hkey?.isNotBlank() == true

    fun preloadAsync(scope: CoroutineScope) {
        if (loaded) return
        scope.launch(Dispatchers.IO) {
            ensureLoaded()
        }
    }

    fun get(): AnkiCredentials? {
        ensureLoaded()
        return _credentials.value
    }

    fun save(username: String, hkey: String, syncEndpoint: String?) {
        val cleanEndpoint = syncEndpoint?.takeIf { it.isNotBlank() }
        prefs.edit()
            .putString(KEY_USERNAME, encrypt(username))
            .putString(KEY_HKEY, encrypt(hkey))
            .putString(KEY_ENDPOINT, cleanEndpoint?.let(::encrypt))
            .apply()
        synchronized(loadLock) {
            loaded = true
            _credentials.value = AnkiCredentials(
                username = username,
                hkey = hkey,
                syncEndpoint = cleanEndpoint,
            )
        }
    }

    fun clear() {
        prefs.edit().clear().apply()
        synchronized(loadLock) {
            loaded = true
            _credentials.value = null
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(loadLock) {
            if (loaded) return
            _credentials.value = loadInternal()
            loaded = true
        }
    }

    private fun loadInternal(): AnkiCredentials? {
        val encUser = prefs.getString(KEY_USERNAME, null) ?: return null
        val encHkey = prefs.getString(KEY_HKEY, null) ?: return null
        val encEndpoint = prefs.getString(KEY_ENDPOINT, null)
        return runCatching {
            AnkiCredentials(
                username = decrypt(encUser),
                hkey = decrypt(encHkey),
                syncEndpoint = encEndpoint?.let(::decrypt)?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

    private fun getOrCreateKey(): SecretKey {
        cachedKey?.let { return it }
        synchronized(loadLock) {
            cachedKey?.let { return it }
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedKey = existing
                return existing
            }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            return generator.generateKey().also { cachedKey = it }
        }
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private companion object {
        const val PREFS_NAME = "watchanki_secure_creds"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "watchanki_ankiweb_master_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_USERNAME = "enc_username"
        const val KEY_HKEY = "enc_hkey"
        const val KEY_ENDPOINT = "enc_endpoint"
    }
}
