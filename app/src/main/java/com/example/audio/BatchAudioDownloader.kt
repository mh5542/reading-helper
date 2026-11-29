package com.example.audio

import android.content.Context
import com.example.ai.ApiKeySynthesisOutcome
import com.example.data.local.GeminiApiKeyEntry
import com.example.data.model.McqQuestion
import com.example.tts.TtsHelper
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class BatchVoiceMode(val label: String, val subtitle: String) {
  NATURAL_HD(
    label = "ন্যাচারাল এইচডি (Natural HD)",
    subtitle = "গুগল ন্যাচারাল/এইচডি ভয়েস — কোনো API Key বা কোটা ছাড়াই দ্রুত ডাউনলোড।",
  ),
  GEMINI_HUMAN_AI(
    label = "জেমিনি হিউম্যান এআই (Gemini Human AI)",
    subtitle =
      "শুধুমাত্র আপনার Gemini API Key দিয়ে মানুষের মতো কণ্ঠে ডাউনলোড (কখনো ন্যাচারাল-এ পরিবর্তন হবে না)।",
  ),
  ELEVEN_LABS_AI(
    label = "ইলেভেন ল্যাবস এআই (ElevenLabs API)",
    subtitle =
      "শুধুমাত্র আপনার ElevenLabs API Key দিয়ে মানুষের মতো কণ্ঠে MP3 ডাউনলোড (কখনো অন্য মোডে পরিবর্তন হবে না)।",
  ),
}

enum class BatchAudioScope(
  val label: String,
  val subtitle: String,
  val clipsPerQuestion: Int,
) {
  ALL_MCQ_AND_FLASHCARD(
    label = "সব (MCQ + ফ্ল্যাশকার্ড)",
    subtitle = "MCQ ও ফ্ল্যাশকার্ড সব অডিও নামবে — ‘সঠিক/ভুল’ কমন কথা, একই উত্তর ও ব্যাখ্যা একবারই ডাউনলোড হয়ে সব জায়গায় ব্যবহার হবে।",
    clipsPerQuestion = 5,
  ),
  FLASHCARD_ONLY(
    label = "শুধু ফ্ল্যাশকার্ড (মুখস্ত)",
    subtitle = "মুখস্ত করার জন্য প্রতিটি ফ্ল্যাশকার্ডের প্রশ্ন, উত্তর ও ব্যাখ্যা (একই অংশ একবারই) ডাউনলোড হবে।",
    clipsPerQuestion = 2,
  ),
  MCQ_ONLY(
    label = "শুধু MCQ (প্র্যাকটিস)",
    subtitle = "MCQ প্রশ্ন, উত্তর ও ব্যাখ্যা নামবে — কমন ‘সঠিক/ভুল’ কথাগুলো শুধু একবারই ডাউনলোড হবে।",
    clipsPerQuestion = 3,
  );

  val includesMcq: Boolean
    get() = this == ALL_MCQ_AND_FLASHCARD || this == MCQ_ONLY

  val includesFlashcard: Boolean
    get() = this == ALL_MCQ_AND_FLASHCARD || this == FLASHCARD_ONLY
}

data class BatchAudioTarget(
  val title: String,
  val pathSegments: List<String>,
  val questions: List<McqQuestion>,
  val isExternalJsonFile: Boolean = false,
)

data class BatchDownloadState(
  val isRunning: Boolean = false,
  val targetTitle: String = "",
  val outputFolderDisplay: String = "",
  val totalCount: Int = 0,
  val processedCount: Int = 0,
  val exportedCount: Int = 0,
  val aiGeneratedCount: Int = 0,
  val elevenLabsGeneratedCount: Int = 0,
  val hdGeneratedCount: Int = 0,
  val cachedReusedCount: Int = 0,
  val failedCount: Int = 0,
  val currentQuestionSnippet: String = "",
  val activeKeyLabel: String = "",
  val waitSecondsRemaining: Int = 0,
  val waitReason: String? = null,
  val needsApiKey: Boolean = false,
  val engineNote: String? = null,
  val isFinished: Boolean = false,
  val wasCancelled: Boolean = false,
)

class BatchAudioDownloader(
  private val context: Context,
  private val ttsHelper: TtsHelper,
) {
  private val _state = MutableStateFlow(BatchDownloadState())
  val state: StateFlow<BatchDownloadState> = _state.asStateFlow()

  fun resetState() {
    if (!_state.value.isRunning) {
      _state.value = BatchDownloadState()
    }
  }

  suspend fun downloadBatch(
    target: BatchAudioTarget,
    mode: BatchVoiceMode,
    voiceName: String,
    apiKeys: List<GeminiApiKeyEntry>,
    activeApiKeyId: String,
    autoRotateKey: Boolean,
    intervalSeconds: Int,
    onRotateKey: (String) -> Unit,
    elevenLabsApiKeys: List<GeminiApiKeyEntry> = emptyList(),
    activeElevenLabsKeyId: String = "",
    autoRotateElevenLabsKey: Boolean = true,
    elevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    elevenLabsModelId: String = "eleven_v3",
    elevenLabsIntervalSeconds: Int = 3,
    onRotateElevenLabsKey: (String) -> Unit = {},
    persistedAudioFolderUri: String = "",
    contentScope: BatchAudioScope = BatchAudioScope.MCQ_ONLY,
  ) =
    withContext(Dispatchers.IO) {
      val questions = target.questions
      val subfolderName = DownloadsAudioExporter.sanitizeName(target.title, "MCQ_Audio")
      val displayFolder = DownloadsAudioExporter.displayLocation(subfolderName)
      val estimatedTotal = questions.size * contentScope.clipsPerQuestion

    if (questions.isEmpty()) {
      _state.value =
        BatchDownloadState(
          isRunning = false,
          targetTitle = target.title,
          outputFolderDisplay = displayFolder,
          engineNote = "এই ফোল্ডার বা ফাইলে কোনো প্রশ্ন পাওয়া যায়নি।",
          isFinished = true,
        )
      return@withContext
    }

    // Strict mode isolation: Gemini and ElevenLabs modes NEVER run without their own API Key and NEVER fall back to Natural HD
    if (mode == BatchVoiceMode.GEMINI_HUMAN_AI) {
      if (apiKeys.isEmpty()) {
        _state.value =
          BatchDownloadState(
            isRunning = false,
            targetTitle = target.title,
            outputFolderDisplay = displayFolder,
            totalCount = estimatedTotal,
            needsApiKey = true,
            engineNote =
              "জেমিনি হিউম্যান এআই দিয়ে ডাউনলোড করতে অন্তত একটি Gemini API Key যোগ করুন। (ন্যাচারাল এইচডি দিয়ে ডাউনলোড করা হয়নি)",
            isFinished = true,
          )
        return@withContext
      }
      if (!ttsHelper.isOnline()) {
        _state.value =
          BatchDownloadState(
            isRunning = false,
            targetTitle = target.title,
            outputFolderDisplay = displayFolder,
            totalCount = estimatedTotal,
            engineNote =
              "ইন্টারনেট সংযোগ নেই। জেমিনি হিউম্যান এআই-এর জন্য ইন্টারনেট সংযোগ চালু করে আবার চেষ্টা করুন।",
            isFinished = true,
          )
        return@withContext
      }
    }

    if (mode == BatchVoiceMode.ELEVEN_LABS_AI) {
      if (elevenLabsApiKeys.isEmpty()) {
        _state.value =
          BatchDownloadState(
            isRunning = false,
            targetTitle = target.title,
            outputFolderDisplay = displayFolder,
            totalCount = estimatedTotal,
            needsApiKey = true,
            engineNote =
              "ElevenLabs দিয়ে ডাউনলোড করতে অন্তত একটি ElevenLabs API Key যোগ করুন। (অন্য কোনো মোডে পরিবর্তন করা হয়নি)",
            isFinished = true,
          )
        return@withContext
      }
      if (!ttsHelper.isOnline()) {
        _state.value =
          BatchDownloadState(
            isRunning = false,
            targetTitle = target.title,
            outputFolderDisplay = displayFolder,
            totalCount = estimatedTotal,
            engineNote =
              "ইন্টারনেট সংযোগ নেই। ElevenLabs-এর জন্য ইন্টারনেট সংযোগ চালু করে আবার চেষ্টা করুন।",
            isFinished = true,
          )
        return@withContext
      }
    }

    val aiEngine = ttsHelper.aiVoiceEngine
    val activeKeysList =
      if (mode == BatchVoiceMode.ELEVEN_LABS_AI) elevenLabsApiKeys else apiKeys
    val initialKeyId =
      if (mode == BatchVoiceMode.ELEVEN_LABS_AI) activeElevenLabsKeyId else activeApiKeyId
    val autoRotateForMode =
      if (mode == BatchVoiceMode.ELEVEN_LABS_AI) autoRotateElevenLabsKey else autoRotateKey
    val rotateCallback =
      if (mode == BatchVoiceMode.ELEVEN_LABS_AI) onRotateElevenLabsKey else onRotateKey
    val safeInterval =
      if (mode == BatchVoiceMode.ELEVEN_LABS_AI) elevenLabsIntervalSeconds.coerceIn(1, 60)
      else intervalSeconds.coerceIn(3, 120)

    var currentKey: GeminiApiKeyEntry? =
      activeKeysList.firstOrNull { it.id == initialKeyId } ?: activeKeysList.firstOrNull()
    val exhaustedKeyIds = mutableSetOf<String>()

    var aiCount = 0
    var elCount = 0
    var hdCount = 0
    var cachedCount = 0
    var exportedCount = 0
    var failedCount = 0
    var statusNote: String? = null
    var madeLiveApiCallThisRun = false

    fun findCachedForMode(script: String): File? {
      if (script.isBlank()) return null
      return when (mode) {
        BatchVoiceMode.NATURAL_HD ->
          aiEngine.findCachedDeviceTtsFile(script)
            ?: aiEngine.findCachedExternalSyncAudioFile(script, listOf("wav", "mp3", "ogg", "m4a"))
        BatchVoiceMode.ELEVEN_LABS_AI ->
          aiEngine.findCachedElevenLabsAudioFile(script, elevenLabsVoiceId, elevenLabsModelId)
        BatchVoiceMode.GEMINI_HUMAN_AI ->
          aiEngine.findCachedGeminiAudioFile(script, voiceName)
            ?: aiEngine.findCachedExternalSyncAudioFile(script, listOf("wav"))
      }
    }

    data class BatchClipTask(
      val questionIndex: Int,
      val questionText: String,
      val partFileTag: String,
      val snippetLabel: String,
      val aiScript: String,
      val deviceScript: String,
      val exportSubfolderName: String = subfolderName,
      val targetFileNameOverride: String? = null,
    )

    val seenScriptHashes = HashSet<String>()
    val tasks = mutableListOf<BatchClipTask>()
    fun enqueueUniqueTask(task: BatchClipTask) {
      if (task.aiScript.isBlank()) return
      val hash = aiEngine.computeTextHash(task.aiScript)
      if (!seenScriptHashes.add(hash)) return
      tasks += task
    }

    questions.forEachIndexed { qIdx, q ->
      val cleanQuestionPreview =
        TtsHelper.stripSquareBracketNotes(q.question).ifBlank { q.question }
      val correctOptRaw = q.options.getOrElse(q.answerIndex) { "" }
      val cleanOpt = ttsHelper.buildCleanOptionScript(correctOptRaw)
      val cleanExp = ttsHelper.buildCleanExplanationScript(q.explanation)
      val fcLegacy = ttsHelper.buildFlashcardAnswerScript(q)
      val fcLegacyCached = fcLegacy.isNotBlank() && findCachedForMode(fcLegacy) != null

      if (contentScope.includesMcq) {
        val qAiScript = ttsHelper.buildQuestionAiScript(q)
        val qDevScript = ttsHelper.buildQuestionDeviceScript(q)
        if (qAiScript.isNotBlank() || qDevScript.isNotBlank()) {
          enqueueUniqueTask(
            BatchClipTask(
              questionIndex = qIdx,
              questionText = q.question,
              partFileTag = "1_প্রশ্ন",
              snippetLabel = "প্রশ্ন ${qIdx + 1}: ${cleanQuestionPreview.take(56)}",
              aiScript = qAiScript.ifBlank { qDevScript },
              deviceScript = qDevScript.ifBlank { qAiScript },
            )
          )
        }

        val legacyCorrect =
          ttsHelper.buildFeedbackSpeechText(
            isCorrect = true,
            correctOption = correctOptRaw,
            explanation = q.explanation,
          )
        val legacyCorrectCached = findCachedForMode(legacyCorrect) != null
        if (legacyCorrectCached) {
          enqueueUniqueTask(
            BatchClipTask(
              questionIndex = qIdx,
              questionText = q.question,
              partFileTag = "2_সঠিক",
              snippetLabel = "প্রশ্ন ${qIdx + 1} (সঠিক অংশ): ${legacyCorrect.take(52)}",
              aiScript = legacyCorrect,
              deviceScript = legacyCorrect,
            )
          )
        } else {
          enqueueUniqueTask(
            BatchClipTask(
              questionIndex = -1,
              questionText = "",
              partFileTag = "shared_correct",
              snippetLabel = "কমন কথা (একবারই): ${TtsHelper.SHARED_CORRECT_PHRASE}",
              aiScript = TtsHelper.SHARED_CORRECT_PHRASE,
              deviceScript = TtsHelper.SHARED_CORRECT_PHRASE,
              exportSubfolderName = DownloadsAudioExporter.SHARED_PHRASES_FOLDER,
              targetFileNameOverride = "shared_correct",
            )
          )
        }

        val legacyWrong =
          ttsHelper.buildFeedbackSpeechText(
            isCorrect = false,
            correctOption = correctOptRaw,
            explanation = q.explanation,
          )
        val legacyWrongCached = findCachedForMode(legacyWrong) != null
        if (legacyWrongCached) {
          enqueueUniqueTask(
            BatchClipTask(
              questionIndex = qIdx,
              questionText = q.question,
              partFileTag = "3_ভুল",
              snippetLabel = "প্রশ্ন ${qIdx + 1} (ভুল অংশ): ${legacyWrong.take(52)}",
              aiScript = legacyWrong,
              deviceScript = legacyWrong,
            )
          )
        } else {
          if (cleanOpt.isNotBlank()) {
            enqueueUniqueTask(
              BatchClipTask(
                questionIndex = -1,
                questionText = "",
                partFileTag = "shared_wrong_prefix",
                snippetLabel = "কমন কথা (একবারই): ${TtsHelper.SHARED_WRONG_PREFIX_PHRASE}",
                aiScript = TtsHelper.SHARED_WRONG_PREFIX_PHRASE,
                deviceScript = TtsHelper.SHARED_WRONG_PREFIX_PHRASE,
                exportSubfolderName = DownloadsAudioExporter.SHARED_PHRASES_FOLDER,
                targetFileNameOverride = "shared_wrong_prefix",
              )
            )
            if (fcLegacyCached && cleanExp.isNotBlank()) {
              enqueueUniqueTask(
                BatchClipTask(
                  questionIndex = qIdx,
                  questionText = q.question,
                  partFileTag = "5_ফ্ল্যাশ_উত্তর",
                  snippetLabel = "ফ্ল্যাশকার্ড ${qIdx + 1} (উত্তর): ${fcLegacy.take(48)}",
                  aiScript = fcLegacy,
                  deviceScript = fcLegacy,
                )
              )
            } else {
              enqueueUniqueTask(
                BatchClipTask(
                  questionIndex = qIdx,
                  questionText = q.question,
                  partFileTag = "5_উত্তর",
                  snippetLabel = "প্রশ্ন ${qIdx + 1} (সঠিক উত্তর): ${cleanOpt.take(48)}",
                  aiScript = cleanOpt,
                  deviceScript = cleanOpt,
                )
              )
            }
          } else {
            enqueueUniqueTask(
              BatchClipTask(
                questionIndex = -1,
                questionText = "",
                partFileTag = "shared_wrong",
                snippetLabel = "কমন কথা (একবারই): ${TtsHelper.SHARED_WRONG_ONLY_PHRASE}",
                aiScript = TtsHelper.SHARED_WRONG_ONLY_PHRASE,
                deviceScript = TtsHelper.SHARED_WRONG_ONLY_PHRASE,
                exportSubfolderName = DownloadsAudioExporter.SHARED_PHRASES_FOLDER,
                targetFileNameOverride = "shared_wrong",
              )
            )
          }
        }

        if (cleanExp.isNotBlank() && !legacyCorrectCached && !(legacyWrongCached && fcLegacyCached)) {
          val expAlreadyCoveredByLegacyWrongOnly = legacyWrongCached && !legacyCorrectCached
          if (!expAlreadyCoveredByLegacyWrongOnly || !legacyCorrectCached) {
            enqueueUniqueTask(
              BatchClipTask(
                questionIndex = qIdx,
                questionText = q.question,
                partFileTag = "6_ব্যাখ্যা",
                snippetLabel = "প্রশ্ন ${qIdx + 1} (ব্যাখ্যা): ${cleanExp.take(48)}",
                aiScript = cleanExp,
                deviceScript = cleanExp,
              )
            )
          }
        }
      }

      if (contentScope.includesFlashcard) {
        val fcQAi = ttsHelper.buildFlashcardQuestionScript(q)
        val fcQDev = ttsHelper.buildFlashcardQuestionDeviceScript(q)
        if (fcQAi.isNotBlank() || fcQDev.isNotBlank()) {
          enqueueUniqueTask(
            BatchClipTask(
              questionIndex = qIdx,
              questionText = q.question,
              partFileTag = "4_ফ্ল্যাশ_প্রশ্ন",
              snippetLabel = "ফ্ল্যাশকার্ড ${qIdx + 1} (প্রশ্ন): ${cleanQuestionPreview.take(48)}",
              aiScript = fcQAi.ifBlank { fcQDev },
              deviceScript = fcQDev.ifBlank { fcQAi },
            )
          )
        }
        if (fcLegacy.isNotBlank()) {
          if (fcLegacyCached) {
            enqueueUniqueTask(
              BatchClipTask(
                questionIndex = qIdx,
                questionText = q.question,
                partFileTag = "5_ফ্ল্যাশ_উত্তর",
                snippetLabel = "ফ্ল্যাশকার্ড ${qIdx + 1} (উত্তর): ${fcLegacy.take(48)}",
                aiScript = fcLegacy,
                deviceScript = fcLegacy,
              )
            )
          } else {
            if (cleanOpt.isNotBlank()) {
              enqueueUniqueTask(
                BatchClipTask(
                  questionIndex = qIdx,
                  questionText = q.question,
                  partFileTag = "5_উত্তর",
                  snippetLabel = "ফ্ল্যাশকার্ড ${qIdx + 1} (উত্তর): ${cleanOpt.take(48)}",
                  aiScript = cleanOpt,
                  deviceScript = cleanOpt,
                )
              )
            }
            if (cleanExp.isNotBlank()) {
              enqueueUniqueTask(
                BatchClipTask(
                  questionIndex = qIdx,
                  questionText = q.question,
                  partFileTag = "6_ব্যাখ্যা",
                  snippetLabel = "ফ্ল্যাশকার্ড ${qIdx + 1} (ব্যাখ্যা): ${cleanExp.take(48)}",
                  aiScript = cleanExp,
                  deviceScript = cleanExp,
                )
              )
            }
          }
        }
      }
    }

    val existingExportedByFolder = mutableMapOf<String, MutableSet<String>>()
    fun existingFilesForFolder(folder: String): MutableSet<String> {
      return existingExportedByFolder.getOrPut(folder) {
        DownloadsAudioExporter.listExistingExportedFileNames(
          context = context,
          subfolderName = folder,
          persistedAudioFolderUri = persistedAudioFolderUri,
        ).toMutableSet()
      }
    }
    val manifestEntriesByFolder = linkedMapOf<String, MutableList<AudioIndexEntry>>()
    val lastFlushedSizesByFolder = mutableMapOf<String, Int>()
    var lastUiEmitAt = 0L

    _state.value =
      BatchDownloadState(
        isRunning = true,
        targetTitle = target.title,
        outputFolderDisplay = displayFolder,
        totalCount = tasks.size,
        activeKeyLabel =
          if (mode != BatchVoiceMode.NATURAL_HD) currentKey?.label.orEmpty() else "",
      )

    try {
      for ((index, task) in tasks.withIndex()) {
        currentCoroutineContext().ensureActive()
        _state.value =
          _state.value.copy(
            currentQuestionSnippet = task.snippetLabel,
            activeKeyLabel =
              if (mode != BatchVoiceMode.NATURAL_HD) currentKey?.label.orEmpty() else "",
          )

        val aiScript = task.aiScript
        var resolvedFile: File? = null
        var resolvedFromCache = false

        when (mode) {
          BatchVoiceMode.NATURAL_HD -> {
            val cachedDevice =
              aiEngine.findCachedDeviceTtsFile(aiScript)
                ?: aiEngine.findCachedExternalSyncAudioFile(aiScript, listOf("wav", "mp3", "ogg", "m4a"))
            if (cachedDevice != null) {
              resolvedFile = cachedDevice
              resolvedFromCache = true
              cachedCount++
            } else {
              val synthesized =
                ttsHelper.synthesizeScriptToCacheWithDeviceTts(
                  aiScript = aiScript,
                  deviceScript = task.deviceScript,
                )
              if (synthesized != null) {
                resolvedFile = synthesized
                hdCount++
              } else {
                failedCount++
              }
            }
          }

          BatchVoiceMode.GEMINI_HUMAN_AI,
          BatchVoiceMode.ELEVEN_LABS_AI -> {
            val isElevenLabs = mode == BatchVoiceMode.ELEVEN_LABS_AI
            val cachedApiAudio =
              if (isElevenLabs) {
                aiEngine.findCachedElevenLabsAudioFile(aiScript, elevenLabsVoiceId, elevenLabsModelId)
              } else {
                aiEngine.findCachedGeminiAudioFile(aiScript, voiceName)
                  ?: aiEngine.findCachedExternalSyncAudioFile(aiScript, listOf("wav"))
              }
            if (cachedApiAudio != null) {
              resolvedFile = cachedApiAudio
              resolvedFromCache = true
              cachedCount++
            } else {
              if (madeLiveApiCallThisRun) {
                runCountdown(safeInterval) { sec ->
                  if (isElevenLabs) {
                    "ElevenLabs বিরতি: $sec সেকেন্ড পর অটোমেটিক পরের অডিও ডাউনলোড হবে..."
                  } else {
                    "গুগল ব্লক এড়াতে বিরতি: $sec সেকেন্ড পর অটোমেটিক পরের অডিও ডাউনলোড হবে..."
                  }
                }
              }

              var questionDone = false
              var retriedAfterCooldownForCurrentKey = false

              while (!questionDone) {
                currentCoroutineContext().ensureActive()
                val active = currentKey
                if (active == null) {
                  _state.value =
                    _state.value.copy(
                      isRunning = false,
                      isFinished = true,
                      needsApiKey = true,
                      waitSecondsRemaining = 0,
                      waitReason = null,
                      currentQuestionSnippet = "",
                      processedCount = index,
                      exportedCount = exportedCount,
                      aiGeneratedCount = aiCount,
                      elevenLabsGeneratedCount = elCount,
                      hdGeneratedCount = hdCount,
                      cachedReusedCount = cachedCount,
                      failedCount = failedCount,
                      engineNote =
                        if (isElevenLabs) {
                          "সব ElevenLabs API Key-এর ক্রেডিট শেষ! নিচে নতুন আরেকটি ElevenLabs Key যোগ বা সিলেক্ট করে Start চাপুন — বাকি ${tasks.size - index}টি অডিও এখান থেকেই ডাউনলোড হবে।"
                        } else {
                          "সব API Key-এর কোটা পূর্ণ হয়েছে! নিচে নতুন আরেকটি Gemini API Key যোগ বা সিলেক্ট করে Start চাপুন — বাকি ${tasks.size - index}টি অডিও এখান থেকেই ডাউনলোড হবে।"
                        },
                    )
                  return@withContext
                }

                _state.value = _state.value.copy(activeKeyLabel = active.label)
                madeLiveApiCallThisRun = true

                val outcome =
                  if (isElevenLabs) {
                    aiEngine.synthesizeWithElevenLabs(
                      text = aiScript,
                      voiceId = elevenLabsVoiceId,
                      modelId = elevenLabsModelId,
                      apiKey = active.key,
                    )
                  } else {
                    aiEngine.synthesizeWithUserApiKey(
                      text = aiScript,
                      voiceName = voiceName,
                      apiKey = active.key,
                    )
                  }

                when (outcome) {
                  is ApiKeySynthesisOutcome.Success -> {
                    resolvedFile = outcome.audioFile
                    if (isElevenLabs) elCount++ else aiCount++
                    questionDone = true
                  }

                  is ApiKeySynthesisOutcome.InvalidKey -> {
                    exhaustedKeyIds += active.id
                    val nextKey =
                      if (autoRotateForMode) activeKeysList.firstOrNull { it.id !in exhaustedKeyIds }
                      else null
                    if (nextKey != null) {
                      currentKey = nextKey
                      rotateCallback(nextKey.id)
                      statusNote =
                        "'${active.label}' কাজ করছে না (${outcome.message}) — অটোমেটিক '${nextKey.label}' চালু করা হয়েছে।"
                      _state.value =
                        _state.value.copy(
                          activeKeyLabel = nextKey.label,
                          engineNote = statusNote,
                        )
                    } else {
                      _state.value =
                        _state.value.copy(
                          isRunning = false,
                          isFinished = true,
                          needsApiKey = true,
                          waitSecondsRemaining = 0,
                          waitReason = null,
                          currentQuestionSnippet = "",
                          processedCount = index,
                          exportedCount = exportedCount,
                          aiGeneratedCount = aiCount,
                          elevenLabsGeneratedCount = elCount,
                          hdGeneratedCount = hdCount,
                          cachedReusedCount = cachedCount,
                          failedCount = failedCount,
                          engineNote =
                            "'${active.label}': ${outcome.message} (আগের ${exportedCount}টি অডিও নিরাপদ আছে)",
                        )
                      return@withContext
                    }
                  }

                  is ApiKeySynthesisOutcome.RateLimited -> {
                    val anotherKey =
                      if (autoRotateForMode) {
                        activeKeysList.firstOrNull { it.id !in exhaustedKeyIds && it.id != active.id }
                      } else null

                    if (anotherKey != null) {
                      exhaustedKeyIds += active.id
                      currentKey = anotherKey
                      retriedAfterCooldownForCurrentKey = false
                      rotateCallback(anotherKey.id)
                      statusNote =
                        "'${active.label}'-এর কোটা/ক্রেডিট শেষ হওয়ায় অটোমেটিক '${anotherKey.label}' ব্যবহার করা হচ্ছে।"
                      _state.value =
                        _state.value.copy(
                          activeKeyLabel = anotherKey.label,
                          engineNote = statusNote,
                        )
                    } else if (!outcome.isHardZero && !retriedAfterCooldownForCurrentKey) {
                      retriedAfterCooldownForCurrentKey = true
                      val cooldownSecs =
                        (outcome.retryAfterSeconds
                            ?: maxOf(safeInterval, if (isElevenLabs) 12 else 35))
                          .coerceIn(5, 75)
                      runCountdown(cooldownSecs) { sec ->
                        "রেট-লিমিট বিরতি (${active.label}): $sec সেকেন্ড পর অটোমেটিক আবার ডাউনলোড শুরু হবে..."
                      }
                    } else {
                      exhaustedKeyIds += active.id
                      val fallbackKey =
                        if (autoRotateForMode) activeKeysList.firstOrNull { it.id !in exhaustedKeyIds }
                        else null
                      if (fallbackKey != null) {
                        currentKey = fallbackKey
                        retriedAfterCooldownForCurrentKey = false
                        rotateCallback(fallbackKey.id)
                        statusNote =
                          "'${active.label}'-এর কোটা শেষ — অটোমেটিক '${fallbackKey.label}' চালু করা হয়েছে।"
                      } else {
                        _state.value =
                          _state.value.copy(
                            isRunning = false,
                            isFinished = true,
                            needsApiKey = true,
                            waitSecondsRemaining = 0,
                            waitReason = null,
                            currentQuestionSnippet = "",
                            processedCount = index,
                            exportedCount = exportedCount,
                            aiGeneratedCount = aiCount,
                            elevenLabsGeneratedCount = elCount,
                            hdGeneratedCount = hdCount,
                            cachedReusedCount = cachedCount,
                            failedCount = failedCount,
                            engineNote =
                              "'${active.label}'-এর কোটা/ক্রেডিট শেষ (${outcome.message})! নিচে আরেকটি API Key যোগ বা সিলেক্ট করে Start চাপুন — বাকি ${tasks.size - index}টি অডিও এখান থেকেই সম্পন্ন হবে।",
                          )
                        return@withContext
                      }
                    }
                  }

                  is ApiKeySynthesisOutcome.Error -> {
                    val isIpOrTierBlock =
                      outcome.message.contains("unusual activity", ignoreCase = true) ||
                        outcome.message.contains("Free Tier", ignoreCase = true)
                    if (isIpOrTierBlock) {
                      _state.value =
                        _state.value.copy(
                          isRunning = false,
                          isFinished = true,
                          needsApiKey = false,
                          waitSecondsRemaining = 0,
                          waitReason = null,
                          currentQuestionSnippet = "",
                          processedCount = index,
                          exportedCount = exportedCount,
                          aiGeneratedCount = aiCount,
                          elevenLabsGeneratedCount = elCount,
                          hdGeneratedCount = hdCount,
                          cachedReusedCount = cachedCount,
                          failedCount = failedCount,
                          engineNote = "${outcome.message} (আগের ${exportedCount}টি অডিও নিরাপদ আছে)",
                        )
                      return@withContext
                    }
                    failedCount++
                    statusNote = outcome.message
                    questionDone = true
                  }
                }
              }
            }
          }
        }

        if (resolvedFile != null) {
          val destFolder = task.exportSubfolderName
          val ext = resolvedFile.extension.lowercase().ifBlank { "mp3" }
          val fileName =
            if (task.targetFileNameOverride != null) {
              DownloadsAudioExporter.buildSharedClipFileName(task.targetFileNameOverride, ext)
            } else {
              DownloadsAudioExporter.buildClipFileName(
                indexZeroBased = task.questionIndex,
                questionText = task.questionText,
                extension = ext,
                partLabel = task.partFileTag,
              )
            }
          val folderExisting = existingFilesForFolder(destFolder)
          val alreadyInDest = resolvedFromCache && fileName in folderExisting
          val exported =
            if (alreadyInDest) {
              true
            } else {
              DownloadsAudioExporter.exportToDownloadsFolder(
                context = context,
                sourceFile = resolvedFile,
                subfolderName = destFolder,
                targetFileName = fileName,
                persistedAudioFolderUri = persistedAudioFolderUri,
              ).also { ok ->
                if (ok) folderExisting += fileName
              }
            }
          if (exported) {
            exportedCount++
            val textHash = aiEngine.computeTextHash(aiScript)
            val cacheTag =
              resolvedFile.nameWithoutExtension
                .substringAfter("${textHash}_", "")
                .ifBlank {
                  if (resolvedFile.extension.equals("mp3", ignoreCase = true)) "el_extsync" else "extsync"
                }
            val folderManifest = manifestEntriesByFolder.getOrPut(destFolder) { mutableListOf() }
            folderManifest +=
              AudioIndexEntry(
                fileName = fileName,
                textHash = textHash,
                cacheTag = cacheTag,
                ext = resolvedFile.extension.lowercase().ifBlank { "mp3" },
              )
            val prevFlushed = lastFlushedSizesByFolder[destFolder] ?: 0
            if (!alreadyInDest && folderManifest.size - prevFlushed >= 25) {
              lastFlushedSizesByFolder[destFolder] = folderManifest.size
              DownloadsAudioExporter.exportManifestIndex(
                context = context,
                subfolderName = destFolder,
                newEntries = folderManifest.toList(),
                persistedAudioFolderUri = persistedAudioFolderUri,
              )
            }
          }
        }

        val now = System.currentTimeMillis()
        if (!resolvedFromCache || index == tasks.lastIndex || now - lastUiEmitAt >= 60L) {
          lastUiEmitAt = now
          _state.value =
            _state.value.copy(
              processedCount = index + 1,
              exportedCount = exportedCount,
              aiGeneratedCount = aiCount,
              elevenLabsGeneratedCount = elCount,
              hdGeneratedCount = hdCount,
              cachedReusedCount = cachedCount,
              failedCount = failedCount,
              engineNote = statusNote,
            )
        }
      }

      _state.value =
        _state.value.copy(
          isRunning = false,
          isFinished = true,
          waitSecondsRemaining = 0,
          waitReason = null,
          currentQuestionSnippet = "",
        )
    } catch (e: CancellationException) {
      _state.value =
        _state.value.copy(
          isRunning = false,
          isFinished = true,
          wasCancelled = true,
          waitSecondsRemaining = 0,
          waitReason = null,
          currentQuestionSnippet = "",
        )
      throw e
    } finally {
      manifestEntriesByFolder.forEach { (destFolder, folderManifest) ->
        val prevFlushed = lastFlushedSizesByFolder[destFolder] ?: 0
        if (folderManifest.isNotEmpty() && folderManifest.size > prevFlushed) {
          DownloadsAudioExporter.exportManifestIndex(
            context = context,
            subfolderName = destFolder,
            newEntries = folderManifest.toList(),
            persistedAudioFolderUri = persistedAudioFolderUri,
          )
        }
      }
    }
  }

  private suspend fun runCountdown(seconds: Int, messageBuilder: (Int) -> String) {
    for (sec in seconds downTo 1) {
      currentCoroutineContext().ensureActive()
      _state.value =
        _state.value.copy(
          waitSecondsRemaining = sec,
          waitReason = messageBuilder(sec),
        )
      delay(1_000L)
    }
    _state.value =
      _state.value.copy(
        waitSecondsRemaining = 0,
        waitReason = null,
      )
  }
}
