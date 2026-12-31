package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ModelTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.visionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "visionlab_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val BIOMETRIC_CONSENT = booleanPreferencesKey("biometric_consent")
        val AUTO_DOWNLOAD_MODELS = booleanPreferencesKey("auto_download_models")
        fun activeModelKey(task: ModelTask) = stringPreferencesKey("active_model_${task.name}")
    }

    val isDarkTheme: Flow<Boolean> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.DARK_THEME] ?: true
    }

    val biometricConsentGranted: Flow<Boolean> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.BIOMETRIC_CONSENT] ?: false
    }

    val autoDownloadModels: Flow<Boolean> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.AUTO_DOWNLOAD_MODELS] ?: true
    }

    fun activeModelId(task: ModelTask): Flow<String?> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.activeModelKey(task)]
    }

    val activeModelMap: Flow<Map<ModelTask, String>> = context.visionDataStore.data.map { prefs ->
        buildMap {
            ModelTask.entries.forEach { task ->
                prefs[Keys.activeModelKey(task)]?.let { put(task, it) }
            }
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.visionDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setBiometricConsent(granted: Boolean) {
        context.visionDataStore.edit { it[Keys.BIOMETRIC_CONSENT] = granted }
    }

    suspend fun setAutoDownloadModels(enabled: Boolean) {
        context.visionDataStore.edit { it[Keys.AUTO_DOWNLOAD_MODELS] = enabled }
    }

    suspend fun setActiveModel(task: ModelTask, modelId: String) {
        context.visionDataStore.edit { it[Keys.activeModelKey(task)] = modelId }
    }
}
