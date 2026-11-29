package com.example.audio

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File

data class AudioIndexEntry(
  val fileName: String,
  val textHash: String,
  val cacheTag: String,
  val ext: String,
)

data class AudioManifestDocument(
  val version: Int = 1,
  val clips: List<AudioIndexEntry> = emptyList(),
)

object DownloadsAudioExporter {
  const val ROOT_FOLDER = "MCQ_Trainer_Audio"
  const val SHARED_PHRASES_FOLDER = "_Shared_Phrases"
  const val INDEX_FILE_NAME = "mcq_audio_index.json"

  fun suggestedInitialDownloadsUri(): Uri {
    return DocumentsContract.buildDocumentUri(
      "com.android.externalstorage.documents",
      "primary:Download",
    )
  }

  fun sanitizeName(raw: String, fallback: String = "MCQ_Audio"): String {
    val trimmed = raw.trim()
    if (trimmed == SHARED_PHRASES_FOLDER) return SHARED_PHRASES_FOLDER
    val cleaned =
      trimmed
        .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    return cleaned.take(48).ifBlank { fallback }
  }

  fun extractSnippet(questionText: String): String {
    return com.example.tts.TtsHelper.stripSquareBracketNotes(questionText)
      .trim()
      .replace(Regex("[\\\\/:*?\"<>|\\n\\r\\s]+"), "_")
      .replace(Regex("_+"), "_")
      .trim('_', '.', ',', '?', '!', '।')
      .take(36)
  }

  fun displayLocation(subfolderName: String): String {
    val safeSub = sanitizeName(subfolderName)
    return "Downloads/$ROOT_FOLDER/$safeSub/"
  }

  fun buildSharedClipFileName(sharedKey: String, extension: String): String {
    val safeKey =
      sharedKey.lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifBlank { "shared" }
    val safeExt = extension.lowercase().trimStart('.').ifBlank { "wav" }
    return "$safeKey.$safeExt"
  }

  fun buildClipFileName(
    indexZeroBased: Int,
    questionText: String,
    extension: String,
    partLabel: String = "",
  ): String {
    val num = "%03d".format(indexZeroBased + 1)
    val cleanPart =
      partLabel
        .trim()
        .replace(Regex("[\\\\/:*?\"<>|\\n\\r\\s]+"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    val snippet = extractSnippet(questionText)
    val safeExt = extension.lowercase().trimStart('.').ifBlank { "wav" }
    val partSegment = if (cleanPart.isNotBlank()) "${cleanPart}_" else ""
    return when {
      snippet.isNotBlank() -> "${num}_${partSegment}${snippet}.$safeExt"
      cleanPart.isNotBlank() -> "question_${num}_${cleanPart}.$safeExt"
      else -> "question_${num}.$safeExt"
    }
  }

  fun mimeTypeForExtension(ext: String): String {
    return when (ext.lowercase().trimStart('.')) {
      "mp3" -> "audio/mpeg"
      "ogg" -> "audio/ogg"
      "m4a" -> "audio/mp4"
      "json" -> "application/json"
      else -> "audio/wav"
    }
  }

  fun listExistingExportedFileNames(
    context: Context,
    subfolderName: String,
    persistedAudioFolderUri: String = "",
  ): Set<String> {
    val safeSub = sanitizeName(subfolderName)
    val result = HashSet<String>()
    val safUri =
      persistedAudioFolderUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }

    if (safUri != null) {
      runCatching {
        val resolver = context.contentResolver
        val dirId = findOrCreateSafSubfolder(resolver, safUri, safeSub, createIfMissing = false)
        if (dirId != null) {
          val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(safUri, dirId)
          val projection =
            arrayOf(
              DocumentsContract.Document.COLUMN_DISPLAY_NAME,
              DocumentsContract.Document.COLUMN_SIZE,
            )
          resolver.query(childrenUri, projection, null, null, null)?.use { c ->
            val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (c.moveToNext()) {
              val name = c.getString(nameIdx) ?: continue
              val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 128L
              if (size > 44L) result += name
            }
          }
        }
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      runCatching {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$safeSub%")
        resolver.query(collection, projection, selection, args, null)?.use { c ->
          val nameIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
          val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
          while (c.moveToNext()) {
            val name = c.getString(nameIdx) ?: continue
            val size = if (sizeIdx >= 0) c.getLong(sizeIdx) else 128L
            if (size > 44L) result += name
          }
        }
      }
    } else {
      val base =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
          ?: File(context.filesDir, "Downloads")
      val targetDir = File(base, "$ROOT_FOLDER/$safeSub")
      if (targetDir.exists() && targetDir.isDirectory) {
        targetDir.listFiles()?.forEach { f ->
          if (f.isFile && f.length() > 44L) result += f.name
        }
      }
    }
    return result
  }

  fun exportToDownloadsFolder(
    context: Context,
    sourceFile: File,
    subfolderName: String,
    targetFileName: String,
    persistedAudioFolderUri: String = "",
  ): Boolean {
    if (!sourceFile.exists() || sourceFile.length() == 0L) return false
    val safeSub = sanitizeName(subfolderName)
    val ext = sourceFile.extension.lowercase().ifBlank { "wav" }
    val mimeType = mimeTypeForExtension(ext)

    val safUri = persistedAudioFolderUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val safMatchesDefaultDownloads = safUri != null && isSameAsDefaultDownloadsRoot(safUri)

    val mediaStoreOk =
      if (safMatchesDefaultDownloads) {
        // Export directly into the user-linked Downloads/MCQ_Trainer_Audio folder to avoid (1) duplicates
        exportBytesToSafTree(
          context = context,
          treeUri = safUri!!,
          safeSubfolder = safeSub,
          fileName = targetFileName,
          mimeType = mimeType,
          bytes = sourceFile.readBytes(),
        )
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        exportViaMediaStore(context, sourceFile.readBytes(), safeSub, targetFileName, mimeType)
      } else {
        exportViaLegacyAppDownloads(context, sourceFile, safeSub, targetFileName)
      }

    // If user also linked a separate custom SAF folder, mirror the clip there cleanly
    if (safUri != null && !safMatchesDefaultDownloads) {
      exportBytesToSafTree(
        context = context,
        treeUri = safUri,
        safeSubfolder = safeSub,
        fileName = targetFileName,
        mimeType = mimeType,
        bytes = sourceFile.readBytes(),
      )
    }
    return mediaStoreOk
  }

  fun exportManifestIndex(
    context: Context,
    subfolderName: String,
    newEntries: List<AudioIndexEntry>,
    persistedAudioFolderUri: String = "",
  ): Boolean {
    if (newEntries.isEmpty()) return false
    val safeSub = sanitizeName(subfolderName)
    val safUri = persistedAudioFolderUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val safMatchesDefaultDownloads = safUri != null && isSameAsDefaultDownloadsRoot(safUri)

    val existingEntries = readExistingManifestEntries(context, safeSub, safUri)
    val existingMap = existingEntries.associateBy { it.fileName }
    val merged = linkedMapOf<String, AudioIndexEntry>()
    existingEntries.forEach { merged[it.fileName] = it }
    var changed = false
    newEntries.forEach { entry ->
      if (existingMap[entry.fileName] != entry) {
        changed = true
      }
      merged[entry.fileName] = entry
    }
    if (!changed && existingEntries.isNotEmpty()) return true

    val jsonBytes = serializeManifestEntries(merged.values.toList()).toByteArray(Charsets.UTF_8)

    val primaryOk =
      if (safMatchesDefaultDownloads) {
        exportBytesToSafTree(
          context = context,
          treeUri = safUri!!,
          safeSubfolder = safeSub,
          fileName = INDEX_FILE_NAME,
          mimeType = "application/json",
          bytes = jsonBytes,
        )
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        exportViaMediaStore(context, jsonBytes, safeSub, INDEX_FILE_NAME, "application/json")
      } else {
        val base =
          context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads")
        val targetDir = File(base, "$ROOT_FOLDER/$safeSub").apply { mkdirs() }
        runCatching {
            File(targetDir, INDEX_FILE_NAME).writeBytes(jsonBytes)
            true
          }
          .getOrDefault(false)
      }

    if (safUri != null && !safMatchesDefaultDownloads) {
      exportBytesToSafTree(
        context = context,
        treeUri = safUri,
        safeSubfolder = safeSub,
        fileName = INDEX_FILE_NAME,
        mimeType = "application/json",
        bytes = jsonBytes,
      )
    }
    return primaryOk
  }

  private val moshi by lazy { Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build() }
  private val manifestAdapter by lazy { moshi.adapter(AudioManifestDocument::class.java) }

  fun parseManifestJson(rawJson: String): List<AudioIndexEntry> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
        val doc = manifestAdapter.fromJson(rawJson) ?: return emptyList()
        doc.clips.mapNotNull { clip ->
          val fileName = clip.fileName.trim()
          val textHash = clip.textHash.trim()
          if (fileName.isNotBlank() && textHash.length >= 12) {
            AudioIndexEntry(
              fileName = fileName,
              textHash = textHash,
              cacheTag = clip.cacheTag.trim().ifBlank { "extsync" },
              ext = clip.ext.trim().ifBlank { fileName.substringAfterLast('.', "mp3") },
            )
          } else null
        }
      }
      .getOrDefault(emptyList())
  }

  private fun serializeManifestEntries(entries: List<AudioIndexEntry>): String {
    return manifestAdapter.toJson(AudioManifestDocument(version = 1, clips = entries))
  }

  private fun readExistingManifestEntries(
    context: Context,
    safeSubfolder: String,
    safUri: Uri?,
  ): List<AudioIndexEntry> {
    if (safUri != null) {
      val safRaw = readManifestFromSafSubfolder(context, safUri, safeSubfolder)
      if (!safRaw.isNullOrBlank()) {
        return parseManifestJson(safRaw)
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val resolver = context.contentResolver
      val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
      val projection = arrayOf(MediaStore.MediaColumns._ID)
      val selection =
        "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
      val args = arrayOf("${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$safeSubfolder%", INDEX_FILE_NAME)
      runCatching {
        resolver.query(collection, projection, selection, args, null)?.use { cursor ->
          if (cursor.moveToFirst()) {
            val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
            val itemUri = ContentUris.withAppendedId(collection, id)
            val text = resolver.openInputStream(itemUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (!text.isNullOrBlank()) return parseManifestJson(text)
          }
        }
      }
    }
    return emptyList()
  }

  private fun isSameAsDefaultDownloadsRoot(treeUri: Uri): Boolean {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
    val norm = docId.trimEnd('/')
    return norm.endsWith("/$ROOT_FOLDER", ignoreCase = true) &&
      (norm.contains(":Download/", ignoreCase = true) || norm.contains(":Downloads/", ignoreCase = true))
  }

  private fun readManifestFromSafSubfolder(
    context: Context,
    treeUri: Uri,
    safeSubfolder: String,
  ): String? {
    return runCatching {
      val resolver = context.contentResolver
      val targetDirDocId = findOrCreateSafSubfolder(resolver, treeUri, safeSubfolder, createIfMissing = false)
        ?: return null
      val docId = findChildDocumentId(resolver, treeUri, targetDirDocId, INDEX_FILE_NAME) ?: return null
      val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      resolver.openInputStream(docUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }.getOrNull()
  }

  private fun exportBytesToSafTree(
    context: Context,
    treeUri: Uri,
    safeSubfolder: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
  ): Boolean {
    return runCatching {
      val resolver = context.contentResolver
      val targetDirDocId =
        findOrCreateSafSubfolder(resolver, treeUri, safeSubfolder, createIfMissing = true)
          ?: return false
      val existingId = findChildDocumentId(resolver, treeUri, targetDirDocId, fileName)
      val docUri =
        if (existingId != null) {
          DocumentsContract.buildDocumentUriUsingTree(treeUri, existingId)
        } else {
          val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, targetDirDocId)
          DocumentsContract.createDocument(resolver, parentUri, mimeType, fileName)
            ?: return false
        }
      resolver.openOutputStream(docUri, "wt")?.use { out ->
        out.write(bytes)
        out.flush()
      } ?: resolver.openOutputStream(docUri)?.use { out ->
        out.write(bytes)
        out.flush()
      } ?: return false
      true
    }.getOrDefault(false)
  }

  private fun findOrCreateSafSubfolder(
    resolver: ContentResolver,
    treeUri: Uri,
    safeSubfolder: String,
    createIfMissing: Boolean,
  ): String? {
    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val rootName = queryDocDisplayName(resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)).orEmpty()

    val segments =
      when {
        rootName.equals(safeSubfolder, ignoreCase = true) -> emptyList()
        rootName.equals(ROOT_FOLDER, ignoreCase = true) -> listOf(safeSubfolder)
        else -> listOf(ROOT_FOLDER, safeSubfolder)
      }

    var currentDocId = rootDocId
    for (seg in segments) {
      val childId = findChildDocumentId(resolver, treeUri, currentDocId, seg)
      if (childId != null) {
        currentDocId = childId
      } else if (createIfMissing) {
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
        val created =
          DocumentsContract.createDocument(
            resolver,
            parentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            seg,
          ) ?: return null
        currentDocId = DocumentsContract.getDocumentId(created)
      } else {
        return null
      }
    }
    return currentDocId
  }

  private fun findChildDocumentId(
    resolver: ContentResolver,
    treeUri: Uri,
    parentDocId: String,
    displayName: String,
  ): String? {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      )
    resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
      val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      while (cursor.moveToNext()) {
        val name = cursor.getString(nameCol) ?: continue
        if (name.equals(displayName, ignoreCase = true)) {
          return cursor.getString(idCol)
        }
      }
    }
    return null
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

  private fun exportViaMediaStore(
    context: Context,
    bytes: ByteArray,
    safeSubfolder: String,
    fileName: String,
    mimeType: String,
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val resolver = context.contentResolver
    val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$safeSubfolder/"
    val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI

    // Remove existing duplicate entry in the same subfolder so re-downloading replaces cleanly
    runCatching {
      val projection = arrayOf(MediaStore.MediaColumns._ID)
      val selection =
        "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
      val args = arrayOf("${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$safeSubfolder%", fileName)
      resolver.query(collection, projection, selection, args, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        while (cursor.moveToNext()) {
          val id = cursor.getLong(idCol)
          val itemUri = ContentUris.withAppendedId(collection, id)
          resolver.delete(itemUri, null, null)
        }
      }
    }

    val values =
      ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
      }

    val uri = resolver.insert(collection, values) ?: return false
    return try {
      resolver.openOutputStream(uri)?.use { out ->
        out.write(bytes)
        out.flush()
      } ?: return false
      val doneValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
      resolver.update(uri, doneValues, null, null)
      true
    } catch (_: Exception) {
      runCatching { resolver.delete(uri, null, null) }
      false
    }
  }

  private fun exportViaLegacyAppDownloads(
    context: Context,
    sourceFile: File,
    safeSubfolder: String,
    fileName: String,
  ): Boolean {
    val base =
      context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: File(context.filesDir, "Downloads")
    val targetDir = File(base, "$ROOT_FOLDER/$safeSubfolder").apply { mkdirs() }
    val targetFile = File(targetDir, fileName)
    return runCatching {
        sourceFile.copyTo(targetFile, overwrite = true)
        true
      }
      .getOrDefault(false)
  }
}
