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
)

class AudioFolderSyncManager(
  private val context: Context,
  private val aiVoiceEngine: AiVoiceEngine,
  private val ttsHelper: TtsHelper,
) {
  private enum class ClipPart {
    QUESTION,
    CORRECT,
    WRONG,
  }

  private sealed interface ParsedFilePattern {
    data class RawCache(val hash: String, val tag: String, val ext: String) : ParsedFilePattern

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
    private val Q_PART1_FALLBACK = Regex("^question_(\\d+)_1_প্রশ্ন$", RegexOption.IGNORE_CASE)
    private val Q_PART1_MAIN = Regex("^(\\d+)_1_প্রশ্ন(?:_(.+))?$")
    private val Q_PART2_FALLBACK = Regex("^question_(\\d+)_2_সঠিক$", RegexOption.IGNORE_CASE)
    private val Q_PART2_MAIN = Regex("^(\\d+)_2_সঠিক(?:_(.+))?$")
    private val Q_PART3_FALLBACK = Regex("^question_(\\d+)_3_ভুল$", RegexOption.IGNORE_CASE)
    private val Q_PART3_MAIN = Regex("^(\\d+)_3_ভুল(?:_(.+))?$")
    private val Q_LEGACY_FALLBACK = Regex("^question_(\\d+)$", RegexOption.IGNORE_CASE)
    private val Q_LEGACY_MAIN = Regex("^(\\d+)_(.+)$")
  }

  suspend fun syncAudioFolders(
    questions: List<McqQuestion>,
    externalTarget: BatchAudioTarget?,
    persistedAudioFolderUri: String,
    persistedSourceFolderUri: String = "",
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

      // 3. Accessible MediaStore.Downloads entries (same install / pre-Q / preserved entries)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        scanMediaStoreDownloads(manifestByKey, manifestByFileName, discoveredAudios)
      }

      // 4. Legacy external Downloads directory on pre-Q
      scanLegacyExternalDownloads(manifestByKey, manifestByFileName, discoveredAudios)

      var matchedCount = 0
      var newlyImportedCount = 0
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
          matchedCount++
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
        }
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
      )
    }

  suspend fun computeQuestionSyncedCounts(
    questions: List<McqQuestion>,
    cachedHashes: Set<String>,
  ): Map<Long, Int> =
    withContext(Dispatchers.Default) {
      if (questions.isEmpty() || cachedHashes.isEmpty()) return@withContext emptyMap()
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
        var count = 0
        if (qHash in cachedHashes) count++
        if (cHash in cachedHashes) count++
        if (wHash in cachedHashes) count++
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
