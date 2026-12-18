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

/** Tokens are encrypted with a non-exportable Android Keystore AES key; preferences contain ciphertext only. */
class TokenVault(context: android.content.Context) : SessionTokenStore {
    private val prefs = context.getSharedPreferences("tandem_secure_v1", android.content.Context.MODE_PRIVATE)
    private val appearancePrefs = context.getSharedPreferences("tandem_appearance_v1", android.content.Context.MODE_PRIVATE)
    private val gson = Gson()

    @Synchronized override fun readDeviceAppearance(): DeviceAppearance? = runCatching {
        gson.fromJson(appearancePrefs.getString("preference", null), DeviceAppearance::class.java)
    }.getOrNull()

    @Synchronized override fun writeDeviceAppearance(value: DeviceAppearance) {
        check(appearancePrefs.edit().putString("preference", gson.toJson(value)).commit()) {
            "Android appearance preference could not be persisted."
        }
    }
    @Synchronized override fun read(): TokenState? = runCatching {
        val iv = Base64.decode(prefs.getString("iv", null), Base64.NO_WRAP)
        val encrypted = Base64.decode(prefs.getString("ciphertext", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        gson.fromJson(String(cipher.doFinal(encrypted), Charsets.UTF_8), TokenState::class.java)
    }.getOrNull()

    @Synchronized override fun write(tokens: TokenResponse) {
        val value = TokenState(tokens.accessToken, tokens.refreshToken, tokens.user.id, tokens.user.displayName, tokens.user.role, tokens.user.timezone)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(gson.toJson(value).toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP)).commit()) {
            "Secure session could not be persisted."
        }
    }

    @Synchronized override fun updateAccess(tokens: TokenResponse) = write(tokens)
    @Synchronized override fun clear() { check(prefs.edit().clear().commit()) { "Stored session could not be cleared." } }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    companion object { private const val KEY_ALIAS = "tandem_mobile_tokens_v1" }
}

data class TokenState(val accessToken: String, val refreshToken: String, val accountId: Long, val displayName: String, val role: String, val timezone: String? = null)


data class DeviceAppearance(
    val theme: String = "SYSTEM",
    val accent: String = "OCEAN",
    val background: String = "CLOUD",
    val compact: Boolean = false,
    val reduceMotion: Boolean = false
)
