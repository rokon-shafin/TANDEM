package com.tandem.mobile.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.gson.Gson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SessionTokenStore {
    fun read(): TokenState?
    fun write(tokens: TokenResponse)
    fun updateAccess(tokens: TokenResponse)
    fun clear()
    fun readDeviceAppearance(): DeviceAppearance?
    fun writeDeviceAppearance(value: DeviceAppearance)
}

data class PendingSessionRevocation(val id: String, val refreshToken: String)

interface PendingLogoutTokenStore {
    fun queueLogout(tokens: TokenState): String
    fun pendingLogouts(): List<PendingSessionRevocation>
    fun completeLogout(id: String)
}

/** Tokens are encrypted with a non-exportable Android Keystore AES key; preferences contain ciphertext only. */
class TokenVault(context: android.content.Context) : SessionTokenStore, PendingLogoutTokenStore {
    private val prefs = context.getSharedPreferences("tandem_secure_v1", android.content.Context.MODE_PRIVATE)
    private val appearancePrefs = context.getSharedPreferences("tandem_appearance_v1", android.content.Context.MODE_PRIVATE)
    private val gson = Gson()

    // In-memory caches, keyed by the stored ciphertext / raw preference value
    // so a write from another TokenVault instance is still picked up. Without
    // this, every API request paid for a Keystore load, an AES-GCM decrypt and
    // a Gson parse (the auth interceptor reads the vault per request), all
    // serialised on this object's monitor. Tokens stay encrypted at rest.
    private var cachedCiphertext: String? = null
    private var cachedIv: String? = null
    private var cachedTokens: TokenState? = null
    private var cachedAppearanceRaw: String? = null
    private var cachedAppearance: DeviceAppearance? = null
    private var cachedKey: SecretKey? = null

    @Synchronized override fun readDeviceAppearance(): DeviceAppearance? {
        val raw = appearancePrefs.getString("preference", null)
        if (raw != null && raw == cachedAppearanceRaw) return cachedAppearance
        val parsed = runCatching {
            gson.fromJson(raw, DeviceAppearance::class.java)
        }.getOrNull()
        cachedAppearanceRaw = raw
        cachedAppearance = parsed
        return parsed
    }

    @Synchronized override fun writeDeviceAppearance(value: DeviceAppearance) {
        val raw = gson.toJson(value)
        check(appearancePrefs.edit().putString("preference", raw).commit()) {
            "Android appearance preference could not be persisted."
        }
        cachedAppearanceRaw = raw
        cachedAppearance = value
    }

    @Synchronized override fun read(): TokenState? {
        val ivValue = prefs.getString("iv", null)
        val ciphertextValue = prefs.getString("ciphertext", null)
        if (ivValue != null && ciphertextValue != null &&
            ivValue == cachedIv && ciphertextValue == cachedCiphertext
        ) {
            return cachedTokens
        }
        val parsed = runCatching {
            val iv = Base64.decode(ivValue, Base64.NO_WRAP)
            val encrypted = Base64.decode(ciphertextValue, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            gson.fromJson(String(cipher.doFinal(encrypted), Charsets.UTF_8), TokenState::class.java)
        }.getOrNull()
        cachedIv = ivValue
        cachedCiphertext = ciphertextValue
        cachedTokens = parsed
        return parsed
    }

    @Synchronized override fun write(tokens: TokenResponse) {
        val value = TokenState(tokens.accessToken, tokens.refreshToken, tokens.user.id, tokens.user.displayName, tokens.user.role, tokens.user.timezone)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(gson.toJson(value).toByteArray(Charsets.UTF_8))
        val ivValue = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ciphertextValue = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        check(prefs.edit().putString("iv", ivValue)
            .putString("ciphertext", ciphertextValue).commit()) {
            "Secure session could not be persisted."
        }
        cachedIv = ivValue
        cachedCiphertext = ciphertextValue
        cachedTokens = value
    }

    @Synchronized override fun updateAccess(tokens: TokenResponse) = write(tokens)
    @Synchronized override fun clear() {
        check(prefs.edit().remove("iv").remove("ciphertext").commit()) { "Stored session could not be cleared." }
        cachedIv = null
        cachedCiphertext = null
        cachedTokens = null
    }

    @Synchronized override fun queueLogout(tokens: TokenState): String {
        require(tokens.refreshToken.isNotBlank()) { "Refresh token is required to queue session revocation." }
        val existing = pendingLogouts().associateBy { it.id }.toMutableMap()
        val id = java.security.MessageDigest.getInstance("SHA-256")
            .digest(tokens.refreshToken.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        existing[id] = PendingSessionRevocation(id, tokens.refreshToken)
        persistPending(existing.values.toList())
        return id
    }

    @Synchronized override fun pendingLogouts(): List<PendingSessionRevocation> {
        val ivValue = prefs.getString("pending_logout_iv", null) ?: return emptyList()
        val ciphertextValue = prefs.getString("pending_logout_ciphertext", null) ?: return emptyList()
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(ivValue, Base64.NO_WRAP)))
            gson.fromJson(String(cipher.doFinal(Base64.decode(ciphertextValue, Base64.NO_WRAP)), Charsets.UTF_8),
                Array<PendingSessionRevocation>::class.java)?.toList().orEmpty()
        }.getOrElse { throw IllegalStateException("Pending sign-out could not be read securely.", it) }
    }

    @Synchronized override fun completeLogout(id: String) {
        persistPending(pendingLogouts().filterNot { it.id == id })
    }

    private fun persistPending(values: List<PendingSessionRevocation>) {
        if (values.isEmpty()) {
            check(prefs.edit().remove("pending_logout_iv").remove("pending_logout_ciphertext").commit()) {
                "Pending sign-out could not be cleared securely."
            }
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(gson.toJson(values).toByteArray(Charsets.UTF_8))
        val ivValue = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ciphertextValue = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        check(prefs.edit().putString("pending_logout_iv", ivValue)
            .putString("pending_logout_ciphertext", ciphertextValue).commit()) {
            "Pending sign-out could not be persisted securely."
        }
    }

    private fun key(): SecretKey {
        cachedKey?.let { return it }
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let {
            cachedKey = it
            return it
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey().also { cachedKey = it }
    }

    companion object { private const val KEY_ALIAS = "tandem_mobile_tokens_v1" }
}

data class TokenState(val accessToken: String, val refreshToken: String, val accountId: Long, val displayName: String, val role: String, val timezone: String? = null)


data class DeviceAppearance(
    val theme: String = "SYSTEM",
    // Default for a device with no saved appearance only. A saved accent in the stored
    // JSON (Ocean included) is read back exactly as the user chose it.
    val accent: String = "INDIGO_DUSK",
    val background: String = "CLOUD",
    val compact: Boolean = false,
    val reduceMotion: Boolean = false,
    // One-time Indigo Dusk prompt: shown once to devices whose saved accent
    // predates the theme, never overrides that saved choice by itself.
    val indigoPromptDismissed: Boolean = false,
    val useSystemFont: Boolean = false
)
