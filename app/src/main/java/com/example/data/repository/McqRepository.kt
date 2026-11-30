package com.example.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.local.ActiveSessionEntity
import com.example.data.local.McqDao
import com.example.data.local.PreferencesManager
import com.example.data.local.RoomJsonMapper
import com.example.data.local.VoiceSettings
import com.example.data.model.ActiveSessionSnapshot
import com.example.data.model.ImportResult
import com.example.data.model.McqQuestion
import com.example.data.model.QuestionJsonDto
import com.example.data.model.QuestionJsonNormalizer
import com.example.drive.PublicDriveFolderClient
import com.example.drive.PublicDriveWalkResult
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

data class RawImportItem(
  val pathSegments: List<String>,
  val jsonText: String,
)

data class DriveLibraryImportOutcome(
  val folderLabel: String,
  val walkResult: PublicDriveWalkResult,
  val totalJsonFilesInDrive: Int,
  val newJsonFilesDownloaded: Int,
  val importResult: ImportResult,
)

class McqRepository(
  private val context: Context,
  private val dao: McqDao,
  private val prefs: PreferencesManager,
  private val driveClient: PublicDriveFolderClient = PublicDriveFolderClient(),
) {
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val dtoListAdapter =
    moshi.adapter<List<QuestionJsonDto>>(
      Types.newParameterizedType(List::class.java, QuestionJsonDto::class.java)
    )
  private val sessionAdapter = moshi.adapter(ActiveSessionSnapshot::class.java)

  val allQuestions: Flow<List<McqQuestion>> =
    dao.observeAllQuestions().map { list -> list.map(RoomJsonMapper::toDomain) }

  val activeSession: Flow<ActiveSessionSnapshot?> =
    dao.observeActiveSession().map { entity ->
      entity?.let { runCatching { sessionAdapter.fromJson(it.snapshotJson) }.getOrNull() }
    }

  val selectedThemeId: Flow<String> = prefs.selectedThemeId
  val autoReadTts: Flow<Boolean> = prefs.autoReadTts
  val memorizeAutoRead: Flow<Boolean> = prefs.memorizeAutoRead
  val memorizeAutoWaitSeconds: Flow<Int> = prefs.memorizeAutoWaitSeconds
  val savedPath: Flow<List<String>> = prefs.savedPath
  val sourceFolderUri: Flow<String> = prefs.sourceFolderUri
  val audioFolderUri: Flow<String> = prefs.audioFolderUri
  val driveSourceFolderUrl: Flow<String> = prefs.driveSourceFolderUrl
  val driveAudioFolderUrl: Flow<String> = prefs.driveAudioFolderUrl
  val onlineLibraryEnabled: Flow<Boolean> = prefs.onlineLibraryEnabled
  val syncedDriveJsonFileIds: Flow<Set<String>> = prefs.syncedDriveJsonFileIds
  val voiceSettings: Flow<VoiceSettings> = prefs.voiceSettings

  suspend fun setThemeId(themeId: String) = prefs.setThemeId(themeId)

  suspend fun setAutoReadTts(enabled: Boolean) = prefs.setAutoReadTts(enabled)

  suspend fun setMemorizeAutoRead(enabled: Boolean) = prefs.setMemorizeAutoRead(enabled)

  suspend fun setMemorizeAutoWaitSeconds(seconds: Int) = prefs.setMemorizeAutoWaitSeconds(seconds)

  suspend fun setSavedPath(path: List<String>) = prefs.setSavedPath(path)

  suspend fun setSourceFolderUri(uriString: String) = prefs.setSourceFolderUri(uriString)

  suspend fun setAudioFolderUri(uriString: String) = prefs.setAudioFolderUri(uriString)

  suspend fun setDriveSourceFolderUrl(url: String) = prefs.setDriveSourceFolderUrl(url)

  suspend fun setDriveAudioFolderUrl(url: String) = prefs.setDriveAudioFolderUrl(url)

  suspend fun setOnlineLibraryEnabled(enabled: Boolean) = prefs.setOnlineLibraryEnabled(enabled)

  suspend fun clearSyncedDriveJsonFileIds() = prefs.setSyncedDriveJsonFileIds(emptySet())

  suspend fun setUseHumanAiVoice(enabled: Boolean) = prefs.setUseHumanAiVoice(enabled)

  suspend fun setHumanVoiceProvider(provider: com.example.data.local.HumanVoiceProvider) =
    prefs.setHumanVoiceProvider(provider)

  suspend fun setAiVoiceName(name: String) = prefs.setAiVoiceName(name)

  suspend fun setDeviceVoiceName(name: String) = prefs.setDeviceVoiceName(name)

  suspend fun setAiQuotaSaver(enabled: Boolean) = prefs.setAiQuotaSaver(enabled)

  suspend fun setSpeechRate(rate: Float) = prefs.setSpeechRate(rate)

  suspend fun setSpeechPitch(pitch: Float) = prefs.setSpeechPitch(pitch)

  suspend fun addGeminiApiKey(label: String, rawKey: String) = prefs.addApiKey(label, rawKey)

  suspend fun selectActiveApiKey(id: String) = prefs.selectActiveApiKey(id)

  suspend fun deleteGeminiApiKey(id: String) = prefs.deleteApiKey(id)

  suspend fun setAutoRotateApiKey(enabled: Boolean) = prefs.setAutoRotateApiKey(enabled)

  suspend fun setGeminiIntervalSeconds(seconds: Int) = prefs.setGeminiIntervalSeconds(seconds)

  suspend fun addElevenLabsApiKey(label: String, rawKey: String) =
    prefs.addElevenLabsApiKey(label, rawKey)

  suspend fun selectActiveElevenLabsApiKey(id: String) = prefs.selectActiveElevenLabsApiKey(id)

  suspend fun deleteElevenLabsApiKey(id: String) = prefs.deleteElevenLabsApiKey(id)

  suspend fun setAutoRotateElevenLabsKey(enabled: Boolean) =
    prefs.setAutoRotateElevenLabsKey(enabled)

  suspend fun setElevenLabsVoiceId(voiceId: String) = prefs.setElevenLabsVoiceId(voiceId)

  suspend fun setElevenLabsModelId(modelId: String) = prefs.setElevenLabsModelId(modelId)

  suspend fun setElevenLabsIntervalSeconds(seconds: Int) =
    prefs.setElevenLabsIntervalSeconds(seconds)

  suspend fun setAutoDownloadAudioInPractice(enabled: Boolean) =
    prefs.setAutoDownloadAudioInPractice(enabled)

  suspend fun parseExternalJsonFileForBatch(uri: Uri): Pair<String, List<McqQuestion>> =
    withContext(Dispatchers.IO) {
      val displayName = queryDisplayName(context.contentResolver, uri) ?: "JSON_Audio"
      val rawText =
        readUriText(context.contentResolver, uri)
          ?: throw IllegalArgumentException("Could not read selected file.")
      val cleaned = stripMarkdownAndBom(rawText)
      val dtos = parseDtosFromJson(cleaned)
      val folderTitle =
        displayName
          .replace(Regex("\\.json$", RegexOption.IGNORE_CASE), "")
          .trim()
          .ifBlank { "JSON_Audio" }
      val questions =
        dtos.mapNotNull { dto ->
          QuestionJsonNormalizer.toMcqQuestion(dto, overridePath = listOf(folderTitle))
        }
      folderTitle to questions
    }

  suspend fun getQuestionsByIds(ids: List<Long>): List<McqQuestion> =
    withContext(Dispatchers.IO) {
      if (ids.isEmpty()) return@withContext emptyList()
      val map = dao.getQuestionsByIds(ids).associate { it.id to RoomJsonMapper.toDomain(it) }
      ids.mapNotNull { map[it] }
    }

  suspend fun saveActiveSession(snapshot: ActiveSessionSnapshot) =
    withContext(Dispatchers.IO) {
      val json = sessionAdapter.toJson(snapshot)
      dao.saveActiveSession(
        ActiveSessionEntity(
          slotId = 1,
          snapshotJson = json,
          updatedAtMillis = System.currentTimeMillis(),
        )
      )
    }

  suspend fun clearActiveSession() = withContext(Dispatchers.IO) { dao.clearActiveSession() }

  suspend fun recordMcqAnswer(questionId: Long, isCorrect: Boolean) =
    withContext(Dispatchers.IO) {
      dao.recordMcqAnswer(
        questionId = questionId,
        correctIncrement = if (isCorrect) 1 else 0,
        isWrong = !isCorrect,
      )
    }

  suspend fun updateMemorized(questionId: Long, memorized: Int) =
    withContext(Dispatchers.IO) { dao.updateMemorized(questionId, memorized) }

  suspend fun deleteFolder(path: List<String>) =
    withContext(Dispatchers.IO) {
      if (path.isEmpty()) return@withContext
      val key = path.joinToString("/")
      dao.deleteByPathPrefix(key, "$key/%")
    }

  suspend fun importFromDocumentTree(treeUri: Uri): ImportResult =
    withContext(Dispatchers.IO) {
      val items = mutableListOf<RawImportItem>()
      val resolver = context.contentResolver
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val rootName = queryDisplayName(resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId))
      val prefix = if (!rootName.isNullOrBlank()) listOf(rootName.trim()) else emptyList()
      walkDocumentTree(resolver, treeUri, rootDocId, prefix, items)
      if (items.isEmpty()) {
        return@withContext ImportResult(0, 0, 0, emptyList())
      }
      importStructuredItems(items)
    }

  suspend fun importFromPublicDriveFolder(urlOrId: String): Pair<String, ImportResult> =
    withContext(Dispatchers.IO) {
      val outcome = syncPublicDriveLibrary(urlOrId = urlOrId, onlyNewFiles = false)
      outcome.folderLabel to outcome.importResult
    }

  suspend fun syncPublicDriveLibrary(
    urlOrId: String = PublicDriveFolderClient.DEFAULT_PUBLIC_DRIVE_URL,
    onlyNewFiles: Boolean,
    onScanProgress: (visitedFolders: Int, discoveredFiles: Int, currentFolderName: String) -> Unit = {
      _,
      _,
      _,
      ->
    },
    onProgress: (completed: Int, total: Int, currentFileName: String) -> Unit = { _, _, _ -> },
  ): DriveLibraryImportOutcome =
    withContext(Dispatchers.IO) {
      val walk = driveClient.walkRecursive(urlOrId, onFolderVisited = onScanProgress)
      val rootPrefix =
        walk.rootTitle.trim().takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList()
      val allJsonFiles =
        walk.files.filter { file ->
          file.name.endsWith(".json", ignoreCase = true) &&
            !file.name.equals("mcq_audio_index.json", ignoreCase = true)
        }
      val hasAnyQuestionsInDb = dao.getAllQuestionsOnce().isNotEmpty()
      val alreadySyncedIds =
        if (onlyNewFiles && hasAnyQuestionsInDb) prefs.getSyncedDriveJsonFileIdsOnce()
        else emptySet()
      val targetFiles =
        if (onlyNewFiles) allJsonFiles.filter { it.id !in alreadySyncedIds }
        else allJsonFiles

      val items = mutableListOf<RawImportItem>()
      val downloadedIds = mutableListOf<String>()
      if (targetFiles.isNotEmpty()) {
        onProgress(0, targetFiles.size, targetFiles.first().name)
      }
      targetFiles.forEachIndexed { idx, file ->
        onProgress(idx, targetFiles.size, file.name)
        val text = driveClient.downloadText(file.id)
        if (text != null) {
          val dirSegments = file.pathSegments.dropLast(1)
          val fileSegments = parseRelativePathSegments(file.name)
          val fullSegments = rootPrefix + dirSegments + fileSegments
          if (fullSegments.isNotEmpty()) {
            items += RawImportItem(fullSegments, text)
            downloadedIds += file.id
          }
        }
        onProgress(idx + 1, targetFiles.size, file.name)
      }
      val label = walk.rootTitle.ifBlank { walk.rootFolderId }
      val importResult =
        if (items.isEmpty()) ImportResult(0, 0, 0, emptyList())
        else importStructuredItems(items)

      if (downloadedIds.isNotEmpty()) {
        if (onlyNewFiles) {
          prefs.addSyncedDriveJsonFileIds(downloadedIds)
        } else {
          prefs.setSyncedDriveJsonFileIds(downloadedIds.toSet())
        }
      }
      prefs.setOnlineLibraryEnabled(true)

      DriveLibraryImportOutcome(
        folderLabel = label,
        walkResult = walk,
        totalJsonFilesInDrive = allJsonFiles.size,
        newJsonFilesDownloaded = downloadedIds.size,
        importResult = importResult,
      )
    }

  private fun walkDocumentTree(
    resolver: ContentResolver,
    treeUri: Uri,
    parentDocId: String,
    currentSegments: List<String>,
    out: MutableList<RawImportItem>,
  ) {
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
          walkDocumentTree(resolver, treeUri, docId, currentSegments + name.trim(), out)
        } else if (name.endsWith(".json", ignoreCase = true)) {
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          val text = readUriText(resolver, docUri)
          if (text != null) {
            val segments = buildPathFromFilename(currentSegments, name)
            if (segments.isNotEmpty()) {
              out += RawImportItem(segments, text)
            }
          }
        }
      }
    }
  }

  suspend fun importFromZipUri(zipUri: Uri): ImportResult =
    withContext(Dispatchers.IO) {
      val items = mutableListOf<RawImportItem>()
      context.contentResolver.openInputStream(zipUri)?.use { input ->
        ZipInputStream(input).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            val name = entry.name
            if (!entry.isDirectory &&
              name.endsWith(".json", ignoreCase = true) &&
              !name.contains("__MACOSX")
            ) {
              val bytes = zis.readBytes()
              val text = bytes.toString(StandardCharsets.UTF_8)
              val segments = parseRelativePathSegments(name)
              if (segments.isNotEmpty()) {
                items += RawImportItem(segments, text)
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      }
      if (items.isEmpty()) {
        return@withContext ImportResult(0, 0, 0, emptyList())
      }
      importStructuredItems(items)
    }

  suspend fun importFromJsonUris(uris: List<Uri>): ImportResult =
    withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      val items = mutableListOf<RawImportItem>()
      for (uri in uris) {
        val fileName = queryDisplayName(resolver, uri) ?: "Imported.json"
        val text = readUriText(resolver, uri) ?: continue
        val segments = parseRelativePathSegments(fileName)
        if (segments.isNotEmpty()) {
          items += RawImportItem(segments, text)
        }
      }
      if (items.isEmpty()) {
        return@withContext ImportResult(0, 0, 0, emptyList())
      }
      importStructuredItems(items)
    }

  suspend fun importRawJson(rawText: String, folderPathInput: String): ImportResult =
    withContext(Dispatchers.IO) {
      val cleaned = stripMarkdownAndBom(rawText)
      val basePath =
        folderPathInput
          .split("/")
          .map { it.trim() }
          .filter { it.isNotEmpty() }
      val dtos = parseDtosFromJson(cleaned)
      mergeDtos(dtos, basePath.ifEmpty { null })
    }

  suspend fun exportBackupJson(): String =
    withContext(Dispatchers.IO) {
      val questions = dao.getAllQuestionsOnce().map(RoomJsonMapper::toDomain)
      val dtos = questions.map(QuestionJsonNormalizer::toJsonDto)
      dtoListAdapter.toJson(dtos)
    }

  suspend fun restoreBackupJson(rawText: String): ImportResult =
    withContext(Dispatchers.IO) {
      val cleaned = stripMarkdownAndBom(rawText)
      val dtos = parseDtosFromJson(cleaned)
      mergeDtos(dtos, overridePath = null)
    }

  private suspend fun importStructuredItems(items: List<RawImportItem>): ImportResult {
    var okFiles = 0
    var addedOrUpdated = 0
    var skipped = 0
    val failed = mutableListOf<String>()

    for (item in items) {
      val pathKey = item.pathSegments.joinToString("/")
      try {
        val cleaned = stripMarkdownAndBom(item.jsonText)
        val dtos = parseDtosFromJson(cleaned)
        val existingByQuestion = dao.getQuestionsByExactPath(pathKey).associateBy { it.question }
        val existingAll = dao.getAllQuestionsOnce()
        val seenKeys =
          existingAll
            .filterNot { it.pathKey == pathKey }
            .map { it.uniqueKey }
            .toMutableSet()

        val newEntities = mutableListOf<com.example.data.local.QuestionEntity>()
        for (dto in dtos) {
          val parsed = QuestionJsonNormalizer.toMcqQuestion(dto, overridePath = item.pathSegments)
          if (parsed == null) {
            skipped++
            continue
          }
          if (!seenKeys.add(parsed.uniqueKey)) {
            skipped++
            continue
          }
          val prev = existingByQuestion[parsed.question]
          val merged =
            if (prev != null) {
              parsed.copy(
                seen = prev.seen,
                attempts = prev.attempts,
                correctCount = prev.correctCount,
                isWrong = prev.isWrong,
                memorized = prev.memorized,
              )
            } else {
              parsed
            }
          newEntities += RoomJsonMapper.toEntity(merged)
          addedOrUpdated++
        }
        dao.replacePathQuestions(pathKey, newEntities)
        okFiles++
      } catch (_: Exception) {
        failed += pathKey
      }
    }
    return ImportResult(okFiles, addedOrUpdated, skipped, failed)
  }

  private suspend fun mergeDtos(
    dtos: List<QuestionJsonDto>,
    overridePath: List<String>?,
  ): ImportResult {
    val existing = dao.getAllQuestionsOnce()
    val seenKeys = existing.map { it.uniqueKey }.toMutableSet()
    val toInsert = mutableListOf<com.example.data.local.QuestionEntity>()
    var added = 0
    var skipped = 0

    for (dto in dtos) {
      val parsed = QuestionJsonNormalizer.toMcqQuestion(dto, overridePath = overridePath)
      if (parsed == null) {
        skipped++
        continue
      }
      if (!seenKeys.add(parsed.uniqueKey)) {
        skipped++
        continue
      }
      toInsert += RoomJsonMapper.toEntity(parsed)
      added++
    }
    if (toInsert.isNotEmpty()) {
      dao.upsertAll(toInsert)
    }
    return ImportResult(
      filesImported = 1,
      questionsAddedOrUpdated = added,
      skippedCount = skipped,
      failedFiles = emptyList(),
    )
  }

  private fun parseDtosFromJson(cleaned: String): List<QuestionJsonDto> {
    val tokener = JSONTokener(cleaned).nextValue()
    val jsonArray: JSONArray =
      when (tokener) {
        is JSONArray -> tokener
        is JSONObject -> {
          if (tokener.has("questions") && tokener.get("questions") is JSONArray) {
            tokener.getJSONArray("questions")
          } else {
            JSONArray().apply { put(tokener) }
          }
        }
        else -> throw IllegalArgumentException("Expected JSON array or object")
      }
    val list = mutableListOf<QuestionJsonDto>()
    for (i in 0 until jsonArray.length()) {
      val obj = jsonArray.optJSONObject(i) ?: continue
      list += jsonObjectToDto(obj)
    }
    return list
  }

  private fun jsonObjectToDto(obj: JSONObject): QuestionJsonDto {
    fun optStringList(key: String): List<String>? {
      val arr = obj.optJSONArray(key) ?: return null
      return (0 until arr.length()).mapNotNull { idx ->
        arr.opt(idx)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
      }
    }

    fun optIntOrNull(key: String): Int? = if (obj.has(key) && !obj.isNull(key)) obj.optInt(key) else null

    val rawAnswer: Any? =
      when {
        obj.has("a") && !obj.isNull("a") -> obj.opt("a")
        obj.has("answer") && !obj.isNull("answer") -> obj.opt("answer")
        else -> null
      }

    return QuestionJsonDto(
      p = optStringList("p"),
      s = obj.optString("s").takeIf { obj.has("s") },
      subject = obj.optString("subject").takeIf { obj.has("subject") },
      t = obj.optString("t").takeIf { obj.has("t") },
      topic = obj.optString("topic").takeIf { obj.has("topic") },
      q = obj.optString("q").takeIf { obj.has("q") },
      question = obj.optString("question").takeIf { obj.has("question") },
      o = optStringList("o"),
      options = optStringList("options"),
      a = rawAnswer,
      answer = rawAnswer,
      e = obj.optString("e").takeIf { obj.has("e") },
      explanation = obj.optString("explanation").takeIf { obj.has("explanation") },
      n = optIntOrNull("n"),
      c = optIntOrNull("c"),
      r = optIntOrNull("r"),
      w = optIntOrNull("w"),
      m = optIntOrNull("m"),
    )
  }

  private fun stripMarkdownAndBom(raw: String): String {
    return raw
      .removePrefix("\uFEFF")
      .trim()
      .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
      .replace(Regex("\\s*```$"), "")
      .trim()
  }

  private fun buildPathFromFilename(prefix: List<String>, fileName: String): List<String> {
    val fileSegs = parseRelativePathSegments(fileName)
    return prefix + fileSegs
  }

  private fun parseRelativePathSegments(rawPath: String): List<String> {
    return rawPath
      .replace(Regex("\\.json$", RegexOption.IGNORE_CASE), "")
      .replace("\\", "/")
      .split("/")
      .flatMap { it.split("__") }
      .map { it.trim() }
      .filter { it.isNotEmpty() }
  }

  private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) {
        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return c.getString(idx)
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
  }

  private fun readUriText(resolver: ContentResolver, uri: Uri): String? {
    return runCatching {
      resolver.openInputStream(uri)?.use { stream ->
        BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
      }
    }.getOrNull()
  }
}
