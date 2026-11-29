package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActiveSessionSnapshot
import com.example.ui.theme.CardVariant
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.theme.MonoTelemetryFamily
import com.example.ui.theme.NavBarVariant
import com.example.ui.viewmodel.AppScreen

@Composable
fun ThemedCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  borderColor: Color? = null,
  contentPadding: androidx.compose.foundation.layout.PaddingValues =
    androidx.compose.foundation.layout.PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  val layout = spec.layout
  val shape = RoundedCornerShape(layout.cardCornerRadius)
  val effectiveBorder = borderColor ?: spec.semantic.borderSubtle

  when (layout.cardVariant) {
    CardVariant.BRUTALIST_OFFSET -> {
      val shadowOffset = layout.brutalistShadowOffset
      Box(modifier = modifier.padding(end = shadowOffset, bottom = shadowOffset)) {
        Box(
          modifier =
            Modifier.matchParentSize()
              .offset(x = shadowOffset, y = shadowOffset)
              .background(MaterialTheme.colorScheme.outline, shape)
        )
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .clip(shape)
              .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
          shape = shape,
          color = containerColor,
          border = BorderStroke(layout.cardBorderWidth, effectiveBorder),
        ) {
          Column(modifier = Modifier.padding(contentPadding), content = content)
        }
      }
    }
    CardVariant.GRADIENT_GLASS -> {
      val glassBrush =
        Brush.verticalGradient(
          colors =
            listOf(
              containerColor.copy(alpha = 0.96f),
              MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            )
        )
      Box(
        modifier =
          modifier
            .clip(shape)
            .background(glassBrush, shape)
            .border(layout.cardBorderWidth, effectiveBorder, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
      }
    }
    CardVariant.ELEVATED_SOFT -> {
      Surface(
        modifier =
          modifier
            .shadow(
              elevation = layout.cardElevation,
              shape = shape,
              ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
              spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            )
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
        border = BorderStroke(layout.cardBorderWidth, effectiveBorder.copy(alpha = 0.7f)),
      ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
      }
    }
    CardVariant.EDITORIAL_FLAT,
    CardVariant.CRISP_OUTLINED -> {
      Surface(
        modifier =
          modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
        border = BorderStroke(layout.cardBorderWidth, effectiveBorder),
        tonalElevation = layout.cardElevation,
      ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
      }
    }
  }
}

enum class OptionVisualState {
  NORMAL,
  SELECTED,
  CORRECT,
  INCORRECT,
}

@Composable
fun ThemedOptionCard(
  indexLabel: String,
  text: String,
  state: OptionVisualState,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val spec = LocalAppThemeSpec.current
  val shape = RoundedCornerShape(spec.layout.optionCornerRadius)

  val targetBg =
    when (state) {
      OptionVisualState.NORMAL -> MaterialTheme.colorScheme.surface
      OptionVisualState.SELECTED -> spec.semantic.tint
      OptionVisualState.CORRECT -> spec.semantic.successContainer
      OptionVisualState.INCORRECT -> spec.semantic.dangerContainer
    }
  val targetBorder =
    when (state) {
      OptionVisualState.NORMAL -> spec.semantic.borderSubtle
      OptionVisualState.SELECTED -> MaterialTheme.colorScheme.primary
      OptionVisualState.CORRECT -> spec.semantic.success
      OptionVisualState.INCORRECT -> spec.semantic.danger
    }
  val badgeBg =
    when (state) {
      OptionVisualState.NORMAL -> MaterialTheme.colorScheme.surfaceVariant
      OptionVisualState.SELECTED -> MaterialTheme.colorScheme.primary
      OptionVisualState.CORRECT -> spec.semantic.success
      OptionVisualState.INCORRECT -> spec.semantic.danger
    }
  val badgeFg =
    when (state) {
      OptionVisualState.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
      OptionVisualState.SELECTED -> MaterialTheme.colorScheme.onPrimary
      OptionVisualState.CORRECT -> spec.semantic.onSuccess
      OptionVisualState.INCORRECT -> spec.semantic.onDanger
    }

  val animatedBg by
    animateColorAsState(
      targetValue = targetBg,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "optBg",
    )
  val animatedBorder by
    animateColorAsState(
      targetValue = targetBorder,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "optBorder",
    )
  val borderWidth =
    if (state != OptionVisualState.NORMAL || spec.layout.cardVariant == CardVariant.BRUTALIST_OFFSET)
      2.dp
    else spec.layout.cardBorderWidth

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .clip(shape)
        .clickable(enabled = enabled, onClick = onClick),
    shape = shape,
    color = animatedBg,
    border = BorderStroke(borderWidth, animatedBorder),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(32.dp)
            .clip(RoundedCornerShape(if (spec.layout.cardVariant == CardVariant.BRUTALIST_OFFSET) 4.dp else 10.dp))
            .background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = indexLabel,
          style = MaterialTheme.typography.labelLarge,
          color = badgeFg,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun ThemedTopBar(
  title: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  backTag: String = "top_back_button",
  trailing: @Composable RowScope.() -> Unit = {},
) {
  val spec = LocalAppThemeSpec.current
  val iconBtnShape = RoundedCornerShape(spec.layout.buttonCornerRadius)

  Row(
    modifier = modifier.fillMaxWidth().padding(bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      modifier =
        Modifier.size(48.dp).clip(iconBtnShape).clickable(onClick = onBack).testTag(backTag),
      shape = iconBtnShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(spec.layout.cardBorderWidth, spec.semantic.borderSubtle),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back",
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      content = trailing,
    )
  }
}

@Composable
fun ThemedBottomNavBar(
  currentScreen: AppScreen,
  onSelectTab: (AppScreen) -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val items =
    listOf(
      Triple(AppScreen.LIBRARY, "Library", Pair(Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook)),
      Triple(AppScreen.FOLDERS, "Folders", Pair(Icons.Filled.Folder, Icons.Outlined.Folder)),
      Triple(AppScreen.AUDIO, "Audio", Pair(Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq)),
      Triple(AppScreen.IMPORT, "Import", Pair(Icons.Filled.PostAdd, Icons.Outlined.PostAdd)),
      Triple(AppScreen.THEMES, "Themes", Pair(Icons.Filled.Palette, Icons.Outlined.Palette)),
      Triple(AppScreen.BACKUP, "Backup", Pair(Icons.Filled.Archive, Icons.Outlined.Archive)),
    )

  when (spec.layout.navBarVariant) {
    NavBarVariant.FLOATING_PILL,
    NavBarVariant.GLASS_CAPSULE -> {
      val shape = RoundedCornerShape(28.dp)
      val bgColor =
        if (spec.layout.navBarVariant == NavBarVariant.GLASS_CAPSULE)
          MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
        else MaterialTheme.colorScheme.surface
      Box(
        modifier =
          modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          modifier =
            Modifier.widthIn(max = 600.dp)
              .fillMaxWidth()
              .shadow(
                elevation = if (spec.isDark) 12.dp else 8.dp,
                shape = shape,
                ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
              ),
          shape = shape,
          color = bgColor,
          border = BorderStroke(1.dp, spec.semantic.borderSubtle),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            items.forEach { (screen, label, icons) ->
              val selected = currentScreen == screen
              PillNavItem(
                label = label,
                icon = if (selected) icons.first else icons.second,
                selected = selected,
                onClick = { onSelectTab(screen) },
                modifier = Modifier.weight(1f).testTag("nav_${screen.name.lowercase()}"),
              )
            }
          }
        }
      }
    }

    NavBarVariant.BRUTALIST_BAR -> {
      Box(
        modifier =
          modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
          Box(
            modifier =
              Modifier.matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
          )
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(3.dp),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              items.forEach { (screen, label, icons) ->
                val selected = currentScreen == screen
                Box(
                  modifier =
                    Modifier.weight(1f)
                      .heightIn(min = 52.dp)
                      .clip(RoundedCornerShape(4.dp))
                      .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                      )
                      .clickable { onSelectTab(screen) }
                      .testTag("nav_${screen.name.lowercase()}"),
                  contentAlignment = Alignment.Center,
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 2.dp),
                  ) {
                    Icon(
                      imageVector = if (selected) icons.first else icons.second,
                      contentDescription = label,
                      tint =
                        if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.size(19.dp),
                    )
                    Text(
                      text = label.uppercase(),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color =
                        if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    NavBarVariant.MINIMAL_LINE,
    NavBarVariant.CRISP_DOCKED -> {
      Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (spec.layout.navBarVariant == NavBarVariant.CRISP_DOCKED) 3.dp else 0.dp,
      ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
          HorizontalDivider(color = spec.semantic.borderSubtle, thickness = 1.dp)
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            items.forEach { (screen, label, icons) ->
              val selected = currentScreen == screen
              PillNavItem(
                label = label,
                icon = if (selected) icons.first else icons.second,
                selected = selected,
                onClick = { onSelectTab(screen) },
                modifier = Modifier.weight(1f).testTag("nav_${screen.name.lowercase()}"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PillNavItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val indicatorBg by
    animateColorAsState(
      targetValue = if (selected) spec.semantic.tint else Color.Transparent,
      label = "navPill",
    )
  val contentColor =
    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

  Column(
    modifier =
      modifier
        .heightIn(min = 52.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(indicatorBg)
        .clickable(onClick = onClick)
        .padding(horizontal = 2.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = contentColor,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = contentColor,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun ResumeSessionBanner(
  snapshot: ActiveSessionSnapshot,
  onResume: () -> Unit,
  onDiscard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val modeLabel =
    when (snapshot.type) {
      "EXAM" -> "Paused Timed Exam"
      "MEMORIZE" -> "Paused Memorize Deck"
      else -> "Paused MCQ Practice"
    }
  val progressText =
    "Question ${snapshot.currentIndex + 1} of ${snapshot.questionIds.size}"

  ThemedCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = spec.semantic.tint,
    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = "Resume",
          tint = MaterialTheme.colorScheme.onPrimary,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = modeLabel,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "$progressText · Saved safely in cache",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = onResume,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("resume_session_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Resume")
      }
      OutlinedButton(
        onClick = onDiscard,
        modifier = Modifier.heightIn(min = 48.dp).testTag("discard_paused_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Discard")
      }
    }
  }
}

@Composable
fun ExitAppConfirmDialog(
  onStay: () -> Unit,
  onConfirmExit: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  AlertDialog(
    onDismissRequest = onStay,
    icon = {
      Icon(
        imageVector = Icons.Filled.Shield,
        contentDescription = "Exit safety guard",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "Exit MCQ Trainer?",
        style = MaterialTheme.typography.headlineMedium,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "আপনি কি সত্যিই অ্যাপটি থেকে বের হয়ে যেতে চান?",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            "All imported questions, study history, and theme preferences remain safely cached on your device.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onStay,
        modifier = Modifier.heightIn(min = 48.dp).testTag("stay_in_app_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Stay in App")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onConfirmExit,
        modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_exit_app_btn"),
        colors = ButtonDefaults.textButtonColors(contentColor = spec.semantic.danger),
      ) {
        Text("Exit App")
      }
    },
  )
}

@Composable
fun SessionExitGuardDialog(
  isExam: Boolean,
  onContinue: () -> Unit,
  onPauseAndSave: () -> Unit,
  onSubmitExamNow: (() -> Unit)? = null,
  onDiscard: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  AlertDialog(
    onDismissRequest = onContinue,
    icon = {
      Icon(
        imageVector = Icons.Filled.WarningAmber,
        contentDescription = "Active session protection",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = if (isExam) "Active Exam Protected" else "Active Practice Protected",
        style = MaterialTheme.typography.headlineMedium,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            if (isExam) {
              "আপনি এখন একটি পরীক্ষা দিচ্ছেন। বের হয়ে গেলে আপনার উত্তর ও সময় নষ্ট হবে না — চাইলে সেভ করে রাখতে পারেন।"
            } else {
              "আপনার প্র্যাকটিস সেশন চলছে। বের হয়ে যাওয়ার আগে সিদ্ধান্ত নিশ্চিত করুন।"
            },
          style = MaterialTheme.typography.bodyLarge,
        )
        Button(
          onClick = onContinue,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("continue_session_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text(if (isExam) "Continue Exam" else "Continue Practice")
        }
        FilledTonalButton(
          onClick = onPauseAndSave,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pause_session_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Save & Pause to Library")
        }
        if (isExam && onSubmitExamNow != null) {
          OutlinedButton(
            onClick = onSubmitExamNow,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_exam_guard_btn"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          ) {
            Text("Submit & Grade Exam Now")
          }
        }
        TextButton(
          onClick = onDiscard,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("discard_session_btn"),
          colors = ButtonDefaults.textButtonColors(contentColor = spec.semantic.danger),
        ) {
          Text("End & Discard Session")
        }
      }
    },
    confirmButton = {},
  )
}

@Composable
fun DeleteFolderDialog(
  folderName: String,
  questionCount: Int,
  onCancel: () -> Unit,
  onConfirm: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text("Remove '$folderName'?") },
    text = {
      Text("This will permanently remove $questionCount question(s) inside this folder from local cache.")
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = spec.semantic.danger,
            contentColor = spec.semantic.onDanger,
          ),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Remove")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel")
      }
    },
  )
}

object AiPromptConstants {
  const val AI_PROMPT =
    "এই ছবি/পাতা থেকে সব MCQ বের করো। প্রতিটির জন্য question (প্রশ্ন), options (৪টি অপশনের তালিকা), answer (সঠিক অপশনের নম্বর, ০ থেকে শুরু) এবং explanation (সংক্ষিপ্ত ব্যাখ্যা) দাও। শুধু JSON array আউটপুট দাও, অন্য কিছু নয়। বইয়ে উত্তর না থাকলে নিজে সমাধান করে দিয়ো। উদাহরণ: [{\"question\":\"...\",\"options\":[\"ক\",\"খ\",\"গ\",\"ঘ\"],\"answer\":0,\"explanation\":\"...\"}]"

  const val SAMPLE_JSON =
    "[\n  {\n    \"question\": \"প্রশ্ন এখানে?\",\n    \"options\": [\"ক\", \"খ\", \"গ\", \"ঘ\"],\n    \"answer\": 0,\n    \"explanation\": \"সংক্ষিপ্ত ব্যাখ্যা\"\n  }\n]"
}

fun copyToClipboard(context: Context, label: String, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun openExternalUrl(context: Context, url: String) {
  runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    context.startActivity(intent)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHelperBottomSheet(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val spec = LocalAppThemeSpec.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var copiedPrompt by remember { mutableStateOf(false) }
  var copiedFormat by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Create JSON with AI",
          style = MaterialTheme.typography.headlineMedium,
        )
        IconButton(onClick = onDismiss) {
          Icon(Icons.Filled.Close, contentDescription = "Close")
        }
      }
      Text(
        text =
          "Copy the prompt below, send it with your book-page photos or PDF to any AI, and import the JSON answer as a file or paste it directly.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = {
          copyToClipboard(context, "AI Prompt", AiPromptConstants.AI_PROMPT)
          copiedPrompt = true
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(if (copiedPrompt) "Prompt Copied!" else "Copy AI Prompt")
      }
      OutlinedButton(
        onClick = {
          copyToClipboard(context, "JSON Sample", AiPromptConstants.SAMPLE_JSON)
          copiedFormat = true
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text(if (copiedFormat) "JSON Format Copied!" else "Copy JSON Format Only")
      }

      Text(
        text = "OPEN AN AI TOOL",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = {
            openExternalUrl(
              context,
              "https://claude.ai/new?q=${Uri.encode(AiPromptConstants.AI_PROMPT)}",
            )
          },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Claude")
        }
        OutlinedButton(
          onClick = { openExternalUrl(context, "https://chatgpt.com/") },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("ChatGPT")
        }
        OutlinedButton(
          onClick = { openExternalUrl(context, "https://gemini.google.com/app") },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Gemini")
        }
      }

      Text(
        text = "JSON FORMAT",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
      )
      ThemedCard(containerColor = MaterialTheme.colorScheme.surface) {
        Text(
          text = AiPromptConstants.SAMPLE_JSON,
          style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoTelemetryFamily),
        )
      }
      Text(
        text =
          "answer is the 0-based index of the correct option (0 = first, 1 = second, 2 = third, 3 = fourth). Name files by topic, e.g. Bangla/Grammar/Sandhi.json.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
