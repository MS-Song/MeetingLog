package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.FreeApiCatalog
import com.example.ai.FreeApiProviderId
import com.example.data.model.AiProviderMode
import com.example.data.model.ThemePreference
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sorokDataStore by preferencesDataStore(name = "sorok_settings")

const val DEFAULT_CUSTOM_GEMINI_MODEL = "gemini-3.8-flash"

data class AppSettings(
    val offlineFirstSpeech: Boolean = true,
    val autoEnhanceWhenOnline: Boolean = true,
    val calendarAutoRoutineEnabled: Boolean = true,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val speechLocaleTag: String = "ko-KR",
    val aiProviderMode: AiProviderMode = AiProviderMode.FIREBASE_AI,
    val externalProviderId: FreeApiProviderId = FreeApiProviderId.GOOGLE_GEMINI,
    val customGeminiModel: String = DEFAULT_CUSTOM_GEMINI_MODEL,
    val customOpenAiEndpoint: String = "",
    val hasCustomGeminiApiKey: Boolean = false,
    val customGeminiApiKeyMask: String = "",
    val providerKeyMasks: Map<FreeApiProviderId, String> = emptyMap(),
    val providerModels: Map<FreeApiProviderId, String> = emptyMap()
) {
    val activeExternalModel: String
        get() = providerModels[externalProviderId]
            ?.takeIf { it.isNotBlank() }
            ?: FreeApiCatalog.getSpec(externalProviderId).defaultModel

    val hasActiveExternalKey: Boolean
        get() = !providerKeyMasks[externalProviderId].isNullOrBlank()

    val activeExternalKeyMask: String
        get() = providerKeyMasks[externalProviderId].orEmpty()
}

class SorokPreferences(
    private val context: Context,
    private val crypto: CryptoManager
) {

    private object Keys {
        val OFFLINE_FIRST_SPEECH = booleanPreferencesKey("offline_first_speech")
        val AUTO_ENHANCE_ONLINE = booleanPreferencesKey("auto_enhance_online")
        val CALENDAR_AUTO_ROUTINE = booleanPreferencesKey("calendar_auto_routine")
        val THEME_PREF = stringPreferencesKey("theme_preference")
        val SPEECH_LOCALE = stringPreferencesKey("speech_locale")
        val AI_PROVIDER_MODE = stringPreferencesKey("ai_provider_mode")
        val EXTERNAL_PROVIDER_ID = stringPreferencesKey("external_provider_id")
        val CUSTOM_GEMINI_MODEL = stringPreferencesKey("custom_gemini_model")
        val ENCRYPTED_GEMINI_API_KEY = stringPreferencesKey("encrypted_gemini_api_key")
        val GEMINI_API_KEY_MASK = stringPreferencesKey("gemini_api_key_mask")
        val CUSTOM_OPENAI_ENDPOINT = stringPreferencesKey("custom_openai_endpoint")

        fun encryptedKeyFor(provider: FreeApiProviderId): Preferences.Key<String> =
            if (provider == FreeApiProviderId.GOOGLE_GEMINI) ENCRYPTED_GEMINI_API_KEY
            else stringPreferencesKey("encrypted_api_key_${provider.name.lowercase()}")

        fun maskKeyFor(provider: FreeApiProviderId): Preferences.Key<String> =
            if (provider == FreeApiProviderId.GOOGLE_GEMINI) GEMINI_API_KEY_MASK
            else stringPreferencesKey("api_key_mask_${provider.name.lowercase()}")

        fun modelKeyFor(provider: FreeApiProviderId): Preferences.Key<String> =
            if (provider == FreeApiProviderId.GOOGLE_GEMINI) CUSTOM_GEMINI_MODEL
            else stringPreferencesKey("model_${provider.name.lowercase()}")
    }

    val settingsFlow: Flow<AppSettings> = context.sorokDataStore.data.map { prefs ->
        val selectedProvider = runCatching {
            FreeApiProviderId.valueOf(
                prefs[Keys.EXTERNAL_PROVIDER_ID] ?: FreeApiProviderId.GOOGLE_GEMINI.name
            )
        }.getOrDefault(FreeApiProviderId.GOOGLE_GEMINI)

        val masks = buildMap {
            FreeApiProviderId.entries.forEach { provider ->
                val encrypted = prefs[Keys.encryptedKeyFor(provider)].orEmpty()
                val mask = prefs[Keys.maskKeyFor(provider)].orEmpty()
                if (encrypted.isNotBlank() && mask.isNotBlank()) {
                    put(provider, mask)
                }
            }
        }

        val models = buildMap {
            FreeApiProviderId.entries.forEach { provider ->
                val storedModel = prefs[Keys.modelKeyFor(provider)]?.takeIf { it.isNotBlank() }
                put(provider, storedModel ?: FreeApiCatalog.getSpec(provider).defaultModel)
            }
        }

        val activeModel = models[selectedProvider] ?: FreeApiCatalog.getSpec(selectedProvider).defaultModel
        val activeMask = masks[selectedProvider].orEmpty()

        AppSettings(
            offlineFirstSpeech = prefs[Keys.OFFLINE_FIRST_SPEECH] ?: true,
            autoEnhanceWhenOnline = prefs[Keys.AUTO_ENHANCE_ONLINE] ?: true,
            calendarAutoRoutineEnabled = prefs[Keys.CALENDAR_AUTO_ROUTINE] ?: true,
            themePreference = runCatching {
                ThemePreference.valueOf(prefs[Keys.THEME_PREF] ?: ThemePreference.SYSTEM.name)
            }.getOrDefault(ThemePreference.SYSTEM),
            speechLocaleTag = prefs[Keys.SPEECH_LOCALE] ?: "ko-KR",
            aiProviderMode = runCatching {
                AiProviderMode.valueOf(prefs[Keys.AI_PROVIDER_MODE] ?: AiProviderMode.FIREBASE_AI.name)
            }.getOrDefault(AiProviderMode.FIREBASE_AI),
            externalProviderId = selectedProvider,
            customGeminiModel = activeModel,
            customOpenAiEndpoint = prefs[Keys.CUSTOM_OPENAI_ENDPOINT].orEmpty(),
            hasCustomGeminiApiKey = activeMask.isNotBlank(),
            customGeminiApiKeyMask = activeMask,
            providerKeyMasks = masks,
            providerModels = models
        )
    }

    suspend fun setOfflineFirstSpeech(enabled: Boolean) {
        context.sorokDataStore.edit { it[Keys.OFFLINE_FIRST_SPEECH] = enabled }
    }

    suspend fun setAutoEnhanceWhenOnline(enabled: Boolean) {
        context.sorokDataStore.edit { it[Keys.AUTO_ENHANCE_ONLINE] = enabled }
    }

    suspend fun setCalendarAutoRoutineEnabled(enabled: Boolean) {
        context.sorokDataStore.edit { it[Keys.CALENDAR_AUTO_ROUTINE] = enabled }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.sorokDataStore.edit { it[Keys.THEME_PREF] = preference.name }
    }

    suspend fun setAiProviderMode(mode: AiProviderMode) {
        context.sorokDataStore.edit { it[Keys.AI_PROVIDER_MODE] = mode.name }
    }

    suspend fun setExternalProvider(providerId: FreeApiProviderId) {
        context.sorokDataStore.edit { prefs ->
            prefs[Keys.EXTERNAL_PROVIDER_ID] = providerId.name
            prefs[Keys.AI_PROVIDER_MODE] = AiProviderMode.CUSTOM_API_KEY.name
        }
    }

    suspend fun setModelForProvider(providerId: FreeApiProviderId, modelId: String) {
        val cleaned = modelId.trim()
        if (cleaned.isNotEmpty()) {
            context.sorokDataStore.edit { it[Keys.modelKeyFor(providerId)] = cleaned }
        }
    }

    suspend fun setCustomOpenAiEndpoint(endpointUrl: String) {
        context.sorokDataStore.edit { it[Keys.CUSTOM_OPENAI_ENDPOINT] = endpointUrl.trim() }
    }

    suspend fun saveProviderApiKey(
        providerId: FreeApiProviderId,
        rawApiKey: String,
        modelId: String? = null,
        customEndpointUrl: String? = null
    ) {
        val trimmed = rawApiKey.trim()
        if (trimmed.isEmpty()) return
        val encrypted = crypto.encryptString(trimmed)
        val mask = buildApiKeyMask(trimmed)
        context.sorokDataStore.edit { prefs ->
            prefs[Keys.encryptedKeyFor(providerId)] = encrypted
            prefs[Keys.maskKeyFor(providerId)] = mask
            prefs[Keys.EXTERNAL_PROVIDER_ID] = providerId.name
            prefs[Keys.AI_PROVIDER_MODE] = AiProviderMode.CUSTOM_API_KEY.name
            if (!modelId.isNullOrBlank()) {
                prefs[Keys.modelKeyFor(providerId)] = modelId.trim()
            }
            if (providerId == FreeApiProviderId.CUSTOM_OPENAI && customEndpointUrl != null) {
                prefs[Keys.CUSTOM_OPENAI_ENDPOINT] = customEndpointUrl.trim()
            }
        }
    }

    suspend fun clearProviderApiKey(providerId: FreeApiProviderId) {
        context.sorokDataStore.edit { prefs ->
            prefs.remove(Keys.encryptedKeyFor(providerId))
            prefs.remove(Keys.maskKeyFor(providerId))
        }
    }

    suspend fun getDecryptedProviderApiKey(providerId: FreeApiProviderId): String? {
        val prefs = context.sorokDataStore.data.first()
        val encrypted = prefs[Keys.encryptedKeyFor(providerId)].orEmpty()
        if (encrypted.isBlank()) return null
        return runCatching { crypto.decryptString(encrypted) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && it != "[복호화 오류]" }
    }

    private fun buildApiKeyMask(key: String): String {
        return when {
            key.length <= 8 -> "••••" + key.takeLast(minOf(2, key.length))
            else -> "${key.take(4)}••••${key.takeLast(4)}"
        }
    }
}
