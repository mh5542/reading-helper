package com.example.data.model

import com.squareup.moshi.JsonClass

enum class PracticeMode(val label: String) {
  NEW("New Questions"),
  ALL("MCQ Type"),
  WRONG("Wrong Questions"),
}

enum class MemorizeFilter(val label: String) {
  UNSEEN("Unseen cards"),
  NOT_MEMORIZED("Not memorized"),
  MEMORIZED("Memorized"),
  ALL("All cards"),
}

enum class ExamMode(val label: String) {
  FULL("Full test"),
  RANDOM("Random"),
  CATEGORY("By category"),
}

@JsonClass(generateAdapter = true)
data class ActiveSessionSnapshot(
  val type: String, // "PRACTICE", "MEMORIZE", "EXAM"
  val scopePath: List<String>,
  val questionIds: List<Long>,
  val currentIndex: Int,
  val practiceMode: String? = null,
  val practiceCorrectCount: Int = 0,
  val practiceAnsweredCurrent: Boolean = false,
  val practiceSelectedOption: Int? = null,
  val memorizeFilter: String? = null,
  val memorizeYesCount: Int = 0,
  val memorizeNoCount: Int = 0,
  val memorizeAnswerShown: Boolean = false,
  val examAnswers: List<Int> = emptyList(),
  val examEndTimeMillis: Long = 0L,
  val examNegativeMark: Double = 0.25,
  val isPausedInBackground: Boolean = false,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ExamSetupState(
  val mode: ExamMode = ExamMode.FULL,
  val selectedCategories: Set<String> = emptySet(),
  val questionCountInput: String = "20",
  val timeLimitMinutesInput: String = "",
  val negativeMarkInput: String = "0.25",
  val errorMessage: String? = null,
)

data class ExamResultSummary(
  val questions: List<McqQuestion>,
  val selectedAnswers: List<Int>,
  val correctCount: Int,
  val wrongCount: Int,
  val skippedCount: Int,
  val negativeMarkPerWrong: Double,
  val finalScore: Double,
)
