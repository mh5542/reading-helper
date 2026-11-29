package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.McqQuestion
import com.example.data.model.MemorizeFilter
import com.example.ui.components.OptionVisualState
import com.example.ui.components.ThemedCard
import com.example.ui.components.ThemedOptionCard
import com.example.ui.components.ThemedTopBar
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.viewmodel.MemorizeAutoPhase
import com.example.ui.viewmodel.MemorizeUiState
import com.example.ui.viewmodel.PracticeUiState

private val OPTION_LETTERS = listOf("A", "B", "C", "D", "E", "F")

@Composable
fun PracticeScreen(
  state: PracticeUiState,
  autoReadTts: Boolean,
  isSpeaking: Boolean,
  isSynthesizing: Boolean,
  onBack: () -> Unit,
  onSpeakQuestion: (McqQuestion) -> Unit,
  onStopSpeaking: () -> Unit,
  onToggleAutoRead: () -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onPickOption: (Int) -> Unit,
  onNextQuestion: () -> Unit,
  onFinishToLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val scrollState = rememberScrollState()

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(scrollState)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .padding(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ThemedTopBar(
      title = state.mode.label,
      onBack = onBack,
      backTag = "practice_back_btn",
      trailing = {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = spec.semantic.tint,
        ) {
          Text(
            text = "${state.correctCount} correct",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      },
    )

    if (state.isComplete) {
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "${state.correctCount} / ${state.questions.size}",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Session Complete",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          Button(
            onClick = onFinishToLibrary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("practice_done_btn"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          ) {
            Text("Back to Library")
          }
        }
      }
      return@Column
    }

    val q = state.currentQuestion ?: return@Column
    val progress = state.currentIndex.toFloat() / state.questions.size.coerceAtLeast(1).toFloat()

    Text(
      text = "Question ${state.currentIndex + 1} of ${state.questions.size}",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LinearProgressIndicator(
      progress = { progress },
      modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
      strokeCap = StrokeCap.Round,
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )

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
      Spacer(Modifier.height(14.dp))
      val audioActive = isSpeaking || isSynthesizing
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          modifier =
            Modifier.heightIn(min = 48.dp)
              .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
              .clickable {
                if (audioActive) onStopSpeaking() else onSpeakQuestion(q)
              }
              .testTag("practice_tts_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          color = if (audioActive) spec.semantic.tint else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, spec.semantic.borderSubtle),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (isSynthesizing) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
            } else {
              Icon(
                imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isSpeaking) "Stop audio" else "Listen",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text =
                when {
                  isSynthesizing -> "Loading…"
                  isSpeaking -> "Stop"
                  else -> "Listen"
                },
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        Surface(
          modifier =
            Modifier.heightIn(min = 48.dp)
              .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
              .clickable(onClick = onToggleAutoRead)
              .testTag("practice_autoread_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          color = if (autoReadTts) spec.semantic.tint else MaterialTheme.colorScheme.surface,
          border =
            BorderStroke(
              1.dp,
              if (autoReadTts) MaterialTheme.colorScheme.primary else spec.semantic.borderSubtle,
            ),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (autoReadTts) "Auto-Read: ON" else "Auto-Read: OFF",
              style = MaterialTheme.typography.labelLarge,
              color =
                if (autoReadTts) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Surface(
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
              .clickable(onClick = onOpenVoiceStudio)
              .testTag("practice_voice_studio_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, spec.semantic.borderSubtle),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.RecordVoiceOver,
              contentDescription = "Voice Studio settings",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    q.options.forEachIndexed { idx, optText ->
      val visualState =
        if (!state.answeredCurrent) {
          OptionVisualState.NORMAL
        } else {
          when {
            idx == q.answerIndex -> OptionVisualState.CORRECT
            idx == state.selectedOption -> OptionVisualState.INCORRECT
            else -> OptionVisualState.NORMAL
          }
        }
      ThemedOptionCard(
        indexLabel = OPTION_LETTERS.getOrElse(idx) { (idx + 1).toString() },
        text = optText,
        state = visualState,
        enabled = !state.answeredCurrent,
        onClick = { onPickOption(idx) },
        modifier = Modifier.testTag("practice_option_$idx"),
      )
    }

    AnimatedVisibility(visible = state.answeredCurrent) {
      val isCorrect = state.selectedOption == q.answerIndex
      val ansLetter = OPTION_LETTERS.getOrElse(q.answerIndex) { "" }
      val ansText = q.options.getOrElse(q.answerIndex) { "" }

      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemedCard(
          containerColor =
            if (isCorrect) spec.semantic.successContainer else spec.semantic.dangerContainer,
          borderColor = if (isCorrect) spec.semantic.success else spec.semantic.danger,
        ) {
          Text(
            text = if (isCorrect) "Correct!" else "Incorrect · Answer: $ansLetter) $ansText",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (isCorrect) spec.semantic.success else spec.semantic.danger,
          )
          if (q.explanation.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
                  .padding(12.dp)
            ) {
              Text(
                text = q.explanation,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        Button(
          onClick = onNextQuestion,
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("practice_next_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text(
            if (state.currentIndex < state.questions.lastIndex) "Next Question" else "Finish Session"
          )
        }
      }
    }
  }
}

@Composable
fun MemorizeMenuScreen(
  scopedQuestions: List<McqQuestion>,
  emptyMessage: String?,
  onBack: () -> Unit,
  onStartDeck: (MemorizeFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val unseenCount = scopedQuestions.count { it.memorized == null }
  val notMemCount = scopedQuestions.count { it.memorized == 0 }
  val memCount = scopedQuestions.count { it.memorized == 1 }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .padding(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ThemedTopBar(title = "Memorize", onBack = onBack, backTag = "memorize_menu_back_btn")

    Text(
      text =
        "Read the question, recall the answer from memory, then reveal it and mark whether you know it. Cards stay organized in their decks.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!emptyMessage.isNullOrBlank()) {
      ThemedCard(containerColor = spec.semantic.tint) {
        Text(text = emptyMessage, style = MaterialTheme.typography.bodyMedium)
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      DeckTile(
        icon = Icons.Filled.AutoAwesome,
        title = "Unseen cards",
        count = unseenCount,
        onClick = { onStartDeck(MemorizeFilter.UNSEEN) },
        modifier = Modifier.weight(1f).testTag("deck_unseen_btn"),
      )
      DeckTile(
        icon = Icons.Filled.ErrorOutline,
        title = "Not memorized",
        count = notMemCount,
        onClick = { onStartDeck(MemorizeFilter.NOT_MEMORIZED) },
        modifier = Modifier.weight(1f).testTag("deck_not_memorized_btn"),
      )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      DeckTile(
        icon = Icons.Filled.CheckCircle,
        title = "Memorized",
        count = memCount,
        onClick = { onStartDeck(MemorizeFilter.MEMORIZED) },
        modifier = Modifier.weight(1f).testTag("deck_memorized_btn"),
      )
      DeckTile(
        icon = Icons.Filled.Layers,
        title = "All cards",
        count = scopedQuestions.size,
        onClick = { onStartDeck(MemorizeFilter.ALL) },
        modifier = Modifier.weight(1f).testTag("deck_all_btn"),
      )
    }
  }
}

@Composable
private fun DeckTile(
  icon: ImageVector,
  title: String,
  count: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  ThemedCard(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(14.dp)) {
    Box(
      modifier =
        Modifier.size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(spec.semantic.tint),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
    }
    Spacer(Modifier.height(10.dp))
    Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(
      text = "$count cards",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private val MEMORIZE_WAIT_PRESETS = listOf(2, 3, 4, 5, 7, 10)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemorizeDeckScreen(
  state: MemorizeUiState,
  isSpeaking: Boolean = false,
  isSynthesizing: Boolean = false,
  onBack: () -> Unit,
  onSpeakCard: () -> Unit = {},
  onStopSpeaking: () -> Unit = {},
  onToggleAutoRead: () -> Unit = {},
  onChangeAutoWaitSeconds: (Int) -> Unit = {},
  onOpenVoiceStudio: () -> Unit = {},
  onShowAnswer: () -> Unit,
  onRate: (Boolean) -> Unit,
  onBackToMemorize: () -> Unit,
  onBackToLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val view = LocalView.current

  DisposableEffect(view, state.autoReadActive, state.isComplete) {
    val shouldKeepAwake = state.autoReadActive && !state.isComplete
    view.keepScreenOn = shouldKeepAwake
    onDispose {
      view.keepScreenOn = false
    }
  }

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
      title = "Memorize · ${state.filter.label}",
      onBack = onBack,
      backTag = "deck_back_btn",
      trailing = {
        if (!state.isComplete) {
          Surface(shape = RoundedCornerShape(20.dp), color = spec.semantic.tint) {
            Text(
              text = "${state.currentIndex + 1} / ${state.questions.size}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      },
    )

    if (state.isComplete) {
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          StatBlock(value = "${state.yesCount}", label = "Memorized", color = spec.semantic.success)
          StatBlock(value = "${state.noCount}", label = "Not yet", color = spec.semantic.danger)
          StatBlock(
            value = "${state.questions.size}",
            label = "Cards",
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Spacer(Modifier.height(14.dp))
        Button(
          onClick = onBackToMemorize,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Back to Memorize")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = onBackToLibrary,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Library")
        }
      }
      return@Column
    }

    val q = state.currentQuestion ?: return@Column
    val progress = state.currentIndex.toFloat() / state.questions.size.coerceAtLeast(1).toFloat()
    val statusLabel =
      when (q.memorized) {
        1 -> "Memorized"
        0 -> "Not memorized"
        else -> "Unseen"
      }

    LinearProgressIndicator(
      progress = { progress },
      modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
      strokeCap = StrokeCap.Round,
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = "${q.path.joinToString(" › ")} · $statusLabel",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      Spacer(Modifier.height(10.dp))
      Text(
        text = q.question,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Spacer(Modifier.height(14.dp))
      val audioActive = isSpeaking || isSynthesizing
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          modifier =
            Modifier.heightIn(min = 48.dp)
              .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
              .clickable {
                if (audioActive && !state.autoReadActive) onStopSpeaking() else onSpeakCard()
              }
              .testTag("memorize_tts_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          color = if (audioActive) spec.semantic.tint else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, spec.semantic.borderSubtle),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (isSynthesizing) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
            } else {
              Icon(
                imageVector =
                  if (isSpeaking && !state.autoReadActive) Icons.Filled.Stop
                  else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isSpeaking && !state.autoReadActive) "Stop audio" else "Listen",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text =
                when {
                  isSynthesizing -> "Loading…"
                  isSpeaking && !state.autoReadActive -> "Stop"
                  else -> "শুনুন"
                },
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        Surface(
          modifier =
            Modifier.heightIn(min = 48.dp)
              .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
              .clickable(onClick = onToggleAutoRead)
              .testTag("memorize_autoread_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          color = if (state.autoReadActive) spec.semantic.tint else MaterialTheme.colorScheme.surface,
          border =
            BorderStroke(
              1.dp,
              if (state.autoReadActive) MaterialTheme.colorScheme.primary else spec.semantic.borderSubtle,
            ),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (state.autoReadActive) Icons.Filled.Stop else Icons.Filled.PlayArrow,
              contentDescription = if (state.autoReadActive) "অটো-রিড বন্ধ করুন" else "অটো-রিড চালু করুন",
              tint =
                if (state.autoReadActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = if (state.autoReadActive) "অটো-রিড: ON" else "অটো-রিড: OFF",
              style = MaterialTheme.typography.labelLarge,
              color =
                if (state.autoReadActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Surface(
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
              .clickable(onClick = onOpenVoiceStudio)
              .testTag("memorize_voice_studio_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, spec.semantic.borderSubtle),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.RecordVoiceOver,
              contentDescription = "Voice Studio settings",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      AnimatedVisibility(visible = state.autoReadActive) {
        val statusText =
          when (state.autoPhase) {
            MemorizeAutoPhase.READING_QUESTION -> "প্রশ্ন পড়া হচ্ছে…"
            MemorizeAutoPhase.WAITING_FOR_ANSWER ->
              "মনে মনে ভাবুন · উত্তরের জন্য অপেক্ষা: ${state.autoCountdownSeconds}s"
            MemorizeAutoPhase.READING_ANSWER -> "সঠিক উত্তর পড়া হচ্ছে…"
            MemorizeAutoPhase.IDLE -> "হ্যান্ডস-ফ্রি অটো-রিড চালু আছে…"
          }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = spec.semantic.tint,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("memorize_autoread_status"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Schedule,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = statusText,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Spacer(Modifier.height(10.dp))
      Text(
        text = "অটো-রিডে প্রশ্ন বলার পর উত্তর বলার আগে বিরতি (${state.autoWaitSeconds}s):",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        MEMORIZE_WAIT_PRESETS.forEach { sec ->
          val selected = state.autoWaitSeconds == sec
          FilterChip(
            selected = selected,
            onClick = { onChangeAutoWaitSeconds(sec) },
            label = { Text("${sec}s") },
            modifier = Modifier.testTag("memorize_wait_chip_$sec"),
          )
        }
      }

      AnimatedVisibility(visible = state.answerShown) {
        val letter = OPTION_LETTERS.getOrElse(q.answerIndex) { "" }
        val ansText = q.options.getOrElse(q.answerIndex) { "" }
        Column(modifier = Modifier.padding(top = 14.dp)) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(spec.semantic.successContainer)
                .padding(14.dp)
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "$letter) $ansText",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = spec.semantic.success,
              )
              if (q.explanation.isNotBlank()) {
                Text(
                  text = q.explanation,
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }

    if (!state.answerShown) {
      Button(
        onClick = onShowAnswer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("memorize_show_answer_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Show Answer")
      }
    } else {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = { onRate(false) },
          modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("memorize_not_yet_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = spec.semantic.danger),
          border = BorderStroke(1.dp, spec.semantic.danger.copy(alpha = 0.5f)),
        ) {
          Text("Not memorized")
        }
        Button(
          onClick = { onRate(true) },
          modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("memorize_got_it_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Memorized")
        }
      }
    }
  }
}

@Composable
fun StatBlock(
  value: String,
  label: String,
  color: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = value,
      style = MaterialTheme.typography.headlineMedium,
      fontWeight = FontWeight.Bold,
      color = color,
      textAlign = TextAlign.Center,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
