package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "AiVoiceEngine"
private const val TTS_MODEL_NAME = "gemini-3.1-flash-tts-preview"
private const val VOICE_FOLDER_NAME = "voice_audio"
private const val TRAILING_SILENCE_MS = 320

data class AiVoicePersona(
  val id: String,
  val label: String,
  val description: String,
)

object AiVoicePersonas {
  val all =
    listOf(
      AiVoicePersona("Kore", "Kore", "Warm & clear female instructor"),
      AiVoicePersona("Aoede", "Aoede", "Expressive & melodic female voice"),
      AiVoicePersona("Zephyr", "Zephyr", "Bright & natural conversational"),
      AiVoicePersona("Charon", "Charon", "Calm & deep male professor"),
      AiVoicePersona("Puck", "Puck", "Crisp & energetic male voice"),
    )
}

data class ElevenLabsVoicePreset(
  val id: String,
  val label: String,
  val description: String,
)

object ElevenLabsVoicePresets {
  val all =
    listOf(
      ElevenLabsVoicePreset("EXAVITQu4vr4xnSDxMaL", "Sarah", "Warm & clear female instructor"),
      ElevenLabsVoicePreset("9BWtsMINqrJLrRacOk9x", "Aria", "Expressive & bright narrator"),
      ElevenLabsVoicePreset("IKne3meq5aSn9XLyUdCD", "Charlie", "Natural & calm male voice"),
      ElevenLabsVoicePreset("pNInz6obpgDQGcFmaJgB", "Adam", "Deep & studio clear male"),
      ElevenLabsVoicePreset("nPczCjzI2devNBz1zQrb", "Brian", "Rich & articulate professor"),
      ElevenLabsVoicePreset("JBFqnCBsd6RMkjVDRZzb", "George", "Calm British narrator"),
    )
}

data class ElevenLabsModelOption(
  val id: String,
  val label: String,
  val description: String,
)

object ElevenLabsModels {
  val all =
    listOf(
      ElevenLabsModelOption("eleven_v3", "Eleven v3 (Best Bengali)", "70+ languages · clearest Bengali pronunciation"),
      ElevenLabsModelOption("eleven_flash_v2_5", "Flash v2.5 (Fast · 50% Credit)", "32 languages · ultra-fast & half credits"),
      ElevenLabsModelOption("eleven_multilingual_v2", "Multilingual v2", "Classic expressive studio speech"),
    )
}

data class CachedVoiceStats(
  val clipCount: Int = 0,
  val totalBytes: Long = 0L,
  val folderName: String = VOICE_FOLDER_NAME,
)

sealed interface AiSynthesisResult {
  data class Success(val audioFile: File) : AiSynthesisResult

  data class Error(val message: String) : AiSynthesisResult
}

sealed interface ApiKeySynthesisOutcome {
  data class Success(val audioFile: File) : ApiKeySynthesisOutcome

  data class RateLimited(
    val message: String,
    val retryAfterSeconds: Int?,
    val isHardZero: Boolean = false,
  ) : ApiKeySynthesisOutcome

  data class InvalidKey(val message: String) : ApiKeySynthesisOutcome

  data class Error(val message: String) : ApiKeySynthesisOutcome
}

class AiVoiceEngine(private val context: Context) {
  private val modelCache = mutableMapOf<String, GenerativeModel>()
  private val voiceDir: File by lazy {
    File(context.filesDir, VOICE_FOLDER_NAME).apply { mkdirs() }
  }

  private val _cachedStats = MutableStateFlow(CachedVoiceStats())
  val cachedStats: StateFlow<CachedVoiceStats> = _cachedStats.asStateFlow()

  private val _cachedTextHashes = MutableStateFlow<Set<String>>(emptySet())
  val cachedTextHashes: StateFlow<Set<String>> = _cachedTextHashes.asStateFlow()

  @Volatile private var activeMediaPlayer: MediaPlayer? = null
  @Volatile private var quotaCooldownUntilMillis: Long = 0L

  init {
    refreshCacheStats()
  }

  fun isInQuotaCooldown(): Boolean = System.currentTimeMillis() < quotaCooldownUntilMillis

  fun resetQuotaCooldown() {
    quotaCooldownUntilMillis = 0L
  }

  fun refreshCacheStats() {
    val files = voiceDir.listFiles()?.filter { it.isFile && it.length() > 44L }.orEmpty()
    val hashes =
      files.mapNotNullTo(HashSet()) { file ->
        val prefix = file.name.substringBefore('_', "")
        prefix.takeIf { it.length >= 12 }
      }
    _cachedTextHashes.value = hashes
    _cachedStats.value =
      CachedVoiceStats(
        clipCount = files.size,
        totalBytes = files.sumOf { it.length() },
        folderName = VOICE_FOLDER_NAME,
      )
  }

  @OptIn(PublicPreviewAPI::class)
  private fun getModel(voiceName: String): GenerativeModel {
    return modelCache.getOrPut(voiceName) {
      val config = generationConfig {
        responseModalities = listOf(ResponseModality.AUDIO)
        speechConfig = SpeechConfig(voice = Voice(voiceName))
      }
      Firebase.ai.generativeModel(
        modelName = TTS_MODEL_NAME,
        generationConfig = config,
      )
    }
  }

  fun findCachedAudioFile(text: String, preferredVoiceName: String): File? {
    val hash = textHash(text)
    val safeVoice = preferredVoiceName.lowercase().replace(Regex("[^a-z0-9]"), "")
    val supportedExts = listOf("wav", "mp3", "ogg", "m4a")
    for (ext in supportedExts) {
      val exact = File(voiceDir, "${hash}_${safeVoice}.$ext")
      if (exact.exists() && exact.length() > 44L) {
        return exact
      }
    }
    // If offline or missing preferred voice file, reuse any cached voice for the same text
    return voiceDir
      .listFiles { _, name -> name.startsWith("${hash}_") }
      ?.firstOrNull { it.isFile && it.length() > 44L }
  }

  fun findCachedGeminiAudioFile(text: String, preferredVoiceName: String): File? {
    val hash = textHash(text)
    val safeVoice = preferredVoiceName.lowercase().replace(Regex("[^a-z0-9]"), "")
    val supportedExts = listOf("wav", "mp3", "ogg", "m4a")
    for (ext in supportedExts) {
      val exact = File(voiceDir, "${hash}_${safeVoice}.$ext")
      if (exact.exists() && exact.length() > 44L) {
        return exact
      }
    }
    val personaTags = AiVoicePersonas.all.map { it.id.lowercase() }.toSet()
    return voiceDir
      .listFiles { _, name ->
        if (!name.startsWith("${hash}_")) return@listFiles false
        val afterHash = name.substringAfter("${hash}_").substringBeforeLast('.')
        afterHash in personaTags
      }
      ?.firstOrNull { it.isFile && it.length() > 44L }
  }

  fun findCachedDeviceTtsFile(text: String): File? {
    val hash = textHash(text)
    for (tag in listOf("gneural", "ghd")) {
      val f = File(voiceDir, "${hash}_${tag}.wav")
      if (f.exists() && f.length() > 44L) return f
    }
    return null
  }

  private fun elevenLabsTag(voiceId: String, modelId: String): String {
    val safeVoice = voiceId.lowercase().replace(Regex("[^a-z0-9]"), "").take(10).ifBlank { "default" }
    val safeModel = modelId.lowercase().replace(Regex("[^a-z0-9]"), "").take(10).ifBlank { "v3" }
    return "el_${safeVoice}_${safeModel}"
  }

  fun elevenLabsCacheTag(voiceId: String, modelId: String): String = elevenLabsTag(voiceId, modelId)

  fun computeTextHash(text: String): String = textHash(text)

  fun findCachedExternalSyncAudioFile(
    text: String,
    preferredExtensions: List<String> = listOf("mp3", "wav", "ogg", "m4a"),
  ): File? {
    val hash = textHash(text)
    for (ext in preferredExtensions) {
      for (tag in listOf("el_extsync", "extsync")) {
        val candidate = File(voiceDir, "${hash}_${tag}.$ext")
        if (candidate.exists() && candidate.length() > 44L) {
          return candidate
        }
      }
    }
    return null
  }

  fun importExternalAudioToCache(
    textHash: String,
    cacheTag: String,
    ext: String,
    refreshStatsNow: Boolean = true,
    openInputStream: () -> java.io.InputStream?,
  ): Boolean {
    val safeHash = textHash.lowercase().replace(Regex("[^0-9a-f]"), "").take(24)
    if (safeHash.length < 12) return false
    val safeTag = cacheTag.lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "extsync" }
    val safeExt =
      ext.lowercase().trimStart('.').takeIf { it in setOf("mp3", "wav", "ogg", "m4a") } ?: "mp3"

    voiceDir.mkdirs()
    val exactTarget = File(voiceDir, "${safeHash}_${safeTag}.$safeExt")
    if (exactTarget.exists() && exactTarget.length() > 44L) {
      return false
    }
    val isGenericSyncTag = safeTag == "extsync" || safeTag == "el_extsync"
    if (isGenericSyncTag) {
      val alreadyHasFamily =
        voiceDir.listFiles { _, name ->
          name.startsWith("${safeHash}_") && name.endsWith(".$safeExt", ignoreCase = true)
        }?.any { it.isFile && it.length() > 44L } == true
      if (alreadyHasFamily) return false
    }

    val bytes = runCatching { openInputStream()?.use { it.readBytes() } }.getOrNull() ?: return false
    if (bytes.size <= 44) return false

    val tmp = File(voiceDir, "${safeHash}_${safeTag}.tmp")
    return try {
      tmp.writeBytes(bytes)
      if (!tmp.renameTo(exactTarget)) {
        exactTarget.writeBytes(bytes)
        tmp.delete()
      }
      if (refreshStatsNow) {
        refreshCacheStats()
      }
      true
    } catch (_: Exception) {
      runCatching { tmp.delete() }
      false
    }
  }

  fun findCachedElevenLabsAudioFile(text: String, voiceId: String, modelId: String): File? {
    val hash = textHash(text)
    val exactTag = elevenLabsTag(voiceId, modelId)
    for (ext in listOf("mp3", "wav", "ogg", "m4a")) {
      val exact = File(voiceDir, "${hash}_${exactTag}.$ext")
      if (exact.exists() && exact.length() > 44L) {
        return exact
      }
    }
    return voiceDir
      .listFiles { _, name -> name.startsWith("${hash}_el_") }
      ?.firstOrNull { it.isFile && it.length() > 44L }
  }

  suspend fun synthesizeWithUserApiKey(
    text: String,
    voiceName: String,
    apiKey: String,
    saveToPersistentCache: Boolean = true,
  ): ApiKeySynthesisOutcome {
    findCachedGeminiAudioFile(text, voiceName)?.let { cached ->
      return ApiKeySynthesisOutcome.Success(cached)
    }

    val trimmedKey = apiKey.trim()
    if (trimmedKey.isEmpty()) {
      return ApiKeySynthesisOutcome.InvalidKey("Gemini API Key দেওয়া হয়নি।")
    }

    return try {
      withTimeout(35_000L) {
        withContext(Dispatchers.IO) {
          val prompt =
            "Read the following aloud naturally like an articulate human teacher. Pronounce Bengali and English words clearly, finish the final word completely, and pause gently at punctuation. Output only the spoken reading:\n\n$text"

          val payload =
            org.json.JSONObject().apply {
              put(
                "contents",
                org.json.JSONArray().put(
                  org.json.JSONObject().put(
                    "parts",
                    org.json.JSONArray().put(
                      org.json.JSONObject().put("text", prompt)
                    ),
                  )
                ),
              )
              put(
                "generationConfig",
                org.json.JSONObject().apply {
                  put("responseModalities", org.json.JSONArray().put("AUDIO"))
                  put(
                    "speechConfig",
                    org.json.JSONObject().put(
                      "voiceConfig",
                      org.json.JSONObject().put(
                        "prebuiltVoiceConfig",
                        org.json.JSONObject().put("voiceName", voiceName),
                      ),
                    ),
                  )
                },
              )
            }

          val endpoint =
            java.net.URL(
              "https://generativelanguage.googleapis.com/v1beta/models/$TTS_MODEL_NAME:generateContent"
            )
          val conn = (endpoint.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 35_000
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", trimmedKey)
          }

          try {
            conn.outputStream.use { out ->
              out.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
              val root = org.json.JSONObject(body)
              val parts =
                root
                  .optJSONArray("candidates")
                  ?.optJSONObject(0)
                  ?.optJSONObject("content")
                  ?.optJSONArray("parts")

              var inlineDataBytes: ByteArray? = null
              var inlineMimeType = ""
              if (parts != null) {
                for (i in 0 until parts.length()) {
                  val part = parts.optJSONObject(i) ?: continue
                  val inline = part.optJSONObject("inlineData") ?: continue
                  val mime = inline.optString("mimeType", "")
                  val b64 = inline.optString("data", "")
                  if (b64.isNotBlank() && (mime.startsWith("audio/", ignoreCase = true) || mime.isBlank())) {
                    inlineDataBytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    inlineMimeType = mime.ifBlank { "audio/L16;rate=24000" }
                    break
                  }
                }
              }

              if (inlineDataBytes != null && inlineDataBytes.isNotEmpty()) {
                val savedFile =
                  if (saveToPersistentCache) {
                    saveAudioToPersistentFolder(
                      text = text,
                      voiceName = voiceName,
                      rawBytes = inlineDataBytes,
                      mimeType = inlineMimeType,
                    ).also { refreshCacheStats() }
                  } else {
                    saveAudioToTempFile(
                      rawBytes = inlineDataBytes,
                      mimeType = inlineMimeType,
                    )
                  }
                ApiKeySynthesisOutcome.Success(savedFile)
              } else {
                ApiKeySynthesisOutcome.Error("Gemini AI থেকে খালি অডিও পাওয়া গেছে।")
              }
            } else {
              classifyRestError(code, body, conn.getHeaderField("Retry-After"))
            }
          } finally {
            conn.disconnect()
          }
        }
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "User API key Gemini TTS timed out", e)
      ApiKeySynthesisOutcome.Error("Gemini AI সার্ভার থেকে উত্তর আসতে দেরি হচ্ছে (টাইমআউট)।")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "User API key Gemini TTS failed", e)
      ApiKeySynthesisOutcome.Error(e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি হয়েছে।")
    }
  }

  suspend fun synthesizeWithElevenLabs(
    text: String,
    voiceId: String,
    modelId: String,
    apiKey: String,
    saveToPersistentCache: Boolean = true,
  ): ApiKeySynthesisOutcome {
    val resolvedVoiceId = voiceId.trim().ifBlank { "EXAVITQu4vr4xnSDxMaL" }
    val resolvedModelId = modelId.trim().ifBlank { "eleven_v3" }
    findCachedElevenLabsAudioFile(text, resolvedVoiceId, resolvedModelId)?.let { cached ->
      return ApiKeySynthesisOutcome.Success(cached)
    }

    val trimmedKey = apiKey.trim()
    if (trimmedKey.isEmpty()) {
      return ApiKeySynthesisOutcome.InvalidKey("ElevenLabs API Key দেওয়া হয়নি।")
    }

    return try {
      withTimeout(35_000L) {
        withContext(Dispatchers.IO) {
          val payload =
            org.json.JSONObject().apply {
              put("text", text)
              put("model_id", resolvedModelId)
              put(
                "voice_settings",
                org.json.JSONObject().apply {
                  put("stability", 0.5)
                  put("similarity_boost", 0.78)
                },
              )
            }

          val encodedVoiceId = java.net.URLEncoder.encode(resolvedVoiceId, "UTF-8")
          val endpoint =
            java.net.URL(
              "https://api.elevenlabs.io/v1/text-to-speech/$encodedVoiceId?output_format=mp3_44100_128"
            )
          val conn = (endpoint.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 35_000
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "audio/mpeg")
            setRequestProperty("xi-api-key", trimmedKey)
          }

          try {
            conn.outputStream.use { out ->
              out.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            if (code in 200..299) {
              val audioBytes = conn.inputStream?.use { it.readBytes() } ?: ByteArray(0)
              if (audioBytes.size > 128) {
                val savedFile =
                  if (saveToPersistentCache) {
                    saveTagAudioToPersistentFolder(
                      text = text,
                      tag = elevenLabsTag(resolvedVoiceId, resolvedModelId),
                      ext = "mp3",
                      fileBytes = audioBytes,
                    ).also { refreshCacheStats() }
                  } else {
                    File.createTempFile("preview_el_", ".mp3", context.cacheDir).apply {
                      writeBytes(audioBytes)
                    }
                  }
                ApiKeySynthesisOutcome.Success(savedFile)
              } else {
                ApiKeySynthesisOutcome.Error("ElevenLabs থেকে খালি অডিও পাওয়া গেছে।")
              }
            } else {
              val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
              classifyElevenLabsError(code, errBody, conn.getHeaderField("Retry-After"))
            }
          } finally {
            conn.disconnect()
          }
        }
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "ElevenLabs TTS timed out", e)
      ApiKeySynthesisOutcome.Error("ElevenLabs সার্ভার থেকে উত্তর আসতে দেরি হচ্ছে (টাইমআউট)।")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "ElevenLabs TTS failed", e)
      ApiKeySynthesisOutcome.Error(e.localizedMessage ?: "ElevenLabs নেটওয়ার্ক ত্রুটি হয়েছে।")
    }
  }

  suspend fun synthesizeElevenLabsPreview(
    text: String,
    voiceId: String,
    modelId: String,
    apiKey: String,
  ): ApiKeySynthesisOutcome {
    val resolvedVoiceId = voiceId.trim().ifBlank { "EXAVITQu4vr4xnSDxMaL" }
    val resolvedModelId = modelId.trim().ifBlank { "eleven_v3" }
    val previewDir = File(context.cacheDir, "el_previews").apply { mkdirs() }
    val hash = textHash(text)
    val previewFile = File(previewDir, "${hash}_${elevenLabsTag(resolvedVoiceId, resolvedModelId)}.mp3")
    if (previewFile.exists() && previewFile.length() > 128L) {
      return ApiKeySynthesisOutcome.Success(previewFile)
    }

    val trimmedKey = apiKey.trim()
    if (trimmedKey.isEmpty()) {
      return ApiKeySynthesisOutcome.InvalidKey("ElevenLabs API Key দেওয়া হয়নি।")
    }

    val outcome =
      try {
        withTimeout(30_000L) {
          withContext(Dispatchers.IO) {
            val payload =
              org.json.JSONObject().apply {
                put("text", text)
                put("model_id", resolvedModelId)
                put(
                  "voice_settings",
                  org.json.JSONObject().apply {
                    put("stability", 0.5)
                    put("similarity_boost", 0.78)
                  },
                )
              }

            val encodedVoiceId = java.net.URLEncoder.encode(resolvedVoiceId, "UTF-8")
            val endpoint =
              java.net.URL(
                "https://api.elevenlabs.io/v1/text-to-speech/$encodedVoiceId?output_format=mp3_44100_128"
              )
            val conn = (endpoint.openConnection() as java.net.HttpURLConnection).apply {
              requestMethod = "POST"
              connectTimeout = 20_000
              readTimeout = 30_000
              doInput = true
              doOutput = true
              setRequestProperty("Content-Type", "application/json; charset=UTF-8")
              setRequestProperty("Accept", "audio/mpeg")
              setRequestProperty("xi-api-key", trimmedKey)
            }

            try {
              conn.outputStream.use { out ->
                out.write(payload.toString().toByteArray(Charsets.UTF_8))
              }
              val code = conn.responseCode
              if (code in 200..299) {
                val audioBytes = conn.inputStream?.use { it.readBytes() } ?: ByteArray(0)
                if (audioBytes.size > 128) {
                  previewFile.writeBytes(audioBytes)
                  ApiKeySynthesisOutcome.Success(previewFile)
                } else {
                  ApiKeySynthesisOutcome.Error("ElevenLabs থেকে খালি অডিও পাওয়া গেছে।")
                }
              } else {
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                classifyElevenLabsError(code, errBody, conn.getHeaderField("Retry-After"))
              }
            } finally {
              conn.disconnect()
            }
          }
        }
      } catch (e: TimeoutCancellationException) {
        ApiKeySynthesisOutcome.Error("ElevenLabs প্রিভিউ আনতে দেরি হচ্ছে (টাইমআউট)।")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        ApiKeySynthesisOutcome.Error(e.localizedMessage ?: "ElevenLabs নেটওয়ার্ক ত্রুটি হয়েছে।")
      }

    if (outcome is ApiKeySynthesisOutcome.RateLimited) {
      fetchElevenLabsOfficialPreviewSample(resolvedVoiceId, trimmedKey, previewDir)?.let { sample ->
        return ApiKeySynthesisOutcome.Success(sample)
      }
    }
    return outcome
  }

  private suspend fun fetchElevenLabsOfficialPreviewSample(
    voiceId: String,
    apiKey: String,
    previewDir: File,
  ): File? {
    val safeVoice = voiceId.lowercase().replace(Regex("[^a-z0-9]"), "").take(24).ifBlank { "voice" }
    val officialFile = File(previewDir, "official_${safeVoice}.mp3")
    if (officialFile.exists() && officialFile.length() > 128L) {
      return officialFile
    }
    return runCatching {
      withTimeout(15_000L) {
        withContext(Dispatchers.IO) {
          val encodedVoiceId = java.net.URLEncoder.encode(voiceId, "UTF-8")
          val metaUrl = java.net.URL("https://api.elevenlabs.io/v1/voices/$encodedVoiceId")
          val metaConn = (metaUrl.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("xi-api-key", apiKey)
          }
          val previewUrlStr =
            try {
              if (metaConn.responseCode in 200..299) {
                val jsonText = metaConn.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                org.json.JSONObject(jsonText).optString("preview_url", "").trim()
              } else ""
            } finally {
              metaConn.disconnect()
            }

          if (previewUrlStr.isBlank()) return@withContext null
          val audioConn = (java.net.URL(previewUrlStr).openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
          }
          try {
            if (audioConn.responseCode in 200..299) {
              val bytes = audioConn.inputStream?.use { it.readBytes() } ?: ByteArray(0)
              if (bytes.size > 128) {
                officialFile.writeBytes(bytes)
                officialFile
              } else null
            } else null
          } finally {
            audioConn.disconnect()
          }
        }
      }
    }.getOrNull()
  }

  internal fun classifyElevenLabsError(
    httpCode: Int,
    rawBody: String,
    retryAfterHeader: String?,
  ): ApiKeySynthesisOutcome {
    val root = runCatching { org.json.JSONObject(rawBody) }.getOrNull()
    val detailObj = root?.optJSONObject("detail")
    val status = detailObj?.optString("status").orEmpty()
    val msg =
      detailObj?.optString("message").orEmpty()
        .ifBlank { root?.optString("detail").orEmpty() }
        .ifBlank { rawBody }
    val shortDetail = msg.replace(Regex("\\s+"), " ").trim().take(180)

    // 1. Check quota / rate limits BEFORE 401/403, since ElevenLabs often returns 401 or 403 for quota_exceeded
    val isRateOrQuota =
      httpCode == 429 ||
        status.equals("quota_exceeded", ignoreCase = true) ||
        status.equals("too_many_concurrent_requests", ignoreCase = true) ||
        status.equals("system_busy", ignoreCase = true) ||
        msg.contains("quota", ignoreCase = true) ||
        msg.contains("credits", ignoreCase = true) ||
        msg.contains("exceeds your", ignoreCase = true) ||
        msg.contains("too many concurrent", ignoreCase = true) ||
        msg.contains("rate limit", ignoreCase = true)

    if (isRateOrQuota) {
      val isHardZero =
        status.equals("quota_exceeded", ignoreCase = true) ||
          msg.contains("quota", ignoreCase = true) ||
          msg.contains("credits", ignoreCase = true) ||
          msg.contains("exceeds your", ignoreCase = true)
      val retrySecs = retryAfterHeader?.trim()?.toIntOrNull()
      val detailSuffix = if (shortDetail.isNotBlank()) " ($shortDetail)" else ""
      return ApiKeySynthesisOutcome.RateLimited(
        message =
          if (isHardZero) "এই ElevenLabs API Key-এর ক্রেডিট/কোটা শেষ হয়ে গেছে।$detailSuffix"
          else "ElevenLabs-এ সাময়িক রেট-লিমিট হয়েছে (${retrySecs ?: 10} সেকেন্ড পর আবার চেষ্টা করা যাবে)।$detailSuffix",
        retryAfterSeconds = retrySecs,
        isHardZero = isHardZero,
      )
    }

    // 2. Free-tier IP / proxy / cloud-emulator blocks must NOT be misreported as invalid/missing-permission keys
    val isUnusualActivity =
      status.equals("detected_unusual_activity", ignoreCase = true) ||
        msg.contains("unusual activity", ignoreCase = true) ||
        msg.contains("free tier usage disabled", ignoreCase = true)
    if (isUnusualActivity) {
      return ApiKeySynthesisOutcome.Error(
        "ElevenLabs Free Tier এই নেটওয়ার্ক/এমুলেটর IP থেকে সাময়িকভাবে সীমাবদ্ধ করেছে (Unusual activity detected)। ফোনে সরাসরি Wi-Fi/মোবাইল ডেটায় (VPN ছাড়া) বা Paid Plan-এ এটি স্বাভাবিকভাবে কাজ করবে। [বিস্তারিত: $shortDetail]"
      )
    }

    // 3. Explicit missing_permissions (scoped API keys missing text_to_speech permission)
    val isMissingPerms =
      status.equals("missing_permissions", ignoreCase = true) ||
        msg.contains("missing_permissions", ignoreCase = true) ||
        msg.contains("missing permissions", ignoreCase = true)
    if (isMissingPerms) {
      return ApiKeySynthesisOutcome.InvalidKey(
        "এই ElevenLabs Key-তে Text-to-Speech পারমিশন চালু নেই (ElevenLabs > API Keys থেকে Text to Speech permission অন করুন): $shortDetail"
      )
    }

    // 4. Invalid/revoked key or other 401/403 authorization errors (always include real ElevenLabs detail)
    val isInvalidKey =
      httpCode == 401 ||
        httpCode == 403 ||
        status.equals("invalid_api_key", ignoreCase = true) ||
        msg.contains("invalid_api_key", ignoreCase = true) ||
        msg.contains("invalid api key", ignoreCase = true)

    if (isInvalidKey) {
      val reason = if (shortDetail.isNotBlank()) " [$shortDetail]" else ""
      return ApiKeySynthesisOutcome.InvalidKey(
        "ElevenLabs API Key-টি অনুমোদিত নয় বা সীমাবদ্ধ (HTTP $httpCode)$reason"
      )
    }

    return ApiKeySynthesisOutcome.Error(
      shortDetail.ifBlank { "ElevenLabs সার্ভার ত্রুটি (HTTP $httpCode)" }
    )
  }

  private fun saveTagAudioToPersistentFolder(
    text: String,
    tag: String,
    ext: String,
    fileBytes: ByteArray,
  ): File {
    voiceDir.mkdirs()
    val hash = textHash(text)
    val safeTag = tag.lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "el" }
    val safeExt = ext.lowercase().trimStart('.').ifBlank { "mp3" }
    val target = File(voiceDir, "${hash}_${safeTag}.$safeExt")
    val tmp = File(voiceDir, "${hash}_${safeTag}.tmp")
    tmp.writeBytes(fileBytes)
    if (!tmp.renameTo(target)) {
      target.writeBytes(fileBytes)
      tmp.delete()
    }
    return target
  }

  internal fun classifyRestError(
    httpCode: Int,
    rawBody: String,
    retryAfterHeader: String?,
  ): ApiKeySynthesisOutcome {
    val errObj = runCatching { org.json.JSONObject(rawBody).optJSONObject("error") }.getOrNull()
    val status = errObj?.optString("status").orEmpty()
    val msg = errObj?.optString("message").orEmpty().ifBlank { rawBody }
    val shortDetail = msg.replace(Regex("\\s+"), " ").trim().take(180)

    val isRateLimited =
      httpCode == 429 ||
        status.equals("RESOURCE_EXHAUSTED", ignoreCase = true) ||
        msg.contains("quota", ignoreCase = true) ||
        msg.contains("rate", ignoreCase = true)

    if (isRateLimited) {
      var retrySeconds: Int? = retryAfterHeader?.trim()?.toIntOrNull()
      val details = errObj?.optJSONArray("details")
      if (details != null && retrySeconds == null) {
        for (i in 0 until details.length()) {
          val d = details.optJSONObject(i) ?: continue
          val delayStr = d.optString("retryDelay", "")
          if (delayStr.isNotBlank()) {
            retrySeconds = parseRetryDelaySeconds(delayStr)
            if (retrySeconds != null) break
          }
        }
      }
      if (retrySeconds == null) {
        val m = Regex("retry in (\\d+(?:\\.\\d+)?)s", RegexOption.IGNORE_CASE).find(msg)
        retrySeconds = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { kotlin.math.ceil(it).toInt() }
      }

      val isHardZero =
        msg.contains("limit: 0", ignoreCase = true) ||
          msg.contains("RequestsPerDay", ignoreCase = true) ||
          msg.contains("per_day", ignoreCase = true)

      return ApiKeySynthesisOutcome.RateLimited(
        message =
          if (isHardZero) "এই API Key-এর দৈনিক কোটা শেষ হয়ে গেছে।"
          else "সাময়িক কোটা/রেট লিমিট হয়েছে (${retrySeconds ?: 30} সেকেন্ড পর আবার চেষ্টা করা যাবে)।",
        retryAfterSeconds = retrySeconds,
        isHardZero = isHardZero,
      )
    }

    val isInvalidKey =
      httpCode == 401 ||
        httpCode == 403 ||
        status.equals("PERMISSION_DENIED", ignoreCase = true) ||
        status.equals("UNAUTHENTICATED", ignoreCase = true) ||
        msg.contains("API key not valid", ignoreCase = true) ||
        msg.contains("API_KEY_INVALID", ignoreCase = true) ||
        msg.contains("invalid api key", ignoreCase = true)

    if (isInvalidKey) {
      val reason = if (shortDetail.isNotBlank()) " [$shortDetail]" else ""
      return ApiKeySynthesisOutcome.InvalidKey(
        "Gemini API Key-টি অনুমোদিত নয় বা পারমিশন নেই (HTTP $httpCode)$reason"
      )
    }

    return ApiKeySynthesisOutcome.Error(
      shortDetail.ifBlank { "Gemini সার্ভার ত্রুটি (HTTP $httpCode)" }
    )
  }

  private fun parseRetryDelaySeconds(raw: String): Int? {
    val trimmed = raw.trim()
    Regex("^(\\d+(?:\\.\\d+)?)s$", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
      return m.groupValues[1].toDoubleOrNull()?.let { kotlin.math.ceil(it).toInt() }
    }
    Regex("^(\\d+)m(?:(\\d+)s)?$", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
      val mins = m.groupValues[1].toIntOrNull() ?: 0
      val secs = m.groupValues[2].toIntOrNull() ?: 0
      return mins * 60 + secs
    }
    return null
  }

  suspend fun synthesizeAndSave(
    text: String,
    voiceName: String,
    saveToPersistentCache: Boolean = true,
  ): AiSynthesisResult {
    findCachedGeminiAudioFile(text, voiceName)?.let { cached ->
      return AiSynthesisResult.Success(cached)
    }

    return try {
      val response =
        withTimeout(30_000L) {
          val prompt =
            "Read the following aloud naturally like an articulate human teacher. Pronounce Bengali and English words clearly, finish the final word completely, and pause gently at punctuation. Output only the spoken reading:\n\n$text"
          getModel(voiceName).generateContent(prompt)
        }

      val audioPart =
        response.candidates
          .firstOrNull()
          ?.content
          ?.parts
          ?.filterIsInstance<InlineDataPart>()
          ?.firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) }

      if (audioPart != null && audioPart.inlineData.isNotEmpty()) {
        val savedFile =
          withContext(Dispatchers.IO) {
            if (saveToPersistentCache) {
              saveAudioToPersistentFolder(
                text = text,
                voiceName = voiceName,
                rawBytes = audioPart.inlineData,
                mimeType = audioPart.mimeType,
              ).also { refreshCacheStats() }
            } else {
              saveAudioToTempFile(
                rawBytes = audioPart.inlineData,
                mimeType = audioPart.mimeType,
              )
            }
          }
        AiSynthesisResult.Success(savedFile)
      } else {
        AiSynthesisResult.Error("AI voice returned empty audio.")
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "AI voice synthesis timed out", e)
      AiSynthesisResult.Error("AI ভয়েস টাইমআউট হয়েছে; Google HD/Neural ভয়েস দিয়ে চালানো হচ্ছে।")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI voice synthesis failed", e)
      val rawMsg = e.localizedMessage ?: e.message ?: ""
      val isQuotaError =
        rawMsg.contains("quota", ignoreCase = true) ||
          rawMsg.contains("429", ignoreCase = true) ||
          rawMsg.contains("resource_exhausted", ignoreCase = true) ||
          rawMsg.contains("plan and billing", ignoreCase = true) ||
          rawMsg.contains("rate", ignoreCase = true)
      if (isQuotaError) {
        quotaCooldownUntilMillis = System.currentTimeMillis() + 90_000L
        AiSynthesisResult.Error(
          "Google AI-এর ফ্রি কোটা সীমা সাময়িকভাবে পূর্ণ হয়েছে (ফ্রি প্ল্যানে মিনিটে/দিনে নির্দিষ্ট সংখ্যক অডিও দেয়)। আগে শোনা অডিওগুলো voice_audio ফোল্ডার থেকে অফলাইনে চলবে; নতুনগুলোর জন্য নিচে Google Neural/HD ভয়েস ব্যবহার করা হচ্ছে।"
        )
      } else {
        AiSynthesisResult.Error(rawMsg.ifBlank { "AI ভয়েস এই মুহূর্তে পাওয়া যাচ্ছে না; ফ্রি HD ভয়েস ব্যবহার করা হচ্ছে।" })
      }
    }
  }

  private fun saveAudioToTempFile(rawBytes: ByteArray, mimeType: String): File {
    val (ext, fileBytes) = encodeAudioBytes(rawBytes, mimeType)
    return File.createTempFile("preview_ai_", ".$ext", context.cacheDir).apply {
      writeBytes(fileBytes)
    }
  }

  private fun encodeAudioBytes(rawBytes: ByteArray, mimeType: String): Pair<String, ByteArray> {
    val isRawPcm =
      mimeType.contains("L16", ignoreCase = true) || mimeType.contains("pcm", ignoreCase = true)
    return if (isRawPcm) {
      val sampleRate =
        Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)
          .find(mimeType)
          ?.groupValues
          ?.getOrNull(1)
          ?.toIntOrNull()
          ?: 24_000
      "wav" to wrapPcmAsWavWithSilence(rawBytes, sampleRate, TRAILING_SILENCE_MS)
    } else {
      val resolvedExt =
        when {
          mimeType.contains("wav", ignoreCase = true) -> "wav"
          mimeType.contains("ogg", ignoreCase = true) -> "ogg"
          mimeType.contains("mp4", ignoreCase = true) ||
            mimeType.contains("m4a", ignoreCase = true) -> "m4a"
          else -> "mp3"
        }
      resolvedExt to rawBytes
    }
  }

  private fun saveAudioToPersistentFolder(
    text: String,
    voiceName: String,
    rawBytes: ByteArray,
    mimeType: String,
  ): File {
    voiceDir.mkdirs()
    val hash = textHash(text)
    val safeVoice = voiceName.lowercase().replace(Regex("[^a-z0-9]"), "")
    val (ext, fileBytes) = encodeAudioBytes(rawBytes, mimeType)

    val target = File(voiceDir, "${hash}_${safeVoice}.$ext")
    val tmp = File(voiceDir, "${hash}_${safeVoice}.tmp")
    tmp.writeBytes(fileBytes)
    if (!tmp.renameTo(target)) {
      target.writeBytes(fileBytes)
      tmp.delete()
    }
    return target
  }

  suspend fun playAudioFile(file: File, speechRate: Float = 1.0f) {
    stopPlayback()
    if (!file.exists() || file.length() == 0L) return

    withContext(Dispatchers.IO) {
      suspendCancellableCoroutine<Unit> { cont ->
        val player = MediaPlayer()
        activeMediaPlayer = player

        fun cleanup() {
          if (activeMediaPlayer === player) {
            activeMediaPlayer = null
          }
          runCatching {
            if (player.isPlaying) player.stop()
          }
          runCatching { player.release() }
        }

        cont.invokeOnCancellation {
          cleanup()
        }

        try {
          player.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          player.setDataSource(file.absolutePath)
          player.setOnCompletionListener {
            cleanup()
            if (cont.isActive) cont.resume(Unit)
          }
          player.setOnErrorListener { _, what, extra ->
            cleanup()
            if (cont.isActive) {
              cont.resumeWithException(IllegalStateException("Audio playback error ($what/$extra)"))
            }
            true
          }
          player.prepare()
          player.start()
          if (abs(speechRate - 1.0f) > 0.02f) {
            runCatching {
              player.playbackParams = player.playbackParams.setSpeed(speechRate.coerceIn(0.70f, 1.35f))
            }
          }
        } catch (e: Exception) {
          cleanup()
          if (cont.isActive) cont.resumeWithException(e)
        }
      }
    }
  }

  fun saveExternalWavToCache(text: String, tag: String, sourceFile: File): File {
    voiceDir.mkdirs()
    val hash = textHash(text)
    val safeTag = tag.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "hd" }
    val target = File(voiceDir, "${hash}_${safeTag}.wav")
    val bytes = sourceFile.readBytes()
    val outBytes = appendSilenceToStandardPcmWav(bytes, TRAILING_SILENCE_MS) ?: bytes
    val tmp = File(voiceDir, "${hash}_${safeTag}.tmp")
    tmp.writeBytes(outBytes)
    if (!tmp.renameTo(target)) {
      target.writeBytes(outBytes)
      tmp.delete()
    }
    refreshCacheStats()
    return target
  }

  private fun appendSilenceToStandardPcmWav(wavBytes: ByteArray, silenceMs: Int): ByteArray? {
    if (wavBytes.size < 44) return null
    val riff = String(wavBytes, 0, 4, Charsets.US_ASCII)
    val wave = String(wavBytes, 8, 4, Charsets.US_ASCII)
    val fmt = String(wavBytes, 12, 4, Charsets.US_ASCII)
    val dataTag = String(wavBytes, 36, 4, Charsets.US_ASCII)
    if (riff != "RIFF" || wave != "WAVE" || fmt != "fmt " || dataTag != "data") return null
    val subchunk1Size = readIntLE(wavBytes, 16)
    val audioFormat = readShortLE(wavBytes, 20)
    val channels = readShortLE(wavBytes, 22)
    val sampleRate = readIntLE(wavBytes, 24)
    val bitsPerSample = readShortLE(wavBytes, 34)
    if (subchunk1Size != 16 || audioFormat != 1 || channels !in 1..2 || bitsPerSample != 16 || sampleRate <= 0) {
      return null
    }
    val blockAlign = channels * (bitsPerSample / 8)
    val rawSilenceBytes = (sampleRate * blockAlign * silenceMs) / 1000
    val alignedSilence = rawSilenceBytes - (rawSilenceBytes % blockAlign)
    if (alignedSilence <= 0) return wavBytes

    val oldDataSize = readIntLE(wavBytes, 40).coerceAtMost(wavBytes.size - 44)
    val newDataSize = oldDataSize + alignedSilence
    val newRiffSize = 36 + newDataSize

    val out = ByteArrayOutputStream(44 + newDataSize)
    out.write(wavBytes, 0, 4)
    out.writeIntLE(newRiffSize)
    out.write(wavBytes, 8, 32)
    out.writeIntLE(newDataSize)
    out.write(wavBytes, 44, oldDataSize)
    out.write(ByteArray(alignedSilence))
    return out.toByteArray()
  }

  private fun readIntLE(buf: ByteArray, offset: Int): Int {
    return (buf[offset].toInt() and 0xFF) or
      ((buf[offset + 1].toInt() and 0xFF) shl 8) or
      ((buf[offset + 2].toInt() and 0xFF) shl 16) or
      ((buf[offset + 3].toInt() and 0xFF) shl 24)
  }

  private fun readShortLE(buf: ByteArray, offset: Int): Int {
    return (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
  }

  fun clearPersistentCache() {
    stopPlayback()
    voiceDir.listFiles()?.forEach { runCatching { it.delete() } }
    refreshCacheStats()
  }

  fun stopPlayback() {
    val player = activeMediaPlayer
    activeMediaPlayer = null
    if (player != null) {
      runCatching {
        if (player.isPlaying) player.stop()
      }
      runCatching { player.release() }
    }
  }

  private fun textHash(text: String): String {
    val normalized = text.trim()
    val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
    return digest.take(12).joinToString("") { "%02x".format(it) }
  }

  private fun wrapPcmAsWavWithSilence(
    pcmBytes: ByteArray,
    sampleRate: Int,
    trailingSilenceMs: Int,
  ): ByteArray {
    // Append trailing silence frames so hardware audio buffers drain without clipping final syllables
    val rawSilenceBytes = (sampleRate * 2 * trailingSilenceMs) / 1000
    val alignedSilenceBytes = rawSilenceBytes and 1.inv()
    val dataSize = pcmBytes.size + alignedSilenceBytes
    val riffChunkSize = 36 + dataSize
    val byteRate = sampleRate * 2

    val out = ByteArrayOutputStream(44 + dataSize)
    out.write("RIFF".toByteArray(Charsets.US_ASCII))
    out.writeIntLE(riffChunkSize)
    out.write("WAVE".toByteArray(Charsets.US_ASCII))
    out.write("fmt ".toByteArray(Charsets.US_ASCII))
    out.writeIntLE(16) // PCM subchunk size
    out.writeShortLE(1) // AudioFormat 1 = PCM
    out.writeShortLE(1) // Mono
    out.writeIntLE(sampleRate)
    out.writeIntLE(byteRate)
    out.writeShortLE(2) // BlockAlign
    out.writeShortLE(16) // BitsPerSample
    out.write("data".toByteArray(Charsets.US_ASCII))
    out.writeIntLE(dataSize)
    out.write(pcmBytes)
    if (alignedSilenceBytes > 0) {
      out.write(ByteArray(alignedSilenceBytes))
    }
    return out.toByteArray()
  }

  private fun ByteArrayOutputStream.writeIntLE(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 24) and 0xFF)
  }

  private fun ByteArrayOutputStream.writeShortLE(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
  }
}
