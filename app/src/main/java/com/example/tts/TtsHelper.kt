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
  @Volatile private var activeOfflineCompletion: CompletableDeferred<Unit>? = null

  private var currentSettings = VoiceSettings()
  var onActiveKeyRotated: ((String) -> Unit)? = null
  var onActiveElevenLabsKeyRotated: ((String) -> Unit)? = null

  companion object {
    const val SHARED_CORRECT_PHRASE = "সঠিক।"
    const val SHARED_WRONG_PREFIX_PHRASE = "ভুল। সঠিক উত্তর"
    const val SHARED_WRONG_ONLY_PHRASE = "ভুল।"

    fun stripSquareBracketNotes(raw: String): String {
      if (!raw.contains('[')) return raw
      var current = raw
      val bracketRegex = Regex("\\[[^\\[\\]]*\\]")
      while (true) {
        val next = bracketRegex.replace(current, " ")
        if (next == current) break
        current = next
      }
      return current
        .replace(Regex("[ \\t]+([,.;:?!।])"), "$1")
        .replace(Regex("[ \\t]{2,}"), " ")
        .lines()
        .joinToString("\n") { it.trim() }
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
    }
  }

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
                  activeOfflineCompletion?.complete(Unit)
                  activeOfflineCompletion = null
                }
              }

              @Deprecated("Deprecated in Java")
              override fun onError(utteranceId: String?) {
                val id = utteranceId ?: ""
                if (id.isNotEmpty()) synthesisWaiters.remove(id)?.complete(false)
                if (currentBatchPrefix.isEmpty() || id.startsWith(currentBatchPrefix)) {
                  _isSpeaking.value = false
                  activeOfflineCompletion?.complete(Unit)
                  activeOfflineCompletion = null
                }
              }

              override fun onError(utteranceId: String?, errorCode: Int) {
                val id = utteranceId ?: ""
                if (id.isNotEmpty()) synthesisWaiters.remove(id)?.complete(false)
                if (currentBatchPrefix.isEmpty() || id.startsWith(currentBatchPrefix)) {
                  _isSpeaking.value = false
                  activeOfflineCompletion?.complete(Unit)
                  activeOfflineCompletion = null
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
        append(stripSquareBracketNotes(q.question).trim())
        append("\n")
        q.options.forEachIndexed { index, option ->
          val label = bengaliOptionLabels.getOrElse(index) { ('A' + index).toString() }
          val cleanOpt = stripSquareBracketNotes(option).trim()
          append("$label) $cleanOpt\n")
        }
      }
      .trim()
  }

  fun buildQuestionDeviceScript(q: McqQuestion): String {
    return buildString {
        val cleanQ = cleanSpeechText(q.question)
        if (cleanQ.isNotBlank()) {
          append(cleanQ)
          append("। ")
        }
        q.options.forEachIndexed { index, option ->
          val label = bengaliOptionLabels.getOrElse(index) { ('A' + index).toString() }
          val cleanOpt = cleanSpeechText(option)
          if (cleanOpt.isNotBlank()) {
            append("$label। $cleanOpt। ")
          } else {
            append("$label। ")
          }
        }
      }
      .trim()
  }

  fun buildFlashcardQuestionScript(q: McqQuestion): String {
    return stripSquareBracketNotes(q.question).trim()
  }

  fun buildFlashcardQuestionDeviceScript(q: McqQuestion): String {
    return cleanSpeechText(q.question)
  }

  fun buildFlashcardAnswerScript(q: McqQuestion): String {
    val cleanAns = cleanSpeechText(q.options.getOrElse(q.answerIndex) { "" })
    val cleanExp = cleanSpeechText(q.explanation)
    return when {
      cleanAns.isNotBlank() && cleanExp.isNotBlank() -> "$cleanAns। $cleanExp"
      cleanAns.isNotBlank() -> cleanAns
      else -> cleanExp
    }
  }

  fun buildCleanOptionScript(optionText: String): String = cleanSpeechText(optionText)

  fun buildCleanExplanationScript(explanation: String): String = cleanSpeechText(explanation)

  fun buildFeedbackClipSegments(
    isCorrect: Boolean,
    correctOption: String,
    explanation: String,
  ): List<String> {
    val cleanOpt = cleanSpeechText(correctOption)
    val cleanExp = cleanSpeechText(explanation)
    return if (isCorrect) {
      buildList {
        add(SHARED_CORRECT_PHRASE)
        if (cleanExp.isNotBlank()) add(cleanExp)
      }
    } else {
      buildList {
        if (cleanOpt.isNotBlank()) {
          add(SHARED_WRONG_PREFIX_PHRASE)
          add(cleanOpt)
        } else {
          add(SHARED_WRONG_ONLY_PHRASE)
        }
        if (cleanExp.isNotBlank()) add(cleanExp)
      }
    }
  }

  fun buildFlashcardAnswerClipSegments(q: McqQuestion): List<String> {
    val cleanAns = cleanSpeechText(q.options.getOrElse(q.answerIndex) { "" })
    val cleanExp = cleanSpeechText(q.explanation)
    return buildList {
      if (cleanAns.isNotBlank()) add(cleanAns)
      if (cleanExp.isNotBlank()) add(cleanExp)
    }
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
    val cleanQ = cleanSpeechText(q.question)
    if (cleanQ.isNotBlank()) {
      segments += cleanQ
    }
    q.options.forEachIndexed { index, option ->
      val label = bengaliOptionLabels.getOrElse(index) { ('A' + index).toString() }
      val cleanOpt = cleanSpeechText(option)
      segments += if (cleanOpt.isNotBlank()) "$label। $cleanOpt" else label
    }
    val aiScript = buildQuestionAiScript(q)
    if (aiScript.isBlank() && segments.isEmpty()) return

    speakStructured(aiScript = aiScript, offlineSegments = segments, isQuickFeedback = false)
  }

  fun speakFlashcardQuestion(q: McqQuestion) {
    val aiScript = buildFlashcardQuestionScript(q)
    val deviceText = buildFlashcardQuestionDeviceScript(q)
    if (aiScript.isBlank() && deviceText.isBlank()) return
    speakStructured(
      aiScript = aiScript.ifBlank { deviceText },
      offlineSegments = listOf(deviceText.ifBlank { aiScript }),
      isQuickFeedback = false,
    )
  }

  fun speakFlashcardAnswer(q: McqQuestion) {
    val script = buildFlashcardAnswerScript(q)
    val modular = buildFlashcardAnswerClipSegments(q)
    if (script.isBlank() && modular.isEmpty()) return
    speakStructured(
      aiScript = script.ifBlank { modular.joinToString("। ") },
      offlineSegments = listOf(script.ifBlank { modular.joinToString("। ") }),
      isQuickFeedback = q.explanation.isBlank(),
      modularAiScripts = modular,
    )
  }

  suspend fun speakFlashcardQuestionAndAwait(q: McqQuestion) {
    val aiScript = buildFlashcardQuestionScript(q)
    val deviceText = buildFlashcardQuestionDeviceScript(q)
    if (aiScript.isBlank() && deviceText.isBlank()) return
    speakStructuredAndAwait(
      aiScript = aiScript.ifBlank { deviceText },
      offlineSegments = listOf(deviceText.ifBlank { aiScript }),
      isQuickFeedback = false,
    )
  }

  suspend fun speakFlashcardAnswerAndAwait(q: McqQuestion) {
    val script = buildFlashcardAnswerScript(q)
    val modular = buildFlashcardAnswerClipSegments(q)
    if (script.isBlank() && modular.isEmpty()) return
    speakStructuredAndAwait(
      aiScript = script.ifBlank { modular.joinToString("। ") },
      offlineSegments = listOf(script.ifBlank { modular.joinToString("। ") }),
      isQuickFeedback = q.explanation.isBlank(),
      modularAiScripts = modular,
    )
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
      val base = if (cleanOpt.isNotBlank()) "ভুল। সঠিক উত্তর $cleanOpt।" else "ভুল।"
      if (cleanExp.isNotBlank()) "$base $cleanExp" else base
    }
  }

  fun speakFeedback(isCorrect: Boolean, correctOption: String, explanation: String) {
    val text = buildFeedbackSpeechText(isCorrect, correctOption, explanation)
    val modular = buildFeedbackClipSegments(isCorrect, correctOption, explanation)
    val cleanOpt = cleanSpeechText(correctOption)
    val cleanExp = cleanSpeechText(explanation)
    val hybridFallback =
      if (!isCorrect && cleanOpt.isNotBlank() && cleanExp.isNotBlank()) {
        listOf(SHARED_WRONG_PREFIX_PHRASE, "$cleanOpt। $cleanExp")
      } else {
        emptyList()
      }
    speakStructured(
      aiScript = text,
      offlineSegments = listOf(text),
      isQuickFeedback = explanation.isBlank(),
      modularAiScripts = modular,
      hybridCachedCandidates = if (hybridFallback.isNotEmpty()) listOf(hybridFallback) else emptyList(),
    )
  }

  fun speak(text: String, allowResetCooldown: Boolean = false, isPreview: Boolean = false) {
    val cleanAi = stripSquareBracketNotes(text)
    val cleanOffline = cleanSpeechText(text)
    if (cleanAi.isBlank() && cleanOffline.isBlank()) return
    if (allowResetCooldown) {
      aiVoiceEngine.resetQuotaCooldown()
    }
    speakStructured(
      aiScript = cleanAi.ifBlank { cleanOffline },
      offlineSegments = listOf(cleanOffline.ifBlank { cleanAi }),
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
    modularAiScripts: List<String> = emptyList(),
    hybridCachedCandidates: List<List<String>> = emptyList(),
  ) {
    stop()
    _voiceError.value = null
    activeJob =
      scope.launch {
        executeSpeakStructured(
          aiScript = aiScript,
          offlineSegments = offlineSegments,
          isQuickFeedback = isQuickFeedback,
          isPreview = isPreview,
          awaitOfflineCompletion = false,
          modularAiScripts = modularAiScripts,
          hybridCachedCandidates = hybridCachedCandidates,
        )
      }
  }

  private suspend fun speakStructuredAndAwait(
    aiScript: String,
    offlineSegments: List<String>,
    isQuickFeedback: Boolean,
    modularAiScripts: List<String> = emptyList(),
    hybridCachedCandidates: List<List<String>> = emptyList(),
  ) {
    stop()
    _voiceError.value = null
    val job =
      scope.launch {
        executeSpeakStructured(
          aiScript = aiScript,
          offlineSegments = offlineSegments,
          isQuickFeedback = isQuickFeedback,
          isPreview = false,
          awaitOfflineCompletion = true,
          modularAiScripts = modularAiScripts,
          hybridCachedCandidates = hybridCachedCandidates,
        )
      }
    activeJob = job
    try {
      job.join()
    } catch (e: CancellationException) {
      stop()
      throw e
    }
  }

  private data class ResolvedClipFile(val file: File, val deleteAfterPlay: Boolean)

  private suspend fun executeSpeakStructured(
    aiScript: String,
    offlineSegments: List<String>,
    isQuickFeedback: Boolean,
    isPreview: Boolean,
    awaitOfflineCompletion: Boolean,
    modularAiScripts: List<String> = emptyList(),
    hybridCachedCandidates: List<List<String>> = emptyList(),
  ) {
    suspend fun playOffline(segments: List<String>) {
      if (awaitOfflineCompletion) {
        speakOfflineSegmentsAndAwait(segments)
      } else {
        speakOfflineSegments(segments)
      }
    }

    val cleanModular = modularAiScripts.map { it.trim() }.filter { it.isNotEmpty() }

    // 1a. Always play legacy combined clip from persistent voice_audio/ if already downloaded
    val legacyCachedFile = findPreferredCachedFile(aiScript)
    if (legacyCachedFile != null) {
      playFilesSequentiallyOnActiveCoroutine(
        clips = listOf(ResolvedClipFile(legacyCachedFile, deleteAfterPlay = false)),
        offlineSegments = offlineSegments,
        awaitOffline = awaitOfflineCompletion,
      )
      return
    }

    // 1b. Check hybrid cached sequence (e.g., [shared_wrong_prefix, legacy_flashcard_answer])
    for (candidate in hybridCachedCandidates) {
      val cleanCand = candidate.map { it.trim() }.filter { it.isNotEmpty() }
      if (cleanCand.isNotEmpty()) {
        val resolved = cleanCand.mapNotNull { seg -> findPreferredCachedFile(seg)?.let { ResolvedClipFile(it, false) } }
        if (resolved.size == cleanCand.size) {
          playFilesSequentiallyOnActiveCoroutine(
            clips = resolved,
            offlineSegments = offlineSegments,
            awaitOffline = awaitOfflineCompletion,
          )
          return
        }
      }
    }

    // 1c. Check modular shared+deduplicated clips: ONLY use cached audio if ALL segments are present
    if (cleanModular.isNotEmpty()) {
      val cachedAll = cleanModular.mapNotNull { seg -> findPreferredCachedFile(seg)?.let { ResolvedClipFile(it, false) } }
      if (cachedAll.size == cleanModular.size) {
        playFilesSequentiallyOnActiveCoroutine(
          clips = cachedAll,
          offlineSegments = offlineSegments,
          awaitOffline = awaitOfflineCompletion,
        )
        return
      }
    }

    // 2. Enforce Practice Auto-Download Permission:
    //    Unless user enabled autoDownloadAudioInPractice in Settings (or explicitly pressed Preview),
    //    NEVER download/save audio files or consume quota during Practice!
    val canDownloadInPractice = currentSettings.autoDownloadAudioInPractice
    if (!isPreview && !canDownloadInPractice) {
      playOffline(offlineSegments)
      return
    }

    // 3. When auto-download/preview is enabled, synthesize ONLY missing segments so shared phrases
    //    ("সঠিক।", "ভুল। সঠিক উত্তর") and duplicate answers are cached once and reused everywhere.
    val targetSegments = if (cleanModular.isNotEmpty()) cleanModular else listOf(aiScript)
    val resolvedClips = mutableListOf<ResolvedClipFile>()

    suspend fun synthesizeSingleSegment(segmentText: String): ResolvedClipFile? {
      findPreferredCachedFile(segmentText)?.let { cached ->
        return ResolvedClipFile(cached, deleteAfterPlay = false)
      }

      if (currentSettings.useHumanAiVoice) {
        val skipForQuotaSaver = currentSettings.aiQuotaSaver && isQuickFeedback && targetSegments.size == 1
        if (isOnline() && !skipForQuotaSaver) {
          if (currentSettings.humanVoiceProvider == HumanVoiceProvider.ELEVEN_LABS) {
            val elKeys = currentSettings.elevenLabsApiKeys
            if (elKeys.isEmpty()) {
              _voiceError.value = "ElevenLabs ব্যবহার করতে অন্তত একটি ElevenLabs API Key যোগ করুন।"
              return null
            }
            val activeEl = currentSettings.activeElevenLabsKey ?: elKeys.first()
            val orderedElKeys =
              if (currentSettings.autoRotateElevenLabsKey) {
                listOf(activeEl) + elKeys.filter { it.id != activeEl.id }
              } else {
                listOf(activeEl)
              }
            var lastError: String? = null
            for (entry in orderedElKeys) {
              when (
                val outcome =
                  aiVoiceEngine.synthesizeWithElevenLabs(
                    text = segmentText,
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
                  return ResolvedClipFile(outcome.audioFile, deleteAfterPlay = !canDownloadInPractice)
                }
                is ApiKeySynthesisOutcome.InvalidKey -> lastError = outcome.message
                is ApiKeySynthesisOutcome.RateLimited -> lastError = outcome.message
                is ApiKeySynthesisOutcome.Error -> {
                  lastError = outcome.message
                  break
                }
              }
            }
            _voiceError.value =
              lastError ?: "ElevenLabs API Key-এর ক্রেডিট শেষ বা ত্রুটি হয়েছে; অন্য Key যোগ করুন।"
            return null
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
            var lastError: String? = null
            for (entry in orderedKeys) {
              when (
                val outcome =
                  aiVoiceEngine.synthesizeWithUserApiKey(
                    text = segmentText,
                    voiceName = currentSettings.aiVoiceName,
                    apiKey = entry.key,
                    saveToPersistentCache = canDownloadInPractice,
                  )
              ) {
                is ApiKeySynthesisOutcome.Success -> {
                  if (entry.id != active.id) {
                    onActiveKeyRotated?.invoke(entry.id)
                  }
                  return ResolvedClipFile(outcome.audioFile, deleteAfterPlay = !canDownloadInPractice)
                }
                is ApiKeySynthesisOutcome.InvalidKey -> lastError = outcome.message
                is ApiKeySynthesisOutcome.RateLimited -> lastError = outcome.message
                is ApiKeySynthesisOutcome.Error -> {
                  lastError = outcome.message
                  break
                }
              }
            }
            _voiceError.value =
              lastError ?: "Gemini API Key-এর কোটা পূর্ণ হয়েছে; অন্য API Key যোগ করুন।"
            return null
          } else if (!aiVoiceEngine.isInQuotaCooldown()) {
            when (
              val result =
                aiVoiceEngine.synthesizeAndSave(
                  text = segmentText,
                  voiceName = currentSettings.aiVoiceName,
                  saveToPersistentCache = canDownloadInPractice,
                )
            ) {
              is AiSynthesisResult.Success ->
                return ResolvedClipFile(result.audioFile, deleteAfterPlay = !canDownloadInPractice)
              is AiSynthesisResult.Error -> {
                _voiceError.value = result.message
                return null
              }
            }
          }
        }
      }

      if (canDownloadInPractice && !isPreview) {
        val deviceText =
          if (targetSegments.size == 1) offlineSegments.joinToString("। ").ifBlank { segmentText }
          else segmentText
        val saved = synthesizeScriptToCacheWithDeviceTts(aiScript = segmentText, deviceScript = deviceText)
        if (saved != null) {
          return ResolvedClipFile(saved, deleteAfterPlay = false)
        }
      }
      return null
    }

    _isSynthesizing.value = true
    var allSucceeded = true
    try {
      for (seg in targetSegments) {
        val clip = synthesizeSingleSegment(seg)
        if (clip == null) {
          allSucceeded = false
          break
        }
        resolvedClips += clip
      }
    } finally {
      _isSynthesizing.value = false
    }

    if (allSucceeded && resolvedClips.isNotEmpty()) {
      playFilesSequentiallyOnActiveCoroutine(
        clips = resolvedClips,
        offlineSegments = offlineSegments,
        awaitOffline = awaitOfflineCompletion,
      )
    } else {
      resolvedClips.forEach { clip ->
        if (clip.deleteAfterPlay) runCatching { clip.file.delete() }
      }
      playOffline(offlineSegments)
    }
  }

  private fun findPreferredCachedFile(text: String): File? {
    if (text.isBlank()) return null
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

  private suspend fun playFilesSequentiallyOnActiveCoroutine(
    clips: List<ResolvedClipFile>,
    offlineSegments: List<String>,
    awaitOffline: Boolean = false,
  ) {
    if (clips.isEmpty()) return
    _isSpeaking.value = true
    var fallbackTriggered = false
    try {
      for (clip in clips) {
        aiVoiceEngine.playAudioFile(clip.file, currentSettings.speechRate)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      fallbackTriggered = true
      if (awaitOffline) {
        speakOfflineSegmentsAndAwait(offlineSegments)
      } else {
        speakOfflineSegments(offlineSegments)
      }
    } finally {
      if (!fallbackTriggered) {
        _isSpeaking.value = false
      }
      clips.forEach { clip ->
        if (clip.deleteAfterPlay) {
          runCatching { clip.file.delete() }
        }
      }
    }
  }

  private suspend fun speakOfflineSegmentsAndAwait(segments: List<String>) {
    val cleanSegments = segments.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanSegments.isEmpty()) return
    val waitStart = System.currentTimeMillis()
    while (!ready && System.currentTimeMillis() - waitStart < 5_000L) {
      delay(100L)
    }
    if (!ready) return
    val deferred = CompletableDeferred<Unit>()
    speakOfflineSegments(cleanSegments, completionDeferred = deferred)
    try {
      withTimeoutOrNull(90_000L) { deferred.await() }
    } finally {
      if (activeOfflineCompletion === deferred) {
        activeOfflineCompletion = null
      }
    }
  }

  private fun speakOfflineSegments(
    segments: List<String>,
    completionDeferred: CompletableDeferred<Unit>? = null,
  ) {
    if (segments.isEmpty()) {
      completionDeferred?.complete(Unit)
      return
    }
    if (!ready) {
      pendingOfflineSegments = segments
      completionDeferred?.complete(Unit)
      return
    }
    // Refresh voice selection in case online state changed so Neural voice is picked when online
    configureBestVoices()

    val engine = tts
    if (engine == null) {
      completionDeferred?.complete(Unit)
      return
    }
    engine.setSpeechRate(currentSettings.speechRate)
    engine.setPitch(currentSettings.speechPitch)
    engine.stop()
    activeOfflineCompletion?.complete(Unit)
    activeOfflineCompletion = completionDeferred
    _isSpeaking.value = true

    val cleanSegments = segments.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanSegments.isEmpty()) {
      _isSpeaking.value = false
      activeOfflineCompletion?.complete(Unit)
      activeOfflineCompletion = null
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
    return stripSquareBracketNotes(raw)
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
    activeOfflineCompletion?.complete(Unit)
    activeOfflineCompletion = null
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
