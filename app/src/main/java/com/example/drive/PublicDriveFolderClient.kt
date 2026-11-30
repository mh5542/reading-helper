package com.example.drive

import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

enum class DriveEntryType {
  FOLDER,
  FILE,
}

data class PublicDriveEntry(
  val id: String,
  val name: String,
  val type: DriveEntryType,
)

data class PublicDriveListing(
  val folderId: String,
  val folderTitle: String,
  val entries: List<PublicDriveEntry>,
)

data class PublicDriveFile(
  val id: String,
  val name: String,
  val pathSegments: List<String>,
  val parentFolderName: String,
)

data class PublicDriveWalkResult(
  val rootFolderId: String,
  val rootTitle: String,
  val files: List<PublicDriveFile>,
  val visitedFolderCount: Int,
)

data class DriveTextResponse(
  val statusCode: Int,
  val contentType: String?,
  val finalUrl: String,
  val body: String,
)

data class DriveStreamResponse(
  val statusCode: Int,
  val contentType: String?,
  val finalUrl: String,
  val stream: InputStream,
)

interface DriveHttpTransport {
  fun fetchText(url: String): DriveTextResponse

  fun openStream(url: String): DriveStreamResponse
}

class DefaultDriveHttpTransport : DriveHttpTransport {
  companion object {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT =
      "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
  }

  private fun openConnected(initialUrl: String): Pair<HttpURLConnection, String> {
    var currentUrl = initialUrl
    var hops = 0
    while (true) {
      val conn =
        (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          instanceFollowRedirects = false
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          setRequestProperty("User-Agent", USER_AGENT)
          setRequestProperty("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
        }
      val code = conn.responseCode
      if (code in listOf(301, 302, 303, 307, 308) && hops < MAX_REDIRECTS) {
        val location = conn.getHeaderField("Location")
        conn.disconnect()
        if (location.isNullOrBlank()) {
          throw IOException("Empty redirect from Google Drive")
        }
        currentUrl = URL(URL(currentUrl), location).toString()
        hops++
        continue
      }
      return conn to currentUrl
    }
  }

  override fun fetchText(url: String): DriveTextResponse {
    val (conn, finalUrl) = openConnected(url)
    return try {
      val code = conn.responseCode
      val contentType = conn.contentType
      val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
      val body =
        stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
      DriveTextResponse(
        statusCode = code,
        contentType = contentType,
        finalUrl = finalUrl,
        body = body,
      )
    } finally {
      conn.disconnect()
    }
  }

  override fun openStream(url: String): DriveStreamResponse {
    val (conn, finalUrl) = openConnected(url)
    val code = conn.responseCode
    val contentType = conn.contentType
    val rawStream =
      if (code in 200..299) conn.inputStream else (conn.errorStream ?: InputStream.nullInputStream())
    val wrapped =
      object : FilterInputStream(rawStream) {
        override fun close() {
          try {
            super.close()
          } finally {
            conn.disconnect()
          }
        }
      }
    return DriveStreamResponse(
      statusCode = code,
      contentType = contentType,
      finalUrl = finalUrl,
      stream = wrapped,
    )
  }
}

class PublicDriveFolderClient(
  private val transport: DriveHttpTransport = DefaultDriveHttpTransport(),
) {
  companion object {
    const val DEFAULT_PUBLIC_DRIVE_FOLDER_ID = "1WPIJu9GJ99i_1VbfQakckSPnoY4a0xAC"
    const val DEFAULT_PUBLIC_DRIVE_URL =
      "https://drive.google.com/drive/folders/1WPIJu9GJ99i_1VbfQakckSPnoY4a0xAC?usp=drive_link"

    private val FOLDER_URL_REGEX =
      Regex("""/folders/([A-Za-z0-9_-]{10,})""")
    private val QUERY_ID_REGEX =
      Regex("""[?&]id=([A-Za-z0-9_-]{10,})""")
    private val RAW_ID_REGEX =
      Regex("""^[A-Za-z0-9_-]{15,100}$""")

    private val ANCHOR_REGEX =
      Regex(
        """<a\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
      )
    private val FOLDER_HREF_REGEX =
      Regex(
        """https?://drive\.google\.com/(?:drive/(?:u/\d+/)?(?:mobile/)?)?folders/([A-Za-z0-9_-]{10,})|/(?:drive/(?:u/\d+/)?)?folders/([A-Za-z0-9_-]{10,})|(?:folderview|embeddedfolderview)\?[^"']*id=([A-Za-z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE,
      )
    private val FILE_HREF_REGEX =
      Regex(
        """https?://drive\.google\.com/file/d/([A-Za-z0-9_-]{10,})|https?://drive\.google\.com/(?:uc|open)\?[^"']*id=([A-Za-z0-9_-]{10,})|https?://docs\.google\.com/[^/]+/d/([A-Za-z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE,
      )
    private val FLIP_TITLE_DIV_REGEX =
      Regex(
        """<div[^>]*class\s*=\s*["'][^"']*flip-entry-title[^"']*["'][^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
      )
    private val FOLDER_HEADER_TITLE_REGEX =
      Regex(
        """<div[^>]*class\s*=\s*["'][^"']*flip-folder-title[^"']*["'][^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
      )
    private val HTML_TITLE_REGEX =
      Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
      )
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(\d+);""")
    private val HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")

    fun extractFolderId(rawInput: String): String? {
      val trimmed = rawInput.trim().trim('"', '\'', '<', '>')
      if (trimmed.isEmpty()) return null
      FOLDER_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
      QUERY_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
      if (RAW_ID_REGEX.matches(trimmed)) return trimmed
      return null
    }

    fun buildEmbeddedFolderUrl(folderId: String): String =
      "https://drive.google.com/embeddedfolderview?id=$folderId#list"

    fun buildDownloadUrl(fileId: String): String =
      "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"

    fun buildFallbackDownloadUrl(fileId: String): String =
      "https://drive.google.com/uc?export=download&confirm=t&id=$fileId"

    fun parseEmbeddedFolderHtml(
      folderId: String,
      html: String,
      finalUrl: String = "",
    ): PublicDriveListing {
      if (
        finalUrl.contains("accounts.google.com", ignoreCase = true) ||
          html.contains("accounts.google.com/v3/signin", ignoreCase = true) ||
          html.contains("ServiceLogin", ignoreCase = true) ||
          html.contains("You need access", ignoreCase = true)
      ) {
        throw IllegalStateException(
          "গুগল ড্রাইভ ফোল্ডারটি পাবলিক নয়। ড্রাইভে গিয়ে Share → Anyone with the link (Viewer) চালু করুন।"
        )
      }
      if (
        html.contains("Error 404", ignoreCase = true) ||
          html.contains("file you have requested does not exist", ignoreCase = true) ||
          html.contains("requested URL was not found", ignoreCase = true)
      ) {
        throw IllegalStateException(
          "এই গুগল ড্রাইভ ফোল্ডারটি পাওয়া যায়নি। লিংকটি সঠিক কি না যাচাই করুন।"
        )
      }

      val rawTitle =
        FOLDER_HEADER_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
          ?: HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
          ?: ""
      val cleanedTitle =
        cleanHtmlText(rawTitle)
          .replace(Regex("""\s*-\s*Google\s+Drive$""", RegexOption.IGNORE_CASE), "")
          .replace(Regex("""\s*-\s*Google\s+ড্রাইভ$"""), "")
          .trim()
          .let { t -> if (t.equals("Google Drive", ignoreCase = true)) "" else t }

      val seenIds = LinkedHashMap<String, PublicDriveEntry>()
      for (match in ANCHOR_REGEX.findAll(html)) {
        val href = unescapeHtml(match.groupValues[1])
        val innerHtml = match.groupValues[2]

        val folderMatch = FOLDER_HREF_REGEX.find(href)
        val fileMatch = if (folderMatch == null) FILE_HREF_REGEX.find(href) else null
        val (entryId, entryType) =
          when {
            folderMatch != null -> {
              val id = folderMatch.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
              id to DriveEntryType.FOLDER
            }
            fileMatch != null -> {
              val id = fileMatch.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
              id to DriveEntryType.FILE
            }
            else -> continue
          }

        if (entryId == folderId) continue

        val titleRaw =
          FLIP_TITLE_DIV_REGEX.find(innerHtml)?.groupValues?.getOrNull(1)
            ?: innerHtml.ifBlank {
              val tailEnd = (match.range.last + 350).coerceAtMost(html.length)
              val tail = html.substring(match.range.last + 1, tailEnd)
              FLIP_TITLE_DIV_REGEX.find(tail)?.groupValues?.getOrNull(1) ?: ""
            }
        val entryName = cleanHtmlText(titleRaw)
        if (entryName.isBlank() || entryName.startsWith(".") || entryName == "__MACOSX") {
          continue
        }
        seenIds.putIfAbsent(
          entryId,
          PublicDriveEntry(id = entryId, name = entryName, type = entryType),
        )
      }

      return PublicDriveListing(
        folderId = folderId,
        folderTitle = cleanedTitle,
        entries = seenIds.values.toList(),
      )
    }

    internal fun cleanHtmlText(raw: String): String {
      val noTags = raw.replace(Regex("<[^>]+>"), " ")
      return unescapeHtml(noTags).replace(Regex("\\s+"), " ").trim()
    }

    internal fun unescapeHtml(input: String): String {
      if (!input.contains('&')) return input
      var s =
        input
          .replace("&amp;", "&")
          .replace("&lt;", "<")
          .replace("&gt;", ">")
          .replace("&quot;", "\"")
          .replace("&#39;", "'")
          .replace("&apos;", "'")
          .replace("&nbsp;", " ")
      s =
        NUMERIC_ENTITY_REGEX.replace(s) { m ->
          val code = m.groupValues[1].toIntOrNull()
          if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
      s =
        HEX_ENTITY_REGEX.replace(s) { m ->
          val code = m.groupValues[1].toIntOrNull(16)
          if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
      return s
    }

    internal fun looksLikeHtmlPayload(text: String): Boolean {
      val trimmed = text.trimStart()
      return trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
        trimmed.startsWith("<html", ignoreCase = true)
    }
  }

  fun listFolder(folderId: String): PublicDriveListing {
    val resp = transport.fetchText(buildEmbeddedFolderUrl(folderId))
    if (resp.statusCode == 401 || resp.statusCode == 403) {
      throw IllegalStateException(
        "গুগল ড্রাইভ ফোল্ডারটি পাবলিক নয়। ড্রাইভে গিয়ে Share → Anyone with the link (Viewer) চালু করুন।"
      )
    }
    if (resp.statusCode == 404) {
      throw IllegalStateException(
        "এই গুগল ড্রাইভ ফোল্ডারটি পাওয়া যায়নি। লিংকটি সঠিক কি না যাচাই করুন।"
      )
    }
    if (resp.statusCode !in 200..299) {
      throw IOException("Google Drive HTTP ${resp.statusCode}")
    }
    return parseEmbeddedFolderHtml(folderId, resp.body, resp.finalUrl)
  }

  fun walkRecursive(
    rootUrlOrId: String,
    maxDepth: Int = 8,
    onFolderVisited: (visitedFolders: Int, discoveredFiles: Int, currentFolderName: String) -> Unit = {
      _,
      _,
      _,
      ->
    },
  ): PublicDriveWalkResult {
    val rootId =
      extractFolderId(rootUrlOrId)
        ?: throw IllegalArgumentException(
          "সঠিক Google Drive ফোল্ডার লিংক বা Folder ID দিন।"
        )

    val rootListing = listFolder(rootId)
    val rootTitle = rootListing.folderTitle
    val visitedFolders = HashSet<String>().apply { add(rootId) }
    val discoveredFiles = mutableListOf<PublicDriveFile>()
    onFolderVisited(visitedFolders.size, discoveredFiles.size, rootTitle)

    data class QueueNode(
      val listing: PublicDriveListing,
      val currentSegments: List<String>,
      val parentFolderName: String,
      val depth: Int,
    )

    val queue = ArrayDeque<QueueNode>()
    queue.addLast(
      QueueNode(
        listing = rootListing,
        currentSegments = emptyList(),
        parentFolderName = rootTitle,
        depth = 0,
      )
    )

    while (queue.isNotEmpty()) {
      val node = queue.removeFirst()
      var filesInThisNode = 0
      for (entry in node.listing.entries) {
        when (entry.type) {
          DriveEntryType.FOLDER -> {
            if (node.depth < maxDepth && visitedFolders.add(entry.id)) {
              val subListing = listFolder(entry.id)
              val folderName = subListing.folderTitle.ifBlank { entry.name }
              onFolderVisited(visitedFolders.size, discoveredFiles.size, folderName)
              queue.addLast(
                QueueNode(
                  listing = subListing,
                  currentSegments = node.currentSegments + folderName,
                  parentFolderName = folderName,
                  depth = node.depth + 1,
                )
              )
            }
          }
          DriveEntryType.FILE -> {
            filesInThisNode++
            discoveredFiles +=
              PublicDriveFile(
                id = entry.id,
                name = entry.name,
                pathSegments = node.currentSegments + entry.name,
                parentFolderName = node.parentFolderName,
              )
          }
        }
      }
      if (filesInThisNode > 0 && node.parentFolderName.isNotBlank()) {
        onFolderVisited(visitedFolders.size, discoveredFiles.size, node.parentFolderName)
      }
    }

    return PublicDriveWalkResult(
      rootFolderId = rootId,
      rootTitle = rootTitle,
      files = discoveredFiles,
      visitedFolderCount = visitedFolders.size,
    )
  }

  fun downloadText(fileId: String): String? {
    val urls = listOf(buildDownloadUrl(fileId), buildFallbackDownloadUrl(fileId))
    for (url in urls) {
      val resp = runCatching { transport.fetchText(url) }.getOrNull() ?: continue
      if (resp.statusCode !in 200..299) continue
      if (resp.contentType?.contains("text/html", ignoreCase = true) == true) continue
      if (resp.finalUrl.contains("accounts.google.com", ignoreCase = true)) continue
      if (looksLikeHtmlPayload(resp.body)) continue
      return resp.body
    }
    return null
  }

  fun openVerifiedAudioStream(fileId: String): InputStream? {
    val urls = listOf(buildDownloadUrl(fileId), buildFallbackDownloadUrl(fileId))
    for (url in urls) {
      val resp = runCatching { transport.openStream(url) }.getOrNull() ?: continue
      val isHtmlType = resp.contentType?.contains("text/html", ignoreCase = true) == true
      val isLoginUrl = resp.finalUrl.contains("accounts.google.com", ignoreCase = true)
      if (resp.statusCode !in 200..299 || isHtmlType || isLoginUrl) {
        runCatching { resp.stream.close() }
        continue
      }
      val pb = PushbackInputStream(resp.stream, 128)
      val head = ByteArray(128)
      val readCount = runCatching { pb.read(head) }.getOrDefault(-1)
      if (readCount <= 0) {
        runCatching { pb.close() }
        continue
      }
      val headStr = String(head, 0, readCount, StandardCharsets.UTF_8)
      if (looksLikeHtmlPayload(headStr)) {
        runCatching { pb.close() }
        continue
      }
      runCatching { pb.unread(head, 0, readCount) }
        .onFailure {
          runCatching { pb.close() }
          return ByteArrayInputStream(head, 0, readCount)
        }
      return pb
    }
    return null
  }
}
