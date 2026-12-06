package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.remote.AppUpdateChecker
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val TAG = "SetupPreferences"
private const val LEGACY_PREFS_NAME = "holmes_setup_prefs"
private val Context.holmesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "holmes_secure_datastore",
)

data class HolmesSetupConfig(
    val setupCompleted: Boolean = false,
    val isLoaded: Boolean = false,
    val accountName: String = "",
    val accountEmail: String = "",
    val geminiApiKey: String = "",
    val githubToken: String = "",
    val hibpApiKey: String = "",
    val updateRepo: String = "",
    val autoUpdateEnabled: Boolean = true,
    val externalSearchConsent: Boolean = false,
    val aiSynthesisConsent: Boolean = false,
    val monitoringEnabled: Boolean = false,
    val monitoringIntervalDays: Int = 7,
    val monitoringEmail: String = "",
    val monitoringDomain: String = "",
    val monitoringRepo: String = "",
    val lastMonitoringRunMillis: Long = 0L,
)

class SetupPreferences(context: Context) {

    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _config = MutableStateFlow(HolmesSetupConfig())
    val config: StateFlow<HolmesSetupConfig> = _config.asStateFlow()

    init {
        ioScope.launch {
            loadOrMigrate()
        }
    }

    private suspend fun loadOrMigrate() {
        try {
            val prefs = appContext.holmesDataStore.data.first()
            val encryptedBlob = prefs[KEY_ENCRYPTED_CONFIG].orEmpty()
            var loaded: HolmesSetupConfig? = null

            if (encryptedBlob.isNotBlank()) {
                val jsonText = KeystoreCryptoManager.decrypt(encryptedBlob)
                if (!jsonText.isNullOrBlank()) {
                    loaded = parseJson(jsonText)
                }
            }

            if (loaded == null) {
                loaded = migrateLegacySharedPreferences()
            }

            val finalConfig = (loaded ?: HolmesSetupConfig()).copy(isLoaded = true)
            _config.value = finalConfig

            val lastSeenVersion = prefs[KEY_LAST_SEEN_VERSION].orEmpty()
            if (lastSeenVersion != BuildConfig.VERSION_NAME) {
                AppUpdateChecker.cleanupOldArtifacts(appContext)
                appContext.holmesDataStore.edit { editPrefs ->
                    editPrefs[KEY_LAST_SEEN_VERSION] = BuildConfig.VERSION_NAME
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read secure DataStore cleanly: ${e.javaClass.simpleName}")
            _config.value = _config.value.copy(isLoaded = true)
        }
    }

    private suspend fun migrateLegacySharedPreferences(): HolmesSetupConfig? {
        val legacy = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        val hasLegacy = legacy.contains("setup_completed") ||
            !legacy.getString("gemini_api_key", "").isNullOrBlank()
        if (!hasLegacy) return null

        val migrated = HolmesSetupConfig(
            setupCompleted = legacy.getBoolean("setup_completed", false),
            isLoaded = true,
            accountName = legacy.getString("account_name", "").orEmpty(),
            accountEmail = legacy.getString("account_email", "").orEmpty(),
            geminiApiKey = legacy.getString("gemini_api_key", "").orEmpty(),
            githubToken = legacy.getString("github_token", "").orEmpty(),
            updateRepo = legacy.getString("update_repo", "").orEmpty(),
            autoUpdateEnabled = legacy.getBoolean("auto_update_enabled", true),
            externalSearchConsent = legacy.getBoolean("setup_completed", false),
            aiSynthesisConsent = legacy.getBoolean("setup_completed", false),
        )
        persistConfig(migrated)
        legacy.edit().clear().apply()
        return migrated
    }

    fun saveSetup(
        accountName: String,
        accountEmail: String,
        geminiApiKey: String,
        githubToken: String,
        hibpApiKey: String = _config.value.hibpApiKey,
        updateRepo: String = _config.value.updateRepo,
        externalSearchConsent: Boolean = true,
        aiSynthesisConsent: Boolean = true,
    ) {
        val updated = _config.value.copy(
            setupCompleted = true,
            isLoaded = true,
            accountName = accountName.trim(),
            accountEmail = accountEmail.trim(),
            geminiApiKey = geminiApiKey.trim(),
            githubToken = githubToken.trim(),
            hibpApiKey = hibpApiKey.trim(),
            updateRepo = updateRepo.trim(),
            externalSearchConsent = externalSearchConsent,
            aiSynthesisConsent = aiSynthesisConsent,
        )
        _config.value = updated
        ioScope.launch { persistConfig(updated) }
    }

    fun saveUpdateSettings(updateRepo: String, autoUpdateEnabled: Boolean) {
        val updated = _config.value.copy(
            updateRepo = updateRepo.trim(),
            autoUpdateEnabled = autoUpdateEnabled,
        )
        _config.value = updated
        ioScope.launch { persistConfig(updated) }
    }

    fun saveMonitoringConfig(
        enabled: Boolean,
        intervalDays: Int,
        email: String,
        domain: String,
        repo: String,
        lastRunMillis: Long = _config.value.lastMonitoringRunMillis,
    ) {
        val updated = _config.value.copy(
            monitoringEnabled = enabled,
            monitoringIntervalDays = intervalDays.coerceIn(1, 30),
            monitoringEmail = email.trim(),
            monitoringDomain = domain.trim(),
            monitoringRepo = repo.trim(),
            lastMonitoringRunMillis = lastRunMillis,
        )
        _config.value = updated
        ioScope.launch { persistConfig(updated) }
    }

    fun updateConsent(externalSearchConsent: Boolean, aiSynthesisConsent: Boolean) {
        val updated = _config.value.copy(
            externalSearchConsent = externalSearchConsent,
            aiSynthesisConsent = aiSynthesisConsent,
        )
        _config.value = updated
        ioScope.launch { persistConfig(updated) }
    }

    fun reopenSetup() {
        val updated = _config.value.copy(setupCompleted = false)
        _config.value = updated
        ioScope.launch { persistConfig(updated) }
    }

    fun clearAll() {
        AppUpdateChecker.cleanupOldArtifacts(appContext)
        appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        _config.value = HolmesSetupConfig(isLoaded = true)
        ioScope.launch {
            appContext.holmesDataStore.edit { it.clear() }
        }
    }

    private suspend fun persistConfig(config: HolmesSetupConfig) {
        try {
            val json = toJson(config)
            val encrypted = KeystoreCryptoManager.encrypt(json)
            appContext.holmesDataStore.edit { prefs ->
                prefs[KEY_ENCRYPTED_CONFIG] = encrypted
                prefs[KEY_LAST_SEEN_VERSION] = BuildConfig.VERSION_NAME
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist encrypted DataStore config: ${e.javaClass.simpleName}")
        }
    }

    private fun toJson(cfg: HolmesSetupConfig): String = JSONObject().apply {
        put("setupCompleted", cfg.setupCompleted)
        put("accountName", cfg.accountName)
        put("accountEmail", cfg.accountEmail)
        put("geminiApiKey", cfg.geminiApiKey)
        put("githubToken", cfg.githubToken)
        put("hibpApiKey", cfg.hibpApiKey)
        put("updateRepo", cfg.updateRepo)
        put("autoUpdateEnabled", cfg.autoUpdateEnabled)
        put("externalSearchConsent", cfg.externalSearchConsent)
        put("aiSynthesisConsent", cfg.aiSynthesisConsent)
        put("monitoringEnabled", cfg.monitoringEnabled)
        put("monitoringIntervalDays", cfg.monitoringIntervalDays)
        put("monitoringEmail", cfg.monitoringEmail)
        put("monitoringDomain", cfg.monitoringDomain)
        put("monitoringRepo", cfg.monitoringRepo)
        put("lastMonitoringRunMillis", cfg.lastMonitoringRunMillis)
    }.toString()

    private fun parseJson(raw: String): HolmesSetupConfig {
        val obj = JSONObject(raw)
        return HolmesSetupConfig(
            setupCompleted = obj.optBoolean("setupCompleted", false),
            isLoaded = true,
            accountName = obj.optString("accountName"),
            accountEmail = obj.optString("accountEmail"),
            geminiApiKey = obj.optString("geminiApiKey"),
            githubToken = obj.optString("githubToken"),
            hibpApiKey = obj.optString("hibpApiKey"),
            updateRepo = obj.optString("updateRepo"),
            autoUpdateEnabled = obj.optBoolean("autoUpdateEnabled", true),
            externalSearchConsent = obj.optBoolean("externalSearchConsent", false),
            aiSynthesisConsent = obj.optBoolean("aiSynthesisConsent", false),
            monitoringEnabled = obj.optBoolean("monitoringEnabled", false),
            monitoringIntervalDays = obj.optInt("monitoringIntervalDays", 7).coerceIn(1, 30),
            monitoringEmail = obj.optString("monitoringEmail"),
            monitoringDomain = obj.optString("monitoringDomain"),
            monitoringRepo = obj.optString("monitoringRepo"),
            lastMonitoringRunMillis = obj.optLong("lastMonitoringRunMillis", 0L),
        )
    }

    companion object {
        private val KEY_ENCRYPTED_CONFIG = stringPreferencesKey("encrypted_config_v2")
        private val KEY_LAST_SEEN_VERSION = stringPreferencesKey("last_seen_version")
    }
}
