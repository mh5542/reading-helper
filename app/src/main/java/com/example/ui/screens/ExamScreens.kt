package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ExamMode
import com.example.data.model.ExamResultSummary
import com.example.data.model.ExamSetupState
import com.example.data.model.FolderSummary
import com.example.ui.components.OptionVisualState
import com.example.ui.components.ThemedCard
import com.example.ui.components.ThemedOptionCard
import com.example.ui.components.ThemedTopBar
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.theme.MonoTelemetryFamily
import com.example.ui.viewmodel.ActiveExamUiState

private val EXAM_OPTION_LETTERS = listOf("A", "B", "C", "D", "E", "F")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamSetupScreen(
  setup: ExamSetupState,
  scopeName: String,
  scopedCount: Int,
  categories: List<FolderSummary>,
  onBack: () -> Unit,
  onSelectMode: (ExamMode) -> Unit,
  onToggleCategory: (String) -> Unit,
  onUpdateInputs: (questionCount: String?, timeLimit: String?, negativeMark: String?) -> Unit,
  onStartExam: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .padding(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ThemedTopBar(title = "Exam Setup", onBack = onBack, backTag = "exam_setup_back_btn")

    // Segmented Mode Switcher
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        ExamMode.entries.forEach { mode ->
          val selected = setup.mode == mode
          Surface(
            modifier =
              Modifier.weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
                .clickable { onSelectMode(mode) }
                .testTag("exam_mode_${mode.name.lowercase()}"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = if (selected) 2.dp else 0.dp,
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
              Text(
                text = mode.label,
                style = MaterialTheme.typography.labelLarge,
                color =
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
          }
        }
      }
    }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      when (setup.mode) {
        ExamMode.FULL -> {
          Text(text = "All $scopedCount questions", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Every question in $scopeName, shuffled in random order.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ExamMode.RANDOM -> {
          Text(text = "Random selection", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Draw a random subset from $scopedCount available questions.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = setup.questionCountInput,
            onValueChange = { onUpdateInputs(it, null, null) },
            label = { Text("Number of questions") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        ExamMode.CATEGORY -> {
          Text(text = "Choose categories", style = MaterialTheme.typography.titleMedium)
          Text(
            text =
              if (categories.isNotEmpty()) "Pick one or more folders to draw questions from."
              else "This folder has no sub-folders.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (categories.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              categories.forEach { cat ->
                val picked = cat.name in setup.selectedCategories
                FilterChip(
                  selected = picked,
                  onClick = { onToggleCategory(cat.name) },
                  label = { Text("${cat.name} · ${cat.totalCount}") },
                )
              }
            }
          }
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = setup.questionCountInput,
            onValueChange = { onUpdateInputs(it, null, null) },
            label = { Text("Number of questions (blank = all selected)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
        value = setup.timeLimitMinutesInput,
        onValueChange = { onUpdateInputs(null, it, null) },
        label = { Text("Time limit in minutes (blank = 1 min/question)") },
        placeholder = { Text("Auto") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
        value = setup.negativeMarkInput,
        onValueChange = { onUpdateInputs(null, null, it) },
        label = { Text("Negative mark per wrong answer") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    if (!setup.errorMessage.isNullOrBlank()) {
      Text(
        text = setup.errorMessage,
        style = MaterialTheme.typography.bodyMedium,
        color = spec.semantic.danger,
      )
    }

    Button(
      onClick = onStartExam,
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("start_exam_btn"),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
    ) {
      Text("Start Exam")
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamActiveScreen(
  exam: ActiveExamUiState,
  onBack: () -> Unit,
  onSelectAnswer: (Int) -> Unit,
  onJumpToQuestion: (Int) -> Unit,
  onSubmitExam: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val q = exam.currentQuestion ?: return
  val mins = exam.remainingSeconds / 60L
  val secs = exam.remainingSeconds % 60L
  val timerText = "%d:%02d".format(mins, secs)
  val isLowTime = exam.remainingSeconds <= 60L

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .padding(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ThemedTopBar(
      title = "Question ${exam.currentIndex + 1} / ${exam.questions.size}",
      onBack = onBack,
      backTag = "exam_active_back_btn",
      trailing = {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = if (isLowTime) spec.semantic.dangerContainer else spec.semantic.tint,
        ) {
          Text(
            text = timerText,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoTelemetryFamily),
            color = if (isLowTime) spec.semantic.danger else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      },
    )

    // Question Palette
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      exam.questions.indices.forEach { idx ->
        val answered = exam.selectedAnswers.getOrElse(idx) { -1 } >= 0
        val current = idx == exam.currentIndex
        val bg =
          when {
            current -> MaterialTheme.colorScheme.primary
            answered -> spec.semantic.tint
            else -> MaterialTheme.colorScheme.surface
          }
        val fg =
          when {
            current -> MaterialTheme.colorScheme.onPrimary
            answered -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
          }
        val border =
          if (current || answered) MaterialTheme.colorScheme.primary else spec.semantic.borderSubtle

        Surface(
          modifier =
            Modifier.size(38.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onJumpToQuestion(idx) }
              .testTag("exam_palette_$idx"),
          shape = RoundedCornerShape(10.dp),
          color = bg,
          border = BorderStroke(if (current) 2.dp else 1.dp, border),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "${idx + 1}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = fg,
            )
          }
        }
      }
    }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = q.path.joinToString(" › "),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = q.question,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    val chosenIdx = exam.selectedAnswers.getOrElse(exam.currentIndex) { -1 }
    q.options.forEachIndexed { idx, opt ->
      ThemedOptionCard(
        indexLabel = EXAM_OPTION_LETTERS.getOrElse(idx) { (idx + 1).toString() },
        text = opt,
        state = if (chosenIdx == idx) OptionVisualState.SELECTED else OptionVisualState.NORMAL,
        onClick = { onSelectAnswer(idx) },
        modifier = Modifier.testTag("exam_option_$idx"),
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      OutlinedButton(
        onClick = { onJumpToQuestion(exam.currentIndex - 1) },
        enabled = exam.currentIndex > 0,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Previous")
      }
      OutlinedButton(
        onClick = { onJumpToQuestion(exam.currentIndex + 1) },
        enabled = exam.currentIndex < exam.questions.lastIndex,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Next")
      }
    }

    Button(
      onClick = onSubmitExam,
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("submit_exam_btn"),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
    ) {
      Text("Submit Exam")
    }
  }
}

@Composable
fun ExamResultScreen(
  result: ExamResultSummary,
  onBackToLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current

  LazyColumn(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      ThemedTopBar(title = "Result", onBack = onBackToLibrary, backTag = "result_back_btn")
    }

    item {
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${result.finalScore} / ${result.questions.size}",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            StatBlock("${result.correctCount}", "Correct", spec.semantic.success)
            StatBlock("${result.wrongCount}", "Wrong", spec.semantic.danger)
            StatBlock("${result.skippedCount}", "Skipped", MaterialTheme.colorScheme.onSurface)
          }
        }
      }
    }

    item {
      Text(
        text = "REVIEW",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
      )
    }

    itemsIndexed(result.questions) { idx, q ->
      val chosen = result.selectedAnswers.getOrElse(idx) { -1 }
      val isCorrect = chosen == q.answerIndex
      val chosenText = if (chosen < 0) "Skipped" else q.options.getOrElse(chosen) { "Skipped" }
      val correctText = q.options.getOrElse(q.answerIndex) { "" }

      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = "Question ${idx + 1}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(text = q.question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
          text = "Your answer: $chosenText",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = if (isCorrect) spec.semantic.success else spec.semantic.danger,
        )
        if (!isCorrect) {
          Text(
            text = "Correct answer: $correctText",
            style = MaterialTheme.typography.bodyMedium,
            color = spec.semantic.success,
          )
        }
        if (q.explanation.isNotBlank()) {
          Spacer(Modifier.height(8.dp))
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(spec.semantic.tint)
                .padding(10.dp)
          ) {
            Text(text = q.explanation, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }

    item {
      Button(
        onClick = onBackToLibrary,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("result_home_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Back to Library")
      }
    }
  }
}
