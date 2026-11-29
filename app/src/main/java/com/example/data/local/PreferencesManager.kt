package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mcq_prefs")

enum class HumanVoiceProvider(val label: String) {
  GEMINI("Gemini Human AI"),
  ELEVEN_LABS("ElevenLabs AI"),
}

data class GeminiApiKeyEntry(
  val id: String = UUID.randomUUID().toString(),
  val label: String,
  val key: String,
) {
  val maskedKey: String
    get() =
      if (key.length <= 10) "••••••"
      else "${key.take(6)}••••${key.takeLast(4)}"
}

data class VoiceSettings(
  val useHumanAiVoice: Boolean = true,
  val humanVoiceProvider: HumanVoiceProvider = HumanVoiceProvider.GEMINI,
  val aiVoiceName: String = "Kore",
  val deviceVoiceName: String = "",
  val aiQuotaSaver: Boolean = true,
  val speechRate: Float = 1.0f,
  val speechPitch: Float = 1.0f,
  val apiKeys: List<GeminiApiKeyEntry> = emptyList(),
  val activeApiKeyId: String = "",
  val autoRotateApiKey: Boolean = true,
  val geminiIntervalSeconds: Int = 21,
  val elevenLabsApiKeys: List<GeminiApiKeyEntry> = emptyList(),
  val activeElevenLabsKeyId: String = "",
  val autoRotateElevenLabsKey: Boolean = true,
  val elevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
  val elevenLabsModelId: String = "eleven_v3",
  val elevenLabsIntervalSeconds: Int = 3,
  val autoDownloadAudioInPractice: Boolean = false,
) {
  val activeApiKey: GeminiApiKeyEntry?
    get() = apiKeys.firstOrNull { it.id == activeApiKeyId } ?: apiKeys.firstOrNull()

  val activeElevenLabsKey: GeminiApiKeyEntry?
    get() =
      elevenLabsApiKeys.firstOrNull { it.id == activeElevenLabsKeyId }
        ?: elevenLabsApiKeys.firstOrNull()
}

class PreferencesManager(private val context: Context) {
  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val pathAdapter =
    moshi.adapter<List<String>>(
      Types.newParameterizedType(List::class.java, String::class.java)
    )
  private val apiKeysAdapter =
    moshi.adapter<List<GeminiApiKeyEntry>>(
      Types.newParameterizedType(List::class.java, GeminiApiKeyEntry::class.java)
    )

  companion object {
    private val KEY_THEME_ID = stringPreferencesKey("selected_theme_id")
    private val KEY_AUTO_READ = booleanPreferencesKey("auto_read_tts")
    private val KEY_CURRENT_PATH = stringPreferencesKey("current_folder_path")
    private val KEY_USE_AI_VOICE = booleanPreferencesKey("voice_use_ai_human")
    private val KEY_HUMAN_VOICE_PROVIDER = stringPreferencesKey("voice_human_provider")
    private val KEY_AI_VOICE_NAME = stringPreferencesKey("voice_ai_persona")
    private val KEY_DEVICE_VOICE_NAME = stringPreferencesKey("voice_device_persona")
    private val KEY_AI_QUOTA_SAVER = booleanPreferencesKey("voice_ai_quota_saver")
    private val KEY_SPEECH_RATE = floatPreferencesKey("voice_speech_rate")
    private val KEY_SPEECH_PITCH = floatPreferencesKey("voice_speech_pitch")
    private val KEY_API_KEYS_JSON = stringPreferencesKey("gemini_api_keys_json")
    private val KEY_ACTIVE_API_KEY_ID = stringPreferencesKey("gemini_active_api_key_id")
    private val KEY_AUTO_ROTATE_API_KEY = booleanPreferencesKey("gemini_auto_rotate_api_key")
    private val KEY_GEMINI_INTERVAL_SEC = intPreferencesKey("gemini_interval_seconds")
    private val KEY_EL_API_KEYS_JSON = stringPreferencesKey("elevenlabs_api_keys_json")
    private val KEY_EL_ACTIVE_KEY_ID = stringPreferencesKey("elevenlabs_active_api_key_id")
    private val KEY_EL_AUTO_ROTATE = booleanPreferencesKey("elevenlabs_auto_rotate_api_key")
    private val KEY_EL_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
    private val KEY_EL_MODEL_ID = stringPreferencesKey("elevenlabs_model_id")
    private val KEY_EL_INTERVAL_SEC = intPreferencesKey("elevenlabs_interval_seconds")
    private val KEY_AUTO_DOWNLOAD_IN_PRACTICE = booleanPreferencesKey("auto_download_audio_in_practice")
    private val KEY_SOURCE_FOLDER_URI = stringPreferencesKey("persisted_source_folder_uri")
    private val KEY_AUDIO_FOLDER_URI = stringPreferencesKey("persisted_audio_folder_uri")
    private val KEY_DRIVE_SOURCE_FOLDER_URL = stringPreferencesKey("persisted_drive_source_folder_url")
    private val KEY_DRIVE_AUDIO_FOLDER_URL = stringPreferencesKey("persisted_drive_audio_folder_url")
    private val KEY_ONLINE_LIBRARY_ENABLED = booleanPreferencesKey("online_library_enabled")
    private val KEY_SYNCED_DRIVE_JSON_IDS = stringSetPreferencesKey("synced_drive_json_file_ids")
    private val KEY_MEMORIZE_AUTO_READ = booleanPreferencesKey("memorize_hands_free_auto_read")
    private val KEY_MEMORIZE_AUTO_WAIT_SEC = intPreferencesKey("memorize_auto_wait_seconds")
    const val DEFAULT_THEME_ID = "nordic_teal"
  }

  val selectedThemeId: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[KEY_THEME_ID] ?: DEFAULT_THEME_ID }

  val autoReadTts: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[KEY_AUTO_READ] ?: true }

  val memorizeAutoRead: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[KEY_MEMORIZE_AUTO_READ] ?: false }

  val memorizeAutoWaitSeconds: Flow<Int> =
    context.dataStore.data.map { prefs -> (prefs[KEY_MEMORIZE_AUTO_WAIT_SEC] ?: 4).coerceIn(2, 15) }

  val savedPath: Flow<List<String>> =
    context.dataStore.data.map { prefs ->
      val raw = prefs[KEY_CURRENT_PATH] ?: return@map emptyList()
      runCatching { pathAdapter.fromJson(raw) }.getOrNull().orEmpty()
    }

  val sourceFolderUri: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[KEY_SOURCE_FOLDER_URI] ?: "" }

  val audioFolderUri: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[KEY_AUDIO_FOLDER_URI] ?: "" }

  val driveSourceFolderUrl: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[KEY_DRIVE_SOURCE_FOLDER_URL] ?: "" }

  val driveAudioFolderUrl: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[KEY_DRIVE_AUDIO_FOLDER_URL] ?: "" }

  val onlineLibraryEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[KEY_ONLINE_LIBRARY_ENABLED] ?: false }

  val syncedDriveJsonFileIds: Flow<Set<String>> =
    context.dataStore.data.map { prefs -> prefs[KEY_SYNCED_DRIVE_JSON_IDS] ?: emptySet() }

  val voiceSettings: Flow<VoiceSettings> =
    context.dataStore.data.map { prefs ->
      val rawKeys = prefs[KEY_API_KEYS_JSON]
      val parsedKeys =
        if (rawKeys.isNullOrBlank()) emptyList()
        else runCatching { apiKeysAdapter.fromJson(rawKeys) }.getOrNull().orEmpty()
      val rawElKeys = prefs[KEY_EL_API_KEYS_JSON]
      val parsedElKeys =
        if (rawElKeys.isNullOrBlank()) emptyList()
        else runCatching { apiKeysAdapter.fromJson(rawElKeys) }.getOrNull().orEmpty()
      val provider =
        prefs[KEY_HUMAN_VOICE_PROVIDER]?.let { name ->
          runCatching { HumanVoiceProvider.valueOf(name) }.getOrNull()
        } ?: HumanVoiceProvider.GEMINI

      VoiceSettings(
        useHumanAiVoice = prefs[KEY_USE_AI_VOICE] ?: true,
        humanVoiceProvider = provider,
        aiVoiceName = prefs[KEY_AI_VOICE_NAME] ?: "Kore",
        deviceVoiceName = prefs[KEY_DEVICE_VOICE_NAME] ?: "",
        aiQuotaSaver = prefs[KEY_AI_QUOTA_SAVER] ?: true,
        speechRate = prefs[KEY_SPEECH_RATE] ?: 1.0f,
        speechPitch = prefs[KEY_SPEECH_PITCH] ?: 1.0f,
        apiKeys = parsedKeys,
        activeApiKeyId = prefs[KEY_ACTIVE_API_KEY_ID] ?: "",
        autoRotateApiKey = prefs[KEY_AUTO_ROTATE_API_KEY] ?: true,
        geminiIntervalSeconds = (prefs[KEY_GEMINI_INTERVAL_SEC] ?: 21).coerceIn(3, 120),
        elevenLabsApiKeys = parsedElKeys,
        activeElevenLabsKeyId = prefs[KEY_EL_ACTIVE_KEY_ID] ?: "",
        autoRotateElevenLabsKey = prefs[KEY_EL_AUTO_ROTATE] ?: true,
        elevenLabsVoiceId = prefs[KEY_EL_VOICE_ID]?.ifBlank { null } ?: "EXAVITQu4vr4xnSDxMaL",
        elevenLabsModelId = prefs[KEY_EL_MODEL_ID]?.ifBlank { null } ?: "eleven_v3",
        elevenLabsIntervalSeconds = (prefs[KEY_EL_INTERVAL_SEC] ?: 3).coerceIn(1, 60),
        autoDownloadAudioInPractice = prefs[KEY_AUTO_DOWNLOAD_IN_PRACTICE] ?: false,
      )
    }

  suspend fun setThemeId(themeId: String) {
    context.dataStore.edit { prefs -> prefs[KEY_THEME_ID] = themeId }
  }

  suspend fun setAutoReadTts(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_AUTO_READ] = enabled }
  }

  suspend fun setSavedPath(path: List<String>) {
    context.dataStore.edit { prefs -> prefs[KEY_CURRENT_PATH] = pathAdapter.toJson(path) }
  }

  suspend fun setUseHumanAiVoice(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_USE_AI_VOICE] = enabled }
  }

  suspend fun setHumanVoiceProvider(provider: HumanVoiceProvider) {
    context.dataStore.edit { prefs -> prefs[KEY_HUMAN_VOICE_PROVIDER] = provider.name }
  }

  suspend fun setAiVoiceName(name: String) {
    context.dataStore.edit { prefs -> prefs[KEY_AI_VOICE_NAME] = name }
  }

  suspend fun setDeviceVoiceName(name: String) {
    context.dataStore.edit { prefs -> prefs[KEY_DEVICE_VOICE_NAME] = name }
  }

  suspend fun setAiQuotaSaver(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_AI_QUOTA_SAVER] = enabled }
  }

  suspend fun setSpeechRate(rate: Float) {
    context.dataStore.edit { prefs -> prefs[KEY_SPEECH_RATE] = rate.coerceIn(0.65f, 1.4f) }
  }

  suspend fun setSpeechPitch(pitch: Float) {
    context.dataStore.edit { prefs -> prefs[KEY_SPEECH_PITCH] = pitch.coerceIn(0.8f, 1.25f) }
  }

  private fun normalizeApiKey(rawKey: String): String {
    return rawKey
      .replace(Regex("[\\s\\u200B-\\u200D\\uFEFF]+"), "")
      .removePrefix("Bearer")
      .removePrefix("xi-api-key:")
      .removePrefix("x-goog-api-key:")
      .trim('"', '\'', ':', ' ')
  }

  suspend fun addApiKey(label: String, rawKey: String) {
    val trimmedKey = normalizeApiKey(rawKey)
    if (trimmedKey.isEmpty()) return
    context.dataStore.edit { prefs ->
      val existing =
        prefs[KEY_API_KEYS_JSON]?.let {
          runCatching { apiKeysAdapter.fromJson(it) }.getOrNull()
        }.orEmpty()
      val dup = existing.firstOrNull { it.key == trimmedKey }
      if (dup != null) {
        prefs[KEY_ACTIVE_API_KEY_ID] = dup.id
        return@edit
      }
      val resolvedLabel = label.trim().ifBlank { "Key ${existing.size + 1}" }
      val entry = GeminiApiKeyEntry(label = resolvedLabel, key = trimmedKey)
      val next = existing + entry
      prefs[KEY_API_KEYS_JSON] = apiKeysAdapter.toJson(next)
      prefs[KEY_ACTIVE_API_KEY_ID] = entry.id
    }
  }

  suspend fun selectActiveApiKey(id: String) {
    context.dataStore.edit { prefs -> prefs[KEY_ACTIVE_API_KEY_ID] = id }
  }

  suspend fun deleteApiKey(id: String) {
    context.dataStore.edit { prefs ->
      val existing =
        prefs[KEY_API_KEYS_JSON]?.let {
          runCatching { apiKeysAdapter.fromJson(it) }.getOrNull()
        }.orEmpty()
      val next = existing.filterNot { it.id == id }
      prefs[KEY_API_KEYS_JSON] = apiKeysAdapter.toJson(next)
      if (prefs[KEY_ACTIVE_API_KEY_ID] == id) {
        prefs[KEY_ACTIVE_API_KEY_ID] = next.firstOrNull()?.id ?: ""
      }
    }
  }

  suspend fun setAutoRotateApiKey(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_AUTO_ROTATE_API_KEY] = enabled }
  }

  suspend fun setGeminiIntervalSeconds(seconds: Int) {
    context.dataStore.edit { prefs -> prefs[KEY_GEMINI_INTERVAL_SEC] = seconds.coerceIn(3, 120) }
  }

  suspend fun addElevenLabsApiKey(label: String, rawKey: String) {
    val trimmedKey = normalizeApiKey(rawKey)
    if (trimmedKey.isEmpty()) return
    context.dataStore.edit { prefs ->
      val existing =
        prefs[KEY_EL_API_KEYS_JSON]?.let {
          runCatching { apiKeysAdapter.fromJson(it) }.getOrNull()
        }.orEmpty()
      val dup = existing.firstOrNull { it.key == trimmedKey }
      if (dup != null) {
        prefs[KEY_EL_ACTIVE_KEY_ID] = dup.id
        return@edit
      }
      val resolvedLabel = label.trim().ifBlank { "ElevenLabs Key ${existing.size + 1}" }
      val entry = GeminiApiKeyEntry(label = resolvedLabel, key = trimmedKey)
      val next = existing + entry
      prefs[KEY_EL_API_KEYS_JSON] = apiKeysAdapter.toJson(next)
      prefs[KEY_EL_ACTIVE_KEY_ID] = entry.id
    }
  }

  suspend fun selectActiveElevenLabsApiKey(id: String) {
    context.dataStore.edit { prefs -> prefs[KEY_EL_ACTIVE_KEY_ID] = id }
  }

  suspend fun deleteElevenLabsApiKey(id: String) {
    context.dataStore.edit { prefs ->
      val existing =
        prefs[KEY_EL_API_KEYS_JSON]?.let {
          runCatching { apiKeysAdapter.fromJson(it) }.getOrNull()
        }.orEmpty()
      val next = existing.filterNot { it.id == id }
      prefs[KEY_EL_API_KEYS_JSON] = apiKeysAdapter.toJson(next)
      if (prefs[KEY_EL_ACTIVE_KEY_ID] == id) {
        prefs[KEY_EL_ACTIVE_KEY_ID] = next.firstOrNull()?.id ?: ""
      }
    }
  }

  suspend fun setAutoRotateElevenLabsKey(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_EL_AUTO_ROTATE] = enabled }
  }

  suspend fun setElevenLabsVoiceId(voiceId: String) {
    val cleaned = voiceId.trim().ifBlank { "EXAVITQu4vr4xnSDxMaL" }
    context.dataStore.edit { prefs -> prefs[KEY_EL_VOICE_ID] = cleaned }
  }

  suspend fun setElevenLabsModelId(modelId: String) {
    val cleaned = modelId.trim().ifBlank { "eleven_v3" }
    context.dataStore.edit { prefs -> prefs[KEY_EL_MODEL_ID] = cleaned }
  }

  suspend fun setElevenLabsIntervalSeconds(seconds: Int) {
    context.dataStore.edit { prefs -> prefs[KEY_EL_INTERVAL_SEC] = seconds.coerceIn(1, 60) }
  }

  suspend fun setAutoDownloadAudioInPractice(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_AUTO_DOWNLOAD_IN_PRACTICE] = enabled }
  }

  suspend fun setSourceFolderUri(uriString: String) {
    context.dataStore.edit { prefs -> prefs[KEY_SOURCE_FOLDER_URI] = uriString }
  }

  suspend fun setAudioFolderUri(uriString: String) {
    context.dataStore.edit { prefs -> prefs[KEY_AUDIO_FOLDER_URI] = uriString }
  }

  suspend fun setDriveSourceFolderUrl(url: String) {
    context.dataStore.edit { prefs -> prefs[KEY_DRIVE_SOURCE_FOLDER_URL] = url.trim() }
  }

  suspend fun setDriveAudioFolderUrl(url: String) {
    context.dataStore.edit { prefs -> prefs[KEY_DRIVE_AUDIO_FOLDER_URL] = url.trim() }
  }

  suspend fun setOnlineLibraryEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_ONLINE_LIBRARY_ENABLED] = enabled }
  }

  suspend fun getSyncedDriveJsonFileIdsOnce(): Set<String> {
    return syncedDriveJsonFileIds.first()
  }

  suspend fun addSyncedDriveJsonFileIds(ids: Collection<String>) {
    if (ids.isEmpty()) return
    context.dataStore.edit { prefs ->
      val current = prefs[KEY_SYNCED_DRIVE_JSON_IDS] ?: emptySet()
      prefs[KEY_SYNCED_DRIVE_JSON_IDS] = current + ids
    }
  }

  suspend fun setSyncedDriveJsonFileIds(ids: Set<String>) {
    context.dataStore.edit { prefs -> prefs[KEY_SYNCED_DRIVE_JSON_IDS] = ids }
  }

  suspend fun setMemorizeAutoRead(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[KEY_MEMORIZE_AUTO_READ] = enabled }
  }

  suspend fun setMemorizeAutoWaitSeconds(seconds: Int) {
    context.dataStore.edit { prefs -> prefs[KEY_MEMORIZE_AUTO_WAIT_SEC] = seconds.coerceIn(2, 15) }
  }
}
