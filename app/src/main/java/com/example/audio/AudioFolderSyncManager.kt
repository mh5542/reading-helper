package com.example.audio

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.ai.AiVoiceEngine
import com.example.data.model.McqQuestion
import com.example.drive.PublicDriveFolderClient
import com.example.drive.PublicDriveWalkResult
import com.example.tts.TtsHelper
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioSyncResult(
  val discoveredFilesCount: Int = 0,
  val matchedCount: Int = 0,
  val newlyImportedCount: Int = 0,
  val folderLinked: Boolean = false,
  val linkedFolderLabel: String = "",
  val hasStalePermission: Boolean = false,
  val driveLinked: Boolean = false,
  val driveFolderLabel: String = "",
  val driveError: String? = null,
)

class AudioFolderSyncManager(
  private val context: Context,
  private val aiVoiceEngine: AiVoiceEngine,
  private val ttsHelper: TtsHelper,
  private val driveClient: PublicDriveFolderClient = PublicDriveFolderClient(),
) {
  private enum class ClipPart {
    QUESTION,
    CORRECT,
    WRONG,
    FLASHCARD_QUESTION,
    FLASHCARD_ANSWER,
    OPTION_ANSWER,
    EXPLANATION,
  }

  private sealed interface ParsedFilePattern {
    data class RawCache(val hash: String, val tag: String, val ext: String) : ParsedFilePattern

    data class SharedPhrase(val phrase: String, val ext: String) : ParsedFilePattern

    data class QuestionClip(
      val indexOneBased: Int,
      val part: ClipPart,
      val snippet: String,
      val ext: String,
    ) : ParsedFilePattern
  }

  private data class QuestionHashes(
    val question: McqQuestion,
    val snippet: String,
    val qHash: String,
    val cHash: String,
    val wHash: String,
    val fcQHash: String,
    val fcAHash: String,
    val optHash: String,
    val expHash: String,
    val folderHints: Set<String>,
  )

  private data class DiscoveredAudio(
    val fileName: String,
    val subfolderName: String,
    val ext: String,
    val openStream: () -> InputStream?,
  )

  companion object {
    private val SUPPORTED_AUDIO_EXTS = setOf("mp3", "wav", "ogg", "m4a")
    private val RAW_CACHE_REGEX = Regex("^([0-9a-f]{12,24})_([a-z0-9_]+)$", RegexOption.IGNORE_CASE)
    private val SHARED_CORRECT_REGEX = Regex("^shared_correct$", RegexOption.IGNORE_CASE)
    private val SHARED_WRONG_PREFIX_REGEX = Regex("^shared_wrong_prefix$", RegexOption.IGNORE_CASE)
    private val SHARED_WRONG_ONLY_REGEX = Regex("^shared_wrong$", RegexOption.IGNORE_CASE)
    private val Q_PART1_FALLBACK = Regex("^question_(\\d+)_1_প্রশ্ন$", RegexOption.IGNORE_CASE)
    private val Q_PART1_MAIN = Regex("^(\\d+)_1_প্রশ্ন(?:_(.+))?$")
    private val Q_PART2_FALLBACK = Regex("^question_(\\d+)_2_সঠিক$", RegexOption.IGNORE_CASE)
    private val Q_PART2_MAIN = Regex("^(\\d+)_2_সঠিক(?:_(.+))?$")
    private val Q_PART3_FALLBACK = Regex("^question_(\\d+)_3_ভুল$", RegexOption.IGNORE_CASE)
    private val Q_PART3_MAIN = Regex("^(\\d+)_3_ভুল(?:_(.+))?$")
    private val Q_PART4_FALLBACK = Regex("^question_(\\d+)_4_ফ্ল্যাশ_প্রশ্ন$", RegexOption.IGNORE_CASE)
    private val Q_PART4_MAIN = Regex("^(\\d+)_4_ফ্ল্যাশ_প্রশ্ন(?:_(.+))?$")
    private val Q_PART5_FALLBACK = Regex("^question_(\\d+)_5_ফ্ল্যাশ_উত্তর$", RegexOption.IGNORE_CASE)
    private val Q_PART5_MAIN = Regex("^(\\d+)_5_ফ্ল্যাশ_উত্তর(?:_(.+))?$")
    private val Q_PART5_OPT_FALLBACK = Regex("^question_(\\d+)_5_উত্তর$", RegexOption.IGNORE_CASE)
    private val Q_PART5_OPT_MAIN = Regex("^(\\d+)_5_উত্তর(?:_(.+))?$")
    private val Q_PART6_EXP_FALLBACK = Regex("^question_(\\d+)_6_ব্যাখ্যা$", RegexOption.IGNORE_CASE)
    private val Q_PART6_EXP_MAIN = Regex("^(\\d+)_6_ব্যাখ্যা(?:_(.+))?$")
    private val Q_LEGACY_FALLBACK = Regex("^question_(\\d+)$", RegexOption.IGNORE_CASE)
    private val Q_LEGACY_MAIN = Regex("^(\\d+)_(.+)$")
  }

  suspend fun syncAudioFolders(
    questions: List<McqQuestion>,
    externalTarget: BatchAudioTarget?,
    persistedAudioFolderUri: String,
    persistedSourceFolderUri: String = "",
    persistedDriveAudioUrl: String = "",
    persistedDriveSourceUrl: String = "",
    preWalkedDriveResult: PublicDriveWalkResult? = null,
    onProgress: (completed: Int, total: Int, currentFileName: String) -> Unit = { _, _, _ -> },
  ): AudioSyncResult =
    withContext(Dispatchers.IO) {
      val combinedQuestions =
        buildList {
          val seenKeys = HashSet<String>()
          for (q in questions) {
            if (seenKeys.add(q.uniqueKey)) add(q)
          }
          if (externalTarget != null) {
            for (q in externalTarget.questions) {
              if (seenKeys.add(q.uniqueKey)) add(q)
            }
          }
        }

      val questionEntries = buildQuestionHashIndex(combinedQuestions)
      val bySnippet = questionEntries.groupBy { it.snippet.trim('_') }
      val byFolderHint =
        buildMap<String, MutableList<QuestionHashes>> {
          for (entry in questionEntries) {
            for (hint in entry.folderHints) {
              getOrPut(hint) { mutableListOf() }.add(entry)
            }
          }
        }

      val discoveredAudios = mutableListOf<DiscoveredAudio>()
      val manifestByKey = linkedMapOf<String, AudioIndexEntry>()
      val manifestByFileName = linkedMapOf<String, AudioIndexEntry>()

      var folderLinked = false
      var linkedFolderLabel = ""
      var hasStalePermission = false
      var driveLinked = false
      var driveFolderLabel = ""
      var driveError: String? = null

      // 1. Persisted SAF Audio Folder (survives uninstall+reinstall once re-picked via OpenDocumentTree)
      if (persistedAudioFolderUri.isNotBlank()) {
        val safUri = runCatching { Uri.parse(persistedAudioFolderUri) }.getOrNull()
        if (safUri != null) {
          val safScan = scanSafTree(safUri)
          if (safScan.accessible) {
            folderLinked = true
            linkedFolderLabel = safScan.rootLabel.ifBlank { DownloadsAudioExporter.ROOT_FOLDER }
            safScan.manifestEntries.forEach { (key, entry) ->
              manifestByKey[key] = entry
              manifestByFileName[entry.fileName] = entry
            }
            discoveredAudios += safScan.audios
          } else {
            hasStalePermission = true
          }
        }
      }

      // 2. Persisted Source Folder (read-only bonus scan if user also placed audio files inside JSON folder)
      if (persistedSourceFolderUri.isNotBlank() && persistedSourceFolderUri != persistedAudioFolderUri) {
        val srcUri = runCatching { Uri.parse(persistedSourceFolderUri) }.getOrNull()
        if (srcUri != null) {
          val srcScan = scanSafTree(srcUri)
          if (srcScan.accessible) {
            srcScan.manifestEntries.forEach { (key, entry) ->
              manifestByKey.putIfAbsent(key, entry)
              manifestByFileName.putIfAbsent(entry.fileName, entry)
            }
            discoveredAudios += srcScan.audios
          }
        }
      }

      // 3. Pre-walked Public Google Drive Result (reused from online JSON+Audio sync)
      val preWalkedId = preWalkedDriveResult?.rootFolderId
      if (preWalkedDriveResult != null) {
        driveLinked = true
        driveFolderLabel =
          preWalkedDriveResult.rootTitle.ifBlank { preWalkedDriveResult.rootFolderId }
        collectDriveWalkAudio(
          walk = preWalkedDriveResult,
          manifestsByKey = manifestByKey,
          manifestsByFileName = manifestByFileName,
          outAudios = discoveredAudios,
        )
      }

      // 4. Public Google Drive Audio Folder (zero API key)
      val driveAudioId = PublicDriveFolderClient.extractFolderId(persistedDriveAudioUrl)
      if (persistedDriveAudioUrl.isNotBlank() && (preWalkedId == null || driveAudioId != preWalkedId)) {
        runCatching {
          scanPublicDriveFolder(
            urlOrId = persistedDriveAudioUrl,
            manifestsByKey = manifestByKey,
            manifestsByFileName = manifestByFileName,
            outAudios = discoveredAudios,
          )
        }.onSuccess { label ->
          driveLinked = true
          driveFolderLabel = label
        }.onFailure { err ->
          driveError = err.message ?: "গুগল ড্রাইভ ফোল্ডার পড়া যায়নি।"
        }
      }

      // 5. Bonus scan of Public Google Drive Source Folder if user put audio alongside JSON there
      val driveSourceId = PublicDriveFolderClient.extractFolderId(persistedDriveSourceUrl)
      if (
        persistedDriveSourceUrl.isNotBlank() &&
          (driveSourceId == null || (driveSourceId != driveAudioId && driveSourceId != preWalkedId))
      ) {
        runCatching {
          scanPublicDriveFolder(
            urlOrId = persistedDriveSourceUrl,
            manifestsByKey = manifestByKey,
            manifestsByFileName = manifestByFileName,
            outAudios = discoveredAudios,
          )
        }
      }

      // 5. Accessible MediaStore.Downloads entries (same install / pre-Q / preserved entries)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        scanMediaStoreDownloads(manifestByKey, manifestByFileName, discoveredAudios)
      }

      // 6. Legacy external Downloads directory on pre-Q
      scanLegacyExternalDownloads(manifestByKey, manifestByFileName, discoveredAudios)

      val resolvedItems = mutableListOf<Pair<DiscoveredAudio, Triple<String, String, String>>>()
      val processedPaths = HashSet<String>()

      for (audio in discoveredAudios) {
        val dedupeKey = "${audio.subfolderName.lowercase()}/${audio.fileName.lowercase()}"
        if (!processedPaths.add(dedupeKey)) continue

        val manifestMatch =
          manifestByKey["${audio.subfolderName}/${audio.fileName}"]
            ?: manifestByFileName[audio.fileName]

        val resolvedTarget: Triple<String, String, String>? =
          if (manifestMatch != null) {
            Triple(manifestMatch.textHash, manifestMatch.cacheTag, audio.ext)
          } else {
            resolveWithoutManifest(
              audio = audio,
              bySnippet = bySnippet,
              byFolderHint = byFolderHint,
              allEntries = questionEntries,
            )
          }

        if (resolvedTarget != null) {
          resolvedItems += audio to resolvedTarget
        }
      }

      val matchedCount = resolvedItems.size
      var newlyImportedCount = 0
      if (matchedCount > 0) {
        onProgress(0, matchedCount, resolvedItems.first().first.fileName)
      }
      resolvedItems.forEachIndexed { idx, (audio, resolvedTarget) ->
        onProgress(idx, matchedCount, audio.fileName)
        val (textHash, cacheTag, ext) = resolvedTarget
        val imported =
          aiVoiceEngine.importExternalAudioToCache(
            textHash = textHash,
            cacheTag = cacheTag,
            ext = ext,
            refreshStatsNow = false,
            openInputStream = audio.openStream,
          )
        if (imported) {
          newlyImportedCount++
        }
        onProgress(idx + 1, matchedCount, audio.fileName)
      }

      if (newlyImportedCount > 0 || matchedCount > 0) {
        aiVoiceEngine.refreshCacheStats()
      }

      AudioSyncResult(
        discoveredFilesCount = discoveredAudios.size,
        matchedCount = matchedCount,
        newlyImportedCount = newlyImportedCount,
        folderLinked = folderLinked,
        linkedFolderLabel = linkedFolderLabel,
        hasStalePermission = hasStalePermission,
        driveLinked = driveLinked,
        driveFolderLabel = driveFolderLabel,
        driveError = driveError,
      )
    }

  suspend fun computeQuestionSyncedCounts(
    questions: List<McqQuestion>,
    cachedHashes: Set<String>,
  ): Map<Long, Int> =
    withContext(Dispatchers.Default) {
      if (questions.isEmpty() || cachedHashes.isEmpty()) return@withContext emptyMap()
      val sharedCorrectHash = aiVoiceEngine.computeTextHash(TtsHelper.SHARED_CORRECT_PHRASE)
      val sharedWrongPrefixHash = aiVoiceEngine.computeTextHash(TtsHelper.SHARED_WRONG_PREFIX_PHRASE)
      val sharedWrongOnlyHash = aiVoiceEngine.computeTextHash(TtsHelper.SHARED_WRONG_ONLY_PHRASE)
      val sharedCorrectReady = sharedCorrectHash in cachedHashes
      val sharedWrongPrefixReady = sharedWrongPrefixHash in cachedHashes
      val sharedWrongOnlyReady = sharedWrongOnlyHash in cachedHashes

      val result = HashMap<Long, Int>(questions.size)
      for (q in questions) {
        val qHash = aiVoiceEngine.computeTextHash(ttsHelper.buildQuestionAiScript(q))
        val correctOpt = q.options.getOrElse(q.answerIndex) { "" }
        val cHash =
          aiVoiceEngine.computeTextHash(
            ttsHelper.buildFeedbackSpeechText(true, correctOpt, q.explanation)
          )
        val wHash =
          aiVoiceEngine.computeTextHash(
            ttsHelper.buildFeedbackSpeechText(false, correctOpt, q.explanation)
          )
        val optScript = ttsHelper.buildCleanOptionScript(correctOpt)
        val expScript = ttsHelper.buildCleanExplanationScript(q.explanation)
        val optHash = if (optScript.isNotBlank()) aiVoiceEngine.computeTextHash(optScript) else ""
        val expReady = expScript.isBlank() || aiVoiceEngine.computeTextHash(expScript) in cachedHashes
        val fcA = ttsHelper.buildFlashcardAnswerScript(q)
        val fcAHash = if (fcA.isNotBlank()) aiVoiceEngine.computeTextHash(fcA) else ""

        val qReady = qHash in cachedHashes
        val cReady = (cHash in cachedHashes) || (sharedCorrectReady && expReady)
        val wReady =
          (wHash in cachedHashes) ||
            if (optHash.isBlank()) {
              sharedWrongOnlyReady && expReady
            } else {
              sharedWrongPrefixReady &&
                ((optHash in cachedHashes && expReady) ||
                  (fcAHash.isNotBlank() && fcAHash in cachedHashes))
            }

        var count = 0
        if (qReady) count++
        if (cReady) count++
        if (wReady) count++
        if (count > 0) {
          result[q.id] = count
        }
      }
      result
    }

  suspend fun computeFlashcardSyncedCounts(
    questions: List<McqQuestion>,
    cachedHashes: Set<String>,
  ): Map<Long, Int> =
    withContext(Dispatchers.Default) {
      if (questions.isEmpty() || cachedHashes.isEmpty()) return@withContext emptyMap()
      val result = HashMap<Long, Int>(questions.size)
      for (q in questions) {
        val fcQ = ttsHelper.buildFlashcardQuestionScript(q)
        val fcA = ttsHelper.buildFlashcardAnswerScript(q)
        val optScript = ttsHelper.buildCleanOptionScript(q.options.getOrElse(q.answerIndex) { "" })
        val expScript = ttsHelper.buildCleanExplanationScript(q.explanation)
        val optReady = optScript.isBlank() || aiVoiceEngine.computeTextHash(optScript) in cachedHashes
        val expReady = expScript.isBlank() || aiVoiceEngine.computeTextHash(expScript) in cachedHashes

        var count = 0
        if (fcQ.isNotBlank() && aiVoiceEngine.computeTextHash(fcQ) in cachedHashes) count++
        if (
          fcA.isNotBlank() &&
            ((aiVoiceEngine.computeTextHash(fcA) in cachedHashes) || (optReady && expReady))
        ) {
          count++
        }
        if (count > 0) {
          result[q.id] = count
        }
      }
      result
    }

  private fun buildQuestionHashIndex(questions: List<McqQuestion>): List<QuestionHashes> {
    return questions.map { q ->
      val qScript = ttsHelper.buildQuestionAiScript(q)
      val correctOpt = q.options.getOrElse(q.answerIndex) { "" }
      val cScript = ttsHelper.buildFeedbackSpeechText(true, correctOpt, q.explanation)
      val wScript = ttsHelper.buildFeedbackSpeechText(false, correctOpt, q.explanation)
      val fcQScript = ttsHelper.buildFlashcardQuestionScript(q)
      val fcAScript = ttsHelper.buildFlashcardAnswerScript(q)
      val optScript = ttsHelper.buildCleanOptionScript(correctOpt)
      val expScript = ttsHelper.buildCleanExplanationScript(q.explanation)
      val hints =
        buildSet {
          add(DownloadsAudioExporter.sanitizeName("All Library Questions"))
          if (q.path.isNotEmpty()) {
            add(DownloadsAudioExporter.sanitizeName(q.path.joinToString(" - ")))
            add(DownloadsAudioExporter.sanitizeName(q.path.last()))
            add(DownloadsAudioExporter.sanitizeName(q.path.first()))
          }
          if (q.subject.isNotBlank()) {
            add(DownloadsAudioExporter.sanitizeName(q.subject))
          }
          if (q.topic.isNotBlank()) {
            add(DownloadsAudioExporter.sanitizeName(q.topic))
          }
        }
      QuestionHashes(
        question = q,
        snippet = DownloadsAudioExporter.extractSnippet(q.question),
        qHash = aiVoiceEngine.computeTextHash(qScript),
        cHash = aiVoiceEngine.computeTextHash(cScript),
        wHash = aiVoiceEngine.computeTextHash(wScript),
        fcQHash = if (fcQScript.isNotBlank()) aiVoiceEngine.computeTextHash(fcQScript) else "",
        fcAHash = if (fcAScript.isNotBlank()) aiVoiceEngine.computeTextHash(fcAScript) else "",
        optHash = if (optScript.isNotBlank()) aiVoiceEngine.computeTextHash(optScript) else "",
        expHash = if (expScript.isNotBlank()) aiVoiceEngine.computeTextHash(expScript) else "",
        folderHints = hints,
      )
    }
  }

  private fun resolveWithoutManifest(
    audio: DiscoveredAudio,
    bySnippet: Map<String, List<QuestionHashes>>,
    byFolderHint: Map<String, List<QuestionHashes>>,
    allEntries: List<QuestionHashes>,
  ): Triple<String, String, String>? {
    val parsed = parseFileNamePattern(audio.fileName) ?: return null
    return when (parsed) {
      is ParsedFilePattern.RawCache -> Triple(parsed.hash, parsed.tag, parsed.ext)
      is ParsedFilePattern.SharedPhrase -> {
        val tag = if (parsed.ext == "mp3") "el_extsync" else "extsync"
        Triple(aiVoiceEngine.computeTextHash(parsed.phrase), tag, parsed.ext)
      }
      is ParsedFilePattern.QuestionClip -> {
        val cleanSnippet = parsed.snippet.trim('_')
        val candidates =
          if (cleanSnippet.isNotBlank()) {
            bySnippet[cleanSnippet]
              ?: allEntries.filter {
                val entryNorm = it.snippet.trim('_')
                entryNorm.isNotBlank() &&
                  (entryNorm.startsWith(cleanSnippet) || cleanSnippet.startsWith(entryNorm))
              }
          } else {
            byFolderHint[DownloadsAudioExporter.sanitizeName(audio.subfolderName)].orEmpty()
          }
        if (candidates.isEmpty()) return null

        val cleanSub = DownloadsAudioExporter.sanitizeName(audio.subfolderName)
        val folderList = byFolderHint[cleanSub].orEmpty()
        val chosen =
          if (candidates.size == 1) {
            candidates.first()
          } else {
            candidates.maxByOrNull { cand ->
              var score = 0
              if (cleanSub in cand.folderHints) score += 10
              val posInFolder = folderList.indexOfFirst { it.question.id == cand.question.id }
              if (posInFolder >= 0 && posInFolder + 1 == parsed.indexOneBased) score += 8
              score
            } ?: candidates.first()
          }

        val hash =
          when (parsed.part) {
            ClipPart.QUESTION -> chosen.qHash
            ClipPart.CORRECT -> chosen.cHash
            ClipPart.WRONG -> chosen.wHash
            ClipPart.FLASHCARD_QUESTION -> chosen.fcQHash.ifBlank { return null }
            ClipPart.FLASHCARD_ANSWER -> chosen.fcAHash.ifBlank { return null }
            ClipPart.OPTION_ANSWER -> chosen.optHash.ifBlank { return null }
            ClipPart.EXPLANATION -> chosen.expHash.ifBlank { return null }
          }
        val tag = if (parsed.ext == "mp3") "el_extsync" else "extsync"
        Triple(hash, tag, parsed.ext)
      }
    }
  }

  private fun parseFileNamePattern(fileName: String): ParsedFilePattern? {
    val dotIdx = fileName.lastIndexOf('.')
    if (dotIdx <= 0) return null
    val ext = fileName.substring(dotIdx + 1).lowercase()
    if (ext !in SUPPORTED_AUDIO_EXTS) return null

    val rawStem = fileName.substring(0, dotIdx)
    RAW_CACHE_REGEX.matchEntire(rawStem)?.let { m ->
      return ParsedFilePattern.RawCache(
        hash = m.groupValues[1].lowercase(),
        tag = m.groupValues[2].lowercase(),
        ext = ext,
      )
    }

    // Strip duplicate MediaStore copy suffix like " (1)" before parsing
    val stem = rawStem.replace(Regex("\\s*\\(\\d+\\)$"), "").trim()

    if (SHARED_CORRECT_REGEX.matches(stem)) {
      return ParsedFilePattern.SharedPhrase(TtsHelper.SHARED_CORRECT_PHRASE, ext)
    }
    if (SHARED_WRONG_PREFIX_REGEX.matches(stem)) {
      return ParsedFilePattern.SharedPhrase(TtsHelper.SHARED_WRONG_PREFIX_PHRASE, ext)
    }
    if (SHARED_WRONG_ONLY_REGEX.matches(stem)) {
      return ParsedFilePattern.SharedPhrase(TtsHelper.SHARED_WRONG_ONLY_PHRASE, ext)
    }

    Q_PART1_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.QUESTION,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART1_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.QUESTION,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_PART2_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.CORRECT,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART2_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.CORRECT,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_PART3_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.WRONG,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART3_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.WRONG,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_PART4_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.FLASHCARD_QUESTION,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART4_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.FLASHCARD_QUESTION,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_PART5_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.FLASHCARD_ANSWER,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART5_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.FLASHCARD_ANSWER,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_PART5_OPT_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.OPTION_ANSWER,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART5_OPT_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.OPTION_ANSWER,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_PART6_EXP_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.EXPLANATION,
        snippet = "",
        ext = ext,
      )
    }
    Q_PART6_EXP_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.EXPLANATION,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    Q_LEGACY_FALLBACK.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.QUESTION,
        snippet = "",
        ext = ext,
      )
    }
    Q_LEGACY_MAIN.matchEntire(stem)?.let { m ->
      return ParsedFilePattern.QuestionClip(
        indexOneBased = m.groupValues[1].toIntOrNull() ?: 1,
        part = ClipPart.QUESTION,
        snippet = m.groupValues[2],
        ext = ext,
      )
    }
    return null
  }

  private data class SafScanResult(
    val accessible: Boolean,
    val rootLabel: String,
    val manifestEntries: Map<String, AudioIndexEntry>,
    val audios: List<DiscoveredAudio>,
  )

  private fun scanSafTree(treeUri: Uri): SafScanResult {
    val resolver = context.contentResolver
    val rootDocId =
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        ?: return SafScanResult(false, "", emptyMap(), emptyList())

    val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
    val rootName = queryDocDisplayName(resolver, rootDocUri).orEmpty()

    val manifests = linkedMapOf<String, AudioIndexEntry>()
    val audios = mutableListOf<DiscoveredAudio>()

    val walkedOk =
      runCatching {
          walkSafDirectory(
            resolver = resolver,
            treeUri = treeUri,
            parentDocId = rootDocId,
            currentSubfolder = rootName.ifBlank { DownloadsAudioExporter.ROOT_FOLDER },
            depth = 0,
            manifests = manifests,
            audios = audios,
          )
          true
        }
        .getOrDefault(false)

    return SafScanResult(
      accessible = walkedOk,
      rootLabel = rootName,
      manifestEntries = manifests,
      audios = audios,
    )
  }

  private fun walkSafDirectory(
    resolver: ContentResolver,
    treeUri: Uri,
    parentDocId: String,
    currentSubfolder: String,
    depth: Int,
    manifests: MutableMap<String, AudioIndexEntry>,
    audios: MutableList<DiscoveredAudio>,
  ) {
    if (depth > 4) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
      )
    resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
      val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
      while (cursor.moveToNext()) {
        val docId = cursor.getString(idIdx) ?: continue
        val name = cursor.getString(nameIdx) ?: continue
        val mime = cursor.getString(mimeIdx) ?: ""
        if (name.startsWith(".") || name == "__MACOSX") continue

        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
          walkSafDirectory(
            resolver = resolver,
            treeUri = treeUri,
            parentDocId = docId,
            currentSubfolder = name.trim(),
            depth = depth + 1,
            manifests = manifests,
            audios = audios,
          )
        } else if (name.equals(DownloadsAudioExporter.INDEX_FILE_NAME, ignoreCase = true)) {
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          val rawJson =
            runCatching {
                resolver.openInputStream(docUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
              }
              .getOrNull()
          if (!rawJson.isNullOrBlank()) {
            DownloadsAudioExporter.parseManifestJson(rawJson).forEach { entry ->
              manifests["$currentSubfolder/${entry.fileName}"] = entry
            }
          }
        } else {
          val ext = name.substringAfterLast('.', "").lowercase()
          if (ext in SUPPORTED_AUDIO_EXTS) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            audios +=
              DiscoveredAudio(
                fileName = name,
                subfolderName = currentSubfolder,
                ext = ext,
                openStream = { runCatching { resolver.openInputStream(docUri) }.getOrNull() },
              )
          }
        }
      }
    } ?: throw IllegalStateException("Directory query returned null")
  }

  private fun scanMediaStoreDownloads(
    manifestsByKey: MutableMap<String, AudioIndexEntry>,
    manifestsByFileName: MutableMap<String, AudioIndexEntry>,
    outAudios: MutableList<DiscoveredAudio>,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val resolver = context.contentResolver
    val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
    val projection =
      arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.RELATIVE_PATH,
        MediaStore.MediaColumns.SIZE,
      )
    val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
    val args = arrayOf("%${DownloadsAudioExporter.ROOT_FOLDER}%")

    runCatching {
      resolver.query(collection, projection, selection, args, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val relCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)

        while (cursor.moveToNext()) {
          val id = cursor.getLong(idCol)
          val name = cursor.getString(nameCol) ?: continue
          val rel = cursor.getString(relCol).orEmpty()
          val size = cursor.getLong(sizeCol)
          if (size <= 44L) continue

          val subfolder =
            rel
              .trimEnd('/')
              .substringAfterLast('/', DownloadsAudioExporter.ROOT_FOLDER)
          val itemUri = ContentUris.withAppendedId(collection, id)

          if (name.equals(DownloadsAudioExporter.INDEX_FILE_NAME, ignoreCase = true)) {
            val raw =
              runCatching {
                  resolver.openInputStream(itemUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }
                .getOrNull()
            if (!raw.isNullOrBlank()) {
              DownloadsAudioExporter.parseManifestJson(raw).forEach { entry ->
                manifestsByKey["$subfolder/${entry.fileName}"] = entry
                manifestsByFileName[entry.fileName] = entry
              }
            }
          } else {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext in SUPPORTED_AUDIO_EXTS) {
              outAudios +=
                DiscoveredAudio(
                  fileName = name,
                  subfolderName = subfolder,
                  ext = ext,
                  openStream = { runCatching { resolver.openInputStream(itemUri) }.getOrNull() },
                )
            }
          }
        }
      }
    }
  }

  private fun scanLegacyExternalDownloads(
    manifestsByKey: MutableMap<String, AudioIndexEntry>,
    manifestsByFileName: MutableMap<String, AudioIndexEntry>,
    outAudios: MutableList<DiscoveredAudio>,
  ) {
    val candidates =
      listOfNotNull(
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let {
          File(it, DownloadsAudioExporter.ROOT_FOLDER)
        },
        File(File(context.filesDir, "Downloads"), DownloadsAudioExporter.ROOT_FOLDER),
      )

    for (rootDir in candidates) {
      if (!rootDir.exists() || !rootDir.isDirectory) continue
      rootDir.walkTopDown().maxDepth(4).forEach { file ->
        if (!file.isFile || file.length() <= 44L) return@forEach
        val subfolder = file.parentFile?.name ?: DownloadsAudioExporter.ROOT_FOLDER
        if (file.name.equals(DownloadsAudioExporter.INDEX_FILE_NAME, ignoreCase = true)) {
          val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
          if (!raw.isNullOrBlank()) {
            DownloadsAudioExporter.parseManifestJson(raw).forEach { entry ->
              manifestsByKey["$subfolder/${entry.fileName}"] = entry
              manifestsByFileName[entry.fileName] = entry
            }
          }
        } else {
          val ext = file.extension.lowercase()
          if (ext in SUPPORTED_AUDIO_EXTS) {
            outAudios +=
              DiscoveredAudio(
                fileName = file.name,
                subfolderName = subfolder,
                ext = ext,
                openStream = { runCatching { file.inputStream() }.getOrNull() },
              )
          }
        }
      }
    }
  }

  private fun scanPublicDriveFolder(
    urlOrId: String,
    manifestsByKey: MutableMap<String, AudioIndexEntry>,
    manifestsByFileName: MutableMap<String, AudioIndexEntry>,
    outAudios: MutableList<DiscoveredAudio>,
  ): String {
    val walk = driveClient.walkRecursive(urlOrId)
    collectDriveWalkAudio(walk, manifestsByKey, manifestsByFileName, outAudios)
    return walk.rootTitle.ifBlank { walk.rootFolderId }
  }

  private fun collectDriveWalkAudio(
    walk: PublicDriveWalkResult,
    manifestsByKey: MutableMap<String, AudioIndexEntry>,
    manifestsByFileName: MutableMap<String, AudioIndexEntry>,
    outAudios: MutableList<DiscoveredAudio>,
  ) {
    for (file in walk.files) {
      val subfolder = file.parentFolderName.ifBlank { DownloadsAudioExporter.ROOT_FOLDER }
      if (file.name.equals(DownloadsAudioExporter.INDEX_FILE_NAME, ignoreCase = true)) {
        val raw = driveClient.downloadText(file.id)
        if (!raw.isNullOrBlank()) {
          DownloadsAudioExporter.parseManifestJson(raw).forEach { entry ->
            manifestsByKey["$subfolder/${entry.fileName}"] = entry
            manifestsByFileName[entry.fileName] = entry
          }
        }
      } else {
        val ext = file.name.substringAfterLast('.', "").lowercase()
        if (ext in SUPPORTED_AUDIO_EXTS) {
          outAudios +=
            DiscoveredAudio(
              fileName = file.name,
              subfolderName = subfolder,
              ext = ext,
              openStream = { driveClient.openVerifiedAudioStream(file.id) },
            )
        }
      }
    }
  }

  private fun queryDocDisplayName(resolver: ContentResolver, docUri: Uri): String? {
    return runCatching {
      resolver.query(
        docUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull()
  }
}
