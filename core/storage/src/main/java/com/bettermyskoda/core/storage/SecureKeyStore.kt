package com.bettermyskoda.core.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore

/**
 * Stores MySkoda API keys in EncryptedSharedPreferences (Android Keystore backed).
 * Keys never leave the device in plaintext and are never logged.
 * Automatically recovers by clearing the unreadable file if the Android Keystore entry
 * is invalidated (e.g. after an OS upgrade or restore) instead of crash-looping.
 */
class SecureKeyStore(private val context: Context) {

    private val prefs: SharedPreferences by lazy { openOrRecover() }

    fun saveApiKey(accountId: String, apiKey: String) {
        prefs.edit().putString(prefKey(accountId), apiKey).apply()
    }

    fun getApiKey(accountId: String): String? =
        try {
            prefs.getString(prefKey(accountId), null)
        } catch (_: GeneralSecurityException) {
            null
        }

    fun deleteApiKey(accountId: String) {
        prefs.edit().remove(prefKey(accountId)).apply()
    }

    private fun openOrRecover(): SharedPreferences =
        try {
            createEncryptedPrefs()
        } catch (_: GeneralSecurityException) {
            resetKeystoreAndPrefs()
            createEncryptedPrefs()
        } catch (_: IOException) {
            resetKeystoreAndPrefs()
            createEncryptedPrefs()
        }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private fun resetKeystoreAndPrefs() {
        runCatching { context.deleteSharedPreferences(FILE_NAME) }
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            ks.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
        }
    }

    private fun prefKey(accountId: String) = "api_key_$accountId"

    private companion object {
        const val FILE_NAME = "better_myskoda_secure_keys"
    }
}
