package com.example.data.model

import com.squareup.moshi.JsonClass

data class McqQuestion(
  val id: Long = 0,
  val path: List<String>,
  val subject: String,
  val topic: String,
  val question: String,
  val options: List<String>,
  val answerIndex: Int,
  val explanation: String = "",
  val seen: Boolean = false,
  val attempts: Int = 0,
  val correctCount: Int = 0,
  val isWrong: Boolean = false,
  val memorized: Int? = null, // null = unseen, 0 = not memorized, 1 = memorized
) {
  val pathKey: String
    get() = path.joinToString("/")

  val uniqueKey: String
    get() = "$pathKey|$question"
}

data class FolderSummary(
  val name: String,
  val totalCount: Int,
  val seenCount: Int,
  val hasSubfolders: Boolean,
)

data class ImportResult(
  val filesImported: Int,
  val questionsAddedOrUpdated: Int,
  val skippedCount: Int,
  val failedFiles: List<String>,
)

@JsonClass(generateAdapter = true)
data class QuestionJsonDto(
  val id: Double? = null,
  val p: List<String>? = null,
  val s: String? = null,
  val subject: String? = null,
  val t: String? = null,
  val topic: String? = null,
  val q: String? = null,
  val question: String? = null,
  val o: List<String>? = null,
  val options: List<String>? = null,
  val a: Any? = null,
  val answer: Any? = null,
  val e: String? = null,
  val explanation: String? = null,
  val n: Int? = null,
  val c: Int? = null,
  val r: Int? = null,
  val w: Int? = null,
  val m: Int? = null,
)

object QuestionJsonNormalizer {
  private val bengaliLabels = listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ")
  private val latinLabels = listOf("a", "b", "c", "d", "e", "f")

  fun parseAnswerIndex(rawAnswer: Any?, options: List<String>): Int? {
    if (rawAnswer == null) return null
    return when (rawAnswer) {
      is Number -> {
        val idx = rawAnswer.toInt()
        if (idx in options.indices) idx else null
      }
      is String -> {
        val trimmed = rawAnswer.trim()
        val exactMatch = options.indexOf(trimmed)
        if (exactMatch >= 0) return exactMatch
        trimmed.toIntOrNull()?.let { idx ->
          if (idx in options.indices) return idx
        }
        if (trimmed.length == 1) {
          val bnIdx = bengaliLabels.indexOf(trimmed)
          if (bnIdx in options.indices) return bnIdx
          val enIdx = latinLabels.indexOf(trimmed.lowercase())
          if (enIdx in options.indices) return enIdx
        }
        null
      }
      else -> null
    }
  }

  fun toMcqQuestion(
    dto: QuestionJsonDto,
    overridePath: List<String>? = null,
  ): McqQuestion? {
    val qText = (dto.q ?: dto.question)?.trim().orEmpty()
    val opts = (dto.o ?: dto.options)?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    if (qText.isEmpty() || opts.size < 2) return null

    val rawAns = dto.a ?: dto.answer
    val ansIdx = parseAnswerIndex(rawAns, opts) ?: return null

    val resolvedPath =
      when {
        !overridePath.isNullOrEmpty() -> overridePath
        !dto.p.isNullOrEmpty() -> dto.p.map { it.trim() }.filter { it.isNotEmpty() }
        else ->
          listOf(
            (dto.s ?: dto.subject)?.trim()?.takeIf { it.isNotEmpty() } ?: "General",
            (dto.t ?: dto.topic)?.trim()?.takeIf { it.isNotEmpty() } ?: "Misc",
          )
      }
    if (resolvedPath.isEmpty()) return null

    return McqQuestion(
      path = resolvedPath,
      subject = resolvedPath.first(),
      topic = resolvedPath.last(),
      question = qText,
      options = opts,
      answerIndex = ansIdx,
      explanation = (dto.e ?: dto.explanation)?.trim().orEmpty(),
      seen = (dto.n ?: 0) > 0,
      attempts = dto.c ?: 0,
      correctCount = dto.r ?: 0,
      isWrong = (dto.w ?: 0) > 0,
      memorized = dto.m,
    )
  }

  fun toJsonDto(q: McqQuestion): QuestionJsonDto {
    return QuestionJsonDto(
      p = q.path,
      s = q.subject,
      t = q.topic,
      q = q.question,
      o = q.options,
      a = q.answerIndex,
      e = q.explanation,
      n = if (q.seen) 1 else null,
      c = if (q.attempts > 0) q.attempts else null,
      r = if (q.correctCount > 0) q.correctCount else null,
      w = if (q.isWrong) 1 else if (q.seen) 0 else null,
      m = q.memorized,
    )
  }
}
