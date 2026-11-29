package com.example.tts

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.ai.AiSynthesisResult
import com.example.ai.AiVoiceEngine
import com.example.ai.ApiKeySynthesisOutcome
import com.example.ai.CachedVoiceStats
import com.example.data.local.HumanVoiceProvider
import com.example.data.local.VoiceSettings
import com.example.data.model.McqQuestion
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DeviceVoiceOption(
  val id: String,
  val label: String,
  val isNetworkNeural: Boolean,
  val isHighQuality: Boolean,
)

class TtsHelper(context: Context) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  val aiVoiceEngine = AiVoiceEngine(appContext)
  private val synthesisWaiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

  private var tts: TextToSpeech? = null
  private var ready = false
  private var bestBengaliVoice: Voice? = null
  private var bestEnglishVoice: Voice? = null
  private var activeJob: Job? = null
  private var pendingOfflineSegments: List<String>? = null
  @Volatile private var currentBatchPrefix: String = ""

  private var currentSettings = VoiceSettings()
  var onActiveKeyRotated: ((String) -> Unit)? = null
  var onActiveElevenLabsKeyRotated: ((String) -> Unit)? = null

  private val bengaliLocale = Locale.forLanguageTag("bn-BD")
  private val bengaliOptionLabels = listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ")
  private val bengaliCharRegex = Regex("[\\u0980-\\u09FF]")

  private val _isSpeaking = MutableStateFlow(false)
  val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

  private val _isSynthesizing = MutableStateFlow(false)
  val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

  private val _voiceError = MutableStateFlow<String?>(null)
  val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

  private val _previewingElevenLabsVoiceId = MutableStateFlow<String?>(null)
  val previewingElevenLabsVoiceId: StateFlow<String?> = _previewingElevenLabsVoiceId.asStateFlow()

  private val _offlineVoiceSummary = MutableStateFlow("Initializing Google HD voice…")
  val offlineVoiceSummary: StateFlow<String> = _offlineVoiceSummary.asStateFlow()

  private val _availableDeviceVoices = MutableStateFlow<List<DeviceVoiceOption>>(emptyList())
  val availableDeviceVoices: StateFlow<List<DeviceVoiceOption>> =
    _availableDeviceVoices.asStateFlow()

  val cachedVoiceStats: StateFlow<CachedVoiceStats> = aiVoiceEngine.cachedStats

  init {
    initOfflineTts(preferredEngine = "com.google.android.tts")
  }

  private fun initOfflineTts(preferredEngine: String?) {
    val listener =
      TextToSpeech.OnInitListener { status ->
        if (status == TextToSpeech.SUCCESS) {
          ready = true
          configureBestVoices()
          tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
              override fun onStart(utteranceId: String?) {
                val id = utteranceId ?: return
                if (currentBatchPrefix.isNotEmpty() && id.startsWith(currentBatchPrefix)) {
                  _isSpeaking.value = true
                }
              }

              override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                synthesisWaiters.remove(id)?.complete(true)
                if (currentBatchPrefix.isNotEmpty() && id == "${currentBatchPrefix}_end") {
                  _isSpeaking.value = false
                }
              }

              @Deprecated("Deprecated in Java")
              override fun onError(utteranceId: String?) {
                val id = utteranceId ?: ""
                if (id.isNotEmpty()) synthesisWaiters.remove(id)?.complete(false)
                if (currentBatchPrefix.isEmpty() || id.startsWith(currentBatchPrefix)) {
                  _isSpeaking.value = false
                }
              }

              override fun onError(utteranceId: String?, errorCode: Int) {
                val id = utteranceId ?: ""
                if (id.isNotEmpty()) synthesisWaiters.remove(id)?.complete(false)
                if (currentBatchPrefix.isEmpty() || id.startsWith(currentBatchPrefix)) {
                  _isSpeaking.value = false
                }
              }

              override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val id = utteranceId ?: return
                synthesisWaiters.remove(id)?.complete(false)
              }
            }
          )
          pendingOfflineSegments?.let { queued ->
            pendingOfflineSegments = null
            speakOfflineSegments(queued)
          }
        } else if (preferredEngine != null) {
          // Fallback to system default engine if Google TTS package is unavailable
          runCatching { tts?.shutdown() }
          initOfflineTts(preferredEngine = null)
        }
      }

    tts =
      if (preferredEngine != null) {
        TextToSpeech(appContext, listener, preferredEngine)
      } else {
        TextToSpeech(appContext, listener)
      }
  }

  private fun configureBestVoices() {
    val engine = tts ?: return
    engine.setSpeechRate(currentSettings.speechRate)
    engine.setPitch(currentSettings.speechPitch)

    val voices = runCatching { engine.voices }.getOrNull().orEmpty()
    val online = isOnline()
    val installedBn =
      voices
        .filter {
          it.locale.language.equals("bn", ignoreCase = true) &&
            !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        .sortedWith(
          compareByDescending<Voice> { it.quality }
            .thenByDescending { it.isNetworkConnectionRequired || it.name.contains("network", true) }
            .thenByDescending { it.locale.country.equals("BD", ignoreCase = true) }
            .thenBy { it.name }
        )

    // Pick specifically the Bengali (IN) #2 · Neural (Online) voice requested by the user
    val chosenBnInNeural = pickPreferredBengaliInNeuralVoice(installedBn, online)

    _availableDeviceVoices.value =
      if (chosenBnInNeural != null) {
        val isNet =
          chosenBnInNeural.isNetworkConnectionRequired ||
            chosenBnInNeural.name.contains("network", ignoreCase = true)
        listOf(
          DeviceVoiceOption(
            id = chosenBnInNeural.name,
            label =
              if (isNet) "Bengali (IN) #2 · Neural (Online)"
              else "Bengali (${chosenBnInNeural.locale.country.ifBlank { "IN" }}) · HD (Offline)",
            isNetworkNeural = isNet,
            isHighQuality = isNet || chosenBnInNeural.quality >= Voice.QUALITY_HIGH,
          )
        )
      } else {
        emptyList()
      }

    bestBengaliVoice = chosenBnInNeural ?: pickBestBengaliVoice(installedBn, online)

    val installedEn =
      voices.filter {
        it.locale.language.equals("en", ignoreCase = true) &&
          !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
      }
    bestEnglishVoice = pickBestEnglishVoice(installedEn, online)

    val activeEngineName =
      if (runCatching { engine.defaultEngine }.getOrNull() == "com.google.android.tts") {
        "Google Speech"
      } else {
        "Device TTS"
      }

    val bnLabel =
      bestBengaliVoice?.let { v ->
        val isNet = v.isNetworkConnectionRequired || v.name.contains("network", ignoreCase = true)
        val region = v.locale.country.ifBlank { "IN" }.uppercase()
        val quality =
          when {
            isNet -> "Neural (Online · Free)"
            v.quality >= Voice.QUALITY_VERY_HIGH -> "HD Neural (Offline)"
            v.quality >= Voice.QUALITY_HIGH -> "HD (Offline)"
            else -> "Standard (Download HD recommended)"
          }
        "$activeEngineName · Bengali ($region) #2 · $quality"
      } ?: "$activeEngineName · Bengali (IN) Neural (Download HD recommended)"
    _offlineVoiceSummary.value = bnLabel
  }

  private fun pickPreferredBengaliInNeuralVoice(voices: List<Voice>, online: Boolean): Voice? {
    if (voices.isEmpty()) return null
    val inNetworkVoices =
      voices.filter {
        it.locale.country.equals("IN", ignoreCase = true) &&
          (it.isNetworkConnectionRequired || it.name.contains("network", ignoreCase = true))
      }
    // Preserve exact #2 slot from the sorted list if it's Bengali (IN) Neural; otherwise pick best bn-IN network voice
    val slotTwo = voices.getOrNull(1)
    if (online &&
      slotTwo != null &&
      slotTwo.locale.country.equals("IN", ignoreCase = true) &&
      (slotTwo.isNetworkConnectionRequired || slotTwo.name.contains("network", ignoreCase = true))
    ) {
      return slotTwo
    }
    if (online && inNetworkVoices.isNotEmpty()) {
      return inNetworkVoices.first()
    }
    val inOfflineHigh =
      voices
        .filter { it.locale.country.equals("IN", ignoreCase = true) && !it.isNetworkConnectionRequired }
        .maxByOrNull { it.quality }
    return inOfflineHigh ?: pickBestBengaliVoice(voices, online)
  }

  private fun pickBestBengaliVoice(voices: List<Voice>, online: Boolean): Voice? {
    if (voices.isEmpty()) return null
    val usable = if (online) voices else voices.filter { !it.isNetworkConnectionRequired }.ifEmpty { voices }
    return usable.maxWithOrNull(
      compareBy<Voice>(
        { it.quality },
        { if (online && (it.isNetworkConnectionRequired || it.name.contains("network", true))) 1 else 0 },
        { if (it.locale.country.equals("IN", ignoreCase = true)) 1 else 0 },
      )
    )
  }

  private fun pickBestEnglishVoice(voices: List<Voice>, online: Boolean): Voice? {
    if (voices.isEmpty()) return null
    val usable = if (online) voices else voices.filter { !it.isNetworkConnectionRequired }.ifEmpty { voices }
    return usable.maxWithOrNull(
      compareBy<Voice>(
        { it.quality },
        { if (online && (it.isNetworkConnectionRequired || it.name.contains("network", true))) 1 else 0 },
        { if (it.locale.country.equals("US", ignoreCase = true)) 1 else 0 },
      )
    )
  }

  fun updateSettings(settings: VoiceSettings) {
    val deviceVoiceChanged = currentSettings.deviceVoiceName != settings.deviceVoiceName
    val aiReEnabled = !currentSettings.useHumanAiVoice && settings.useHumanAiVoice
    currentSettings = settings
    if (aiReEnabled) {
      aiVoiceEngine.resetQuotaCooldown()
    }
    tts?.setSpeechRate(settings.speechRate)
    tts?.setPitch(settings.speechPitch)
    if (ready && deviceVoiceChanged) {
      configureBestVoices()
    }
  }

  fun clearError() {
    _voiceError.value = null
  }

  fun resetAiQuotaCooldown() {
    aiVoiceEngine.resetQuotaCooldown()
    _voiceError.value = null
  }

  fun clearSavedAudioCache() {
    aiVoiceEngine.clearPersistentCache()
  }

  fun refreshDeviceVoices() {
    if (ready) configureBestVoices()
  }

  fun buildQuestionAiScript(q: McqQuestion): String {
    return buildString {
        append(q.question.trim())
        append("\n")
        q.options.forEachIndexed { index, option ->
          val label = bengaliOptionLabels.getOrElse(index) { ('A' + index).toString() }
          append("$label) $option\n")
        }
      }
      .trim()
  }

  fun buildQuestionDeviceScript(q: McqQuestion): String {
    return buildString {
        append(cleanSpeechText(q.question))
        append("। ")
        q.options.forEachIndexed { index, option ->
          val label = bengaliOptionLabels.getOrElse(index) { ('A' + index).toString() }
          append("$label। ${cleanSpeechText(option)}। ")
        }
      }
      .trim()
  }

  suspend fun synthesizeQuestionToCacheWithDeviceTts(q: McqQuestion): File? {
    return synthesizeScriptToCacheWithDeviceTts(
      aiScript = buildQuestionAiScript(q),
      deviceScript = buildQuestionDeviceScript(q),
    )
  }

  suspend fun synthesizeScriptToCacheWithDeviceTts(
    aiScript: String,
    deviceScript: String,
  ): File? {
    val waitStart = System.currentTimeMillis()
    while (!ready && System.currentTimeMillis() - waitStart < 5_000L) {
      delay(100L)
    }
    if (!ready) return null
    if (bestBengaliVoice == null) {
      configureBestVoices()
    }
    val engine = tts ?: return null
    val isBengali = bengaliCharRegex.containsMatchIn(deviceScript)
    applyVoiceForSegment(engine, isBengali)

    val tempFile = withContext(Dispatchers.IO) { File.createTempFile("batch_tts_", ".wav", appContext.cacheDir) }
    val uid = "synth_${UUID.randomUUID()}"
    val waiter = CompletableDeferred<Boolean>()
    synthesisWaiters[uid] = waiter
    return try {
      val code = engine.synthesizeToFile(deviceScript, null, tempFile, uid)
      if (code != TextToSpeech.SUCCESS) {
        return null
      }
      val ok = withTimeoutOrNull(25_000L) { waiter.await() } ?: false
      if (!ok) return null
      withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() <= 44L) {
          null
        } else {
          val tag = if (bestBengaliVoice?.isNetworkConnectionRequired == true) "gneural" else "ghd"
          aiVoiceEngine.saveExternalWavToCache(aiScript, tag, tempFile)
        }
      }
    } finally {
      synthesisWaiters.remove(uid)
      withContext(Dispatchers.IO) { runCatching { tempFile.delete() } }
    }
  }

  fun currentVoicePersonaName(): String = currentSettings.aiVoiceName

  fun speakQuestion(q: McqQuestion) {
    val segments = mutableListOf<String>()
    segments += cleanSpeechText(q.question)
    q.options.forEachIndexed { index, option ->
      val label = bengaliOptionLabels.getOrElse(index) { ('A' + index).toString() }
      segments += "$label। ${cleanSpeechText(option)}"
    }
    val aiScript = buildQuestionAiScript(q)

    speakStructured(aiScript = aiScript, offlineSegments = segments, isQuickFeedback = false)
  }

  fun buildFeedbackSpeechText(
    isCorrect: Boolean,
    correctOption: String,
    explanation: String,
  ): String {
    val cleanOpt = cleanSpeechText(correctOption)
    val cleanExp = cleanSpeechText(explanation)
    return if (isCorrect) {
      if (cleanExp.isNotBlank()) "সঠিক। $cleanExp" else "সঠিক।"
    } else {
      if (cleanExp.isNotBlank()) "ভুল। সঠিক উত্তর $cleanOpt। $cleanExp"
      else "ভুল। সঠিক উত্তর $cleanOpt।"
    }
  }

  fun speakFeedback(isCorrect: Boolean, correctOption: String, explanation: String) {
    val text = buildFeedbackSpeechText(isCorrect, correctOption, explanation)
    speakStructured(
      aiScript = text,
      offlineSegments = listOf(text),
      isQuickFeedback = explanation.isBlank(),
    )
  }

  fun speak(text: String, allowResetCooldown: Boolean = false, isPreview: Boolean = false) {
    if (text.isBlank()) return
    if (allowResetCooldown) {
      aiVoiceEngine.resetQuotaCooldown()
    }
    speakStructured(
      aiScript = text,
      offlineSegments = listOf(cleanSpeechText(text)),
      isQuickFeedback = false,
      isPreview = isPreview,
    )
  }

  fun previewElevenLabsVoice(voiceId: String, voiceLabel: String) {
    val targetVoiceId = voiceId.trim()
    if (targetVoiceId.isEmpty()) return
    stop()
    _voiceError.value = null

    val elKeys = currentSettings.elevenLabsApiKeys
    if (elKeys.isEmpty()) {
      _voiceError.value = "ভয়েসটি শুনে দেখতে আগে নিচে একটি ElevenLabs API Key যোগ করুন।"
      return
    }
    if (!isOnline()) {
      _voiceError.value = "ভয়েস প্রিভিউ শোনার জন্য ইন্টারনেট সংযোগ চালু করুন।"
      return
    }

    val activeEl = currentSettings.activeElevenLabsKey ?: elKeys.first()
    val orderedElKeys =
      if (currentSettings.autoRotateElevenLabsKey) {
        listOf(activeEl) + elKeys.filter { it.id != activeEl.id }
      } else {
        listOf(activeEl)
      }

    val displayName = voiceLabel.trim().ifBlank { "ElevenLabs" }
    val sampleText = "নমস্কার, আমি $displayName। বাংলাদেশের জাতীয় ফুল শাপলা।"
    _previewingElevenLabsVoiceId.value = targetVoiceId
    _isSynthesizing.value = true

    activeJob =
      scope.launch {
        try {
          var played = false
          var lastError: String? = null
          for (entry in orderedElKeys) {
            when (
              val outcome =
                aiVoiceEngine.synthesizeElevenLabsPreview(
                  text = sampleText,
                  voiceId = targetVoiceId,
                  modelId = currentSettings.elevenLabsModelId,
                  apiKey = entry.key,
                )
            ) {
              is ApiKeySynthesisOutcome.Success -> {
                if (entry.id != activeEl.id) {
                  onActiveElevenLabsKeyRotated?.invoke(entry.id)
                }
                _isSynthesizing.value = false
                _isSpeaking.value = true
                try {
                  aiVoiceEngine.playAudioFile(outcome.audioFile, currentSettings.speechRate)
                } finally {
                  _isSpeaking.value = false
                }
                played = true
                break
              }
              is ApiKeySynthesisOutcome.InvalidKey -> {
                lastError = outcome.message
              }
              is ApiKeySynthesisOutcome.RateLimited -> {
                lastError = outcome.message
              }
              is ApiKeySynthesisOutcome.Error -> {
                lastError = outcome.message
                break
              }
            }
          }
          if (!played) {
            _voiceError.value =
              lastError ?: "ElevenLabs ভয়েস প্রিভিউ প্লে করা যায়নি; আপনার API Key যাচাই করুন।"
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          _voiceError.value = e.localizedMessage ?: "ElevenLabs ভয়েস প্রিভিউ প্লে করা যায়নি।"
        } finally {
          _isSynthesizing.value = false
          _isSpeaking.value = false
          _previewingElevenLabsVoiceId.value = null
        }
      }
  }

  private fun speakStructured(
    aiScript: String,
    offlineSegments: List<String>,
    isQuickFeedback: Boolean,
    isPreview: Boolean = false,
  ) {
    stop()
    _voiceError.value = null

    // 1. Always play from persistent voice_audio/ if already downloaded (works offline too!)
    val cachedFile = findPreferredCachedFile(aiScript)
    if (cachedFile != null) {
      playSavedAiFile(cachedFile, offlineSegments, deleteAfterPlay = false)
      return
    }

    // 2. Enforce Practice Auto-Download Permission:
    //    Unless user enabled autoDownloadAudioInPractice in Settings (or explicitly pressed Preview),
    //    NEVER download/save audio files or consume Gemini quota during Practice!
    val canDownloadInPractice = currentSettings.autoDownloadAudioInPractice
    if (!isPreview && !canDownloadInPractice) {
      speakOfflineSegments(offlineSegments)
      return
    }

    if (currentSettings.useHumanAiVoice) {
      val skipForQuotaSaver = currentSettings.aiQuotaSaver && isQuickFeedback
      if (isOnline() && !skipForQuotaSaver) {
        if (currentSettings.humanVoiceProvider == HumanVoiceProvider.ELEVEN_LABS) {
          val elKeys = currentSettings.elevenLabsApiKeys
          if (elKeys.isEmpty()) {
            _voiceError.value = "ElevenLabs ব্যবহার করতে অন্তত একটি ElevenLabs API Key যোগ করুন।"
            speakOfflineSegments(offlineSegments)
            return
          }
          val activeEl = currentSettings.activeElevenLabsKey ?: elKeys.first()
          val orderedElKeys =
            if (currentSettings.autoRotateElevenLabsKey) {
              listOf(activeEl) + elKeys.filter { it.id != activeEl.id }
            } else {
              listOf(activeEl)
            }
          activeJob =
            scope.launch {
              _isSynthesizing.value = true
              var played = false
              var lastError: String? = null
              for (entry in orderedElKeys) {
                when (
                  val outcome =
                    aiVoiceEngine.synthesizeWithElevenLabs(
                      text = aiScript,
                      voiceId = currentSettings.elevenLabsVoiceId,
                      modelId = currentSettings.elevenLabsModelId,
                      apiKey = entry.key,
                      saveToPersistentCache = canDownloadInPractice,
                    )
                ) {
                  is ApiKeySynthesisOutcome.Success -> {
                    if (entry.id != activeEl.id) {
                      onActiveElevenLabsKeyRotated?.invoke(entry.id)
                    }
                    _isSynthesizing.value = false
                    playFileOnActiveCoroutine(
                      file = outcome.audioFile,
                      offlineSegments = offlineSegments,
                      deleteAfterPlay = !canDownloadInPractice,
                    )
                    played = true
                    break
                  }
                  is ApiKeySynthesisOutcome.InvalidKey -> {
                    lastError = outcome.message
                  }
                  is ApiKeySynthesisOutcome.RateLimited -> {
                    lastError = outcome.message
                  }
                  is ApiKeySynthesisOutcome.Error -> {
                    lastError = outcome.message
                    break
                  }
                }
              }
              if (!played) {
                _isSynthesizing.value = false
                _voiceError.value =
                  lastError ?: "ElevenLabs API Key-এর ক্রেডিট শেষ বা ত্রুটি হয়েছে; অন্য Key যোগ করুন।"
                speakOfflineSegments(offlineSegments)
              }
            }
          return
        }

        val savedKeys = currentSettings.apiKeys
        if (savedKeys.isNotEmpty()) {
          val active = currentSettings.activeApiKey ?: savedKeys.first()
          val orderedKeys =
            if (currentSettings.autoRotateApiKey) {
              listOf(active) + savedKeys.filter { it.id != active.id }
            } else {
              listOf(active)
            }
          activeJob =
            scope.launch {
              _isSynthesizing.value = true
              var played = false
              var lastError: String? = null
              for (entry in orderedKeys) {
                when (
                  val outcome =
                    aiVoiceEngine.synthesizeWithUserApiKey(
                      text = aiScript,
                      voiceName = currentSettings.aiVoiceName,
                      apiKey = entry.key,
                      saveToPersistentCache = canDownloadInPractice,
                    )
                ) {
                  is ApiKeySynthesisOutcome.Success -> {
                    if (entry.id != active.id) {
                      onActiveKeyRotated?.invoke(entry.id)
                    }
                    _isSynthesizing.value = false
                    playFileOnActiveCoroutine(
                      file = outcome.audioFile,
                      offlineSegments = offlineSegments,
                      deleteAfterPlay = !canDownloadInPractice,
                    )
                    played = true
                    break
                  }
                  is ApiKeySynthesisOutcome.InvalidKey -> {
                    lastError = outcome.message
                  }
                  is ApiKeySynthesisOutcome.RateLimited -> {
                    lastError = outcome.message
                  }
                  is ApiKeySynthesisOutcome.Error -> {
                    lastError = outcome.message
                    break
                  }
                }
              }
              if (!played) {
                _isSynthesizing.value = false
                _voiceError.value =
                  lastError ?: "Gemini API Key-এর কোটা পূর্ণ হয়েছে; অন্য API Key যোগ করুন।"
                speakOfflineSegments(offlineSegments)
              }
            }
          return
        } else if (!aiVoiceEngine.isInQuotaCooldown()) {
          activeJob =
            scope.launch {
              _isSynthesizing.value = true
              when (
                val result =
                  aiVoiceEngine.synthesizeAndSave(
                    text = aiScript,
                    voiceName = currentSettings.aiVoiceName,
                    saveToPersistentCache = canDownloadInPractice,
                  )
              ) {
                is AiSynthesisResult.Success -> {
                  _isSynthesizing.value = false
                  playFileOnActiveCoroutine(
                    file = result.audioFile,
                    offlineSegments = offlineSegments,
                    deleteAfterPlay = !canDownloadInPractice,
                  )
                }
                is AiSynthesisResult.Error -> {
                  _isSynthesizing.value = false
                  _voiceError.value = result.message
                  speakOfflineSegments(offlineSegments)
                }
              }
            }
          return
        }
      }
    }

    // 3. Speak cleanly with Bengali (IN) #2 Neural / Offline HD Voice
    if (canDownloadInPractice && !isPreview) {
      activeJob =
        scope.launch {
          _isSynthesizing.value = true
          val saved =
            synthesizeScriptToCacheWithDeviceTts(
              aiScript = aiScript,
              deviceScript = offlineSegments.joinToString("। "),
            )
          _isSynthesizing.value = false
          if (saved != null) {
            playFileOnActiveCoroutine(saved, offlineSegments, deleteAfterPlay = false)
          } else {
            speakOfflineSegments(offlineSegments)
          }
        }
      return
    }
    speakOfflineSegments(offlineSegments)
  }

  private fun findPreferredCachedFile(text: String): File? {
    if (currentSettings.useHumanAiVoice) {
      if (currentSettings.humanVoiceProvider == HumanVoiceProvider.ELEVEN_LABS) {
        aiVoiceEngine
          .findCachedElevenLabsAudioFile(
            text = text,
            voiceId = currentSettings.elevenLabsVoiceId,
            modelId = currentSettings.elevenLabsModelId,
          )
          ?.let { return it }
      } else {
        aiVoiceEngine.findCachedGeminiAudioFile(text, currentSettings.aiVoiceName)?.let { return it }
      }
    } else {
      aiVoiceEngine.findCachedDeviceTtsFile(text)?.let { return it }
    }
    return aiVoiceEngine.findCachedAudioFile(text, currentSettings.aiVoiceName)
  }

  private fun playSavedAiFile(
    file: File,
    offlineSegments: List<String>,
    deleteAfterPlay: Boolean = false,
  ) {
    activeJob =
      scope.launch {
        playFileOnActiveCoroutine(file, offlineSegments, deleteAfterPlay)
      }
  }

  private suspend fun playFileOnActiveCoroutine(
    file: File,
    offlineSegments: List<String>,
    deleteAfterPlay: Boolean = false,
  ) {
    _isSpeaking.value = true
    try {
      aiVoiceEngine.playAudioFile(file, currentSettings.speechRate)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      speakOfflineSegments(offlineSegments)
    } finally {
      _isSpeaking.value = false
      if (deleteAfterPlay) {
        runCatching { file.delete() }
      }
    }
  }

  private fun speakOfflineSegments(segments: List<String>) {
    if (segments.isEmpty()) return
    if (!ready) {
      pendingOfflineSegments = segments
      return
    }
    // Refresh voice selection in case online state changed so Neural voice is picked when online
    configureBestVoices()

    val engine = tts ?: return
    engine.setSpeechRate(currentSettings.speechRate)
    engine.setPitch(currentSettings.speechPitch)
    engine.stop()
    _isSpeaking.value = true

    val cleanSegments = segments.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanSegments.isEmpty()) {
      _isSpeaking.value = false
      return
    }

    val batchPrefix = "mcq_${System.currentTimeMillis()}"
    currentBatchPrefix = batchPrefix

    var itemIdx = 0
    cleanSegments.forEachIndexed { segIdx, seg ->
      val isBengali = bengaliCharRegex.containsMatchIn(seg)
      applyVoiceForSegment(engine, isBengali)
      val mode = if (itemIdx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
      engine.speak(seg, mode, null, "${batchPrefix}_${itemIdx++}")
      if (segIdx < cleanSegments.lastIndex) {
        engine.playSilentUtterance(220L, TextToSpeech.QUEUE_ADD, "${batchPrefix}_${itemIdx++}")
      }
    }
    // Trailing silence utterance prevents clipping of the very last spoken syllable
    engine.playSilentUtterance(260L, TextToSpeech.QUEUE_ADD, "${batchPrefix}_end")
  }

  private fun applyVoiceForSegment(engine: TextToSpeech, isBengali: Boolean) {
    if (isBengali) {
      val v = bestBengaliVoice
      if (v != null) {
        engine.voice = v
      } else {
        val res = engine.setLanguage(bengaliLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
          engine.setLanguage(Locale.forLanguageTag("bn-IN"))
        }
      }
    } else {
      val v = bestEnglishVoice
      if (v != null) {
        engine.voice = v
      } else {
        engine.setLanguage(Locale.US)
      }
    }
  }

  private fun cleanSpeechText(raw: String): String {
    return raw
      .replace("—", ", ")
      .replace("–", ", ")
      .replace("...", "। ")
      .replace(Regex("[*`#]"), "")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  fun openInstallTtsDataIntent(): Intent {
    return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun openTtsSettingsIntent(): Intent {
    return Intent("com.android.settings.TTS_SETTINGS").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun isOnline(): Boolean {
    val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  fun stop() {
    pendingOfflineSegments = null
    currentBatchPrefix = ""
    activeJob?.cancel()
    activeJob = null
    aiVoiceEngine.stopPlayback()
    runCatching { tts?.stop() }
    _isSynthesizing.value = false
    _isSpeaking.value = false
    _previewingElevenLabsVoiceId.value = null
  }

  fun shutdown() {
    stop()
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    ready = false
    scope.cancel()
  }
}
