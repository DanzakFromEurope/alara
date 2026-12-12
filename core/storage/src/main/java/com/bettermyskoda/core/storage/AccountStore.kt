package com.bettermyskoda.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bettermyskoda.core.common.AppDispatchers
import com.bettermyskoda.core.model.Account
import com.bettermyskoda.core.model.RateLimitInfo
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Persists account metadata (label, VINs, key expiry) in DataStore. API keys are
 * kept separately in [SecureKeyStore].
 */
class AccountStore(
    private val context: Context,
    private val dispatchers: AppDispatchers,
) {

    private val gson = Gson()

    val accounts: Flow<List<Account>> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs -> parseAccounts(prefs[ACCOUNTS_KEY]) }
        .flowOn(dispatchers.io)

    suspend fun addAccount(account: Account) = updateAccounts { current ->
        current + account
    }

    suspend fun removeAccount(accountId: String) = updateAccounts { current ->
        current.filterNot { it.id == accountId }
    }

    suspend fun setKeyExpiry(accountId: String, expiresAtEpochMs: Long) = updateAccounts { current ->
        current.map { account ->
            if (account.id == accountId) account.copy(keyExpiresAtEpochMs = expiresAtEpochMs) else account
        }
    }

    /** Drops all stored quotas (used when the API base URL changes — quotas are per endpoint). */
    suspend fun clearQuotas() = updateAccounts { current ->
        current.map { it.copy(quota = null) }
    }

    suspend fun setLabel(accountId: String, label: String) = updateAccounts { current ->
        current.map { account ->
            if (account.id == accountId) account.copy(label = label) else account
        }
    }

    /** Records the latest `RateLimit-*` headers seen for this account's API key. */
    suspend fun setQuota(accountId: String, quota: RateLimitInfo) = updateAccounts { current ->
        current.map { account ->
            if (account.id == accountId) account.copy(quota = quota) else account
        }
    }

    private suspend fun updateAccounts(transform: (List<Account>) -> List<Account>) =
        withContext(dispatchers.io) {
            context.dataStore.edit { prefs ->
                val current = parseAccounts(prefs[ACCOUNTS_KEY])
                val updated = transform(current)
                prefs[ACCOUNTS_KEY] = gson.toJson(AccountListJson(updated))
            }
        }

    private fun parseAccounts(json: String?): List<Account> =
        json?.let { raw ->
            runCatching { gson.fromJson(raw, AccountListJson::class.java)?.accounts }.getOrNull()
        } ?: emptyList()

    private data class AccountListJson(val accounts: List<Account>?)

    private companion object {
        val ACCOUNTS_KEY = stringPreferencesKey("accounts_json")
        val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "accounts")
    }
}
