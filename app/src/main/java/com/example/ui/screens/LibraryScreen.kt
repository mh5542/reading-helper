package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PracticeMode
import com.example.ui.components.ResumeSessionBanner
import com.example.ui.components.ThemedCard
import com.example.ui.theme.HeaderVariant
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.viewmodel.MainUiState

@Composable
fun LibraryScreen(
  state: MainUiState,
  onOpenFolders: () -> Unit,
  onOpenThemes: () -> Unit,
  onOpenAiHelper: () -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenImportTab: () -> Unit,
  onStartPractice: (PracticeMode) -> Unit,
  onOpenMemorize: () -> Unit,
  onOpenExam: () -> Unit,
  onResumePausedSession: () -> Unit,
  onDiscardPausedSession: () -> Unit,
  onDismissBanner: () -> Unit,
  onOnlineDownload: () -> Unit = {},
  onOnlineSync: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val scoped = state.scopedQuestions
  val kids = state.folderChildren
  val isRoot = state.currentPath.isEmpty()
  val unseenCount = scoped.count { !it.seen }
  val wrongCount = scoped.count { it.isWrong }
  val masteredCount = scoped.count { it.memorized == 1 }

  LazyColumn(
    modifier = modifier.fillMaxWidth().testTag("library_lazy_column"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Status or Empty Feedback Banner
    val bannerMsg = state.emptySessionMessage ?: state.statusBanner
    if (!bannerMsg.isNullOrBlank()) {
      item {
        ThemedCard(
          containerColor = spec.semantic.tint,
          borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
          onClick = onDismissBanner,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = bannerMsg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "Dismiss",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(start = 8.dp),
            )
          }
        }
      }
    }

    // Hero Header Card (morphs with theme's HeaderVariant)
    item {
      LibraryHeroHeader(
        title = if (isRoot) "Study Library" else state.currentPath.last(),
        subtitle =
          buildString {
            append("${scoped.size} questions")
            if (kids.isNotEmpty()) {
              append(" · ${kids.size} ${if (kids.size == 1) "folder" else "folders"}")
            }
            if (scoped.isNotEmpty()) {
              append(" · $masteredCount memorized")
            }
          },
        themeName = spec.name,
        onOpenThemes = onOpenThemes,
        onOpenAiHelper = onOpenAiHelper,
        onOpenVoiceStudio = onOpenVoiceStudio,
        onOpenSettings = onOpenSettings,
      )
    }

    // Active Scope Card — lets user see selected folder/file and switch via Folders tab
    item {
      ThemedCard(
        onClick = onOpenFolders,
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = spec.semantic.borderSubtle,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.fillMaxWidth().testTag("study_active_scope_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(spec.semantic.tint),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Folder,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Selected Folder / File",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                if (isRoot) "All Library (${scoped.size} questions)"
                else state.currentPath.joinToString(" › "),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Surface(
            modifier =
              Modifier.heightIn(min = 36.dp)
                .clip(RoundedCornerShape(spec.layout.buttonCornerRadius))
                .clickable(onClick = onOpenFolders)
                .testTag("study_change_folder_btn"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
            color = spec.semantic.tint,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "Folders",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }
    }

    // Resume Paused Session Banner
    val paused = state.pausedSession
    if (paused != null) {
      item {
        ResumeSessionBanner(
          snapshot = paused,
          onResume = onResumePausedSession,
          onDiscard = onDiscardPausedSession,
        )
      }
    }

    if (scoped.isEmpty()) {
      item {
        OnlineLibrarySyncCard(
          state = state,
          onOnlineDownload = onOnlineDownload,
          onOnlineSync = onOnlineSync,
        )
      }
    }

    // Clean Study Dashboard or Empty State
    if (scoped.isNotEmpty()) {
      item {
        Text(
          text = "STUDY MODES",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StudyTile(
              icon = Icons.Filled.AutoAwesome,
              title = "New Questions",
              subtitle = "$unseenCount unseen",
              dimmed = unseenCount == 0,
              onClick = { onStartPractice(PracticeMode.NEW) },
              modifier = Modifier.weight(1f).testTag("tile_new_questions"),
            )
            StudyTile(
              icon = Icons.Filled.Layers,
              title = "Memorize",
              subtitle = "Recall flashcards",
              dimmed = false,
              onClick = onOpenMemorize,
              modifier = Modifier.weight(1f).testTag("tile_memorize"),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StudyTile(
              icon = Icons.Filled.Checklist,
              title = "MCQ Type",
              subtitle = "Listen & choose",
              dimmed = false,
              onClick = { onStartPractice(PracticeMode.ALL) },
              modifier = Modifier.weight(1f).testTag("tile_mcq_type"),
            )
            StudyTile(
              icon = Icons.Filled.ErrorOutline,
              title = "Wrong Questions",
              subtitle = "$wrongCount to review",
              dimmed = wrongCount == 0,
              onClick = { onStartPractice(PracticeMode.WRONG) },
              modifier = Modifier.weight(1f).testTag("tile_wrong_questions"),
            )
          }

          // Full-width Hero Exam Tile
          ThemedCard(
            onClick = onOpenExam,
            containerColor = spec.semantic.tint,
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth().testTag("tile_take_exam"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Timer,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimary,
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Take an Exam",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Full test · Random · By category · Negative marking",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      item {
        OnlineLibrarySyncCard(
          state = state,
          onOnlineDownload = onOnlineDownload,
          onOnlineSync = onOnlineSync,
        )
      }
    } else {
      item {
        ThemedCard(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(56.dp)
                  .clip(CircleShape)
                  .background(spec.semantic.tint),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
              )
            }
            Text(
              text = if (isRoot) "Your library is empty" else "No questions in this folder",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text =
                if (isRoot) {
                  "উপরে থেকে এক ক্লিকেই অনলাইন ডাউনলোড করুন, অথবা Import ট্যাব থেকে ফোন মেমোরির ফোল্ডার/JSON যুক্ত করুন।"
                } else {
                  "Choose another folder or file from the Folders tab, or import questions into this topic."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = if (isRoot) onOpenImportTab else onOpenFolders,
                modifier = Modifier.heightIn(min = 48.dp).testTag("empty_go_import_btn"),
                shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
              ) {
                Text(if (isRoot) "Import Questions" else "Browse Folders")
              }
              OutlinedButton(
                onClick = onOpenAiHelper,
                modifier = Modifier.heightIn(min = 48.dp).testTag("empty_ai_guide_btn"),
                shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
              ) {
                Text("AI JSON Guide")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun OnlineLibrarySyncCard(
  state: MainUiState,
  onOnlineDownload: () -> Unit,
  onOnlineSync: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  val isBusy = state.isOnlineDownloading || state.isOnlineSyncing
  ThemedCard(
    containerColor =
      if (state.onlineLibraryEnabled) spec.semantic.tint else MaterialTheme.colorScheme.surface,
    borderColor =
      if (state.onlineLibraryEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
      else spec.semantic.borderSubtle,
    modifier = Modifier.fillMaxWidth().testTag("online_library_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(spec.semantic.tint),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.CloudDownload,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(21.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "অনলাইন লাইব্রেরি",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text =
            state.onlineLibraryStatusMessage
              ?: "সরাসরি গুগল ড্রাইভ যুক্ত আছে। ক্লিক করলেই প্রশ্ন ও অডিও ডাউনলোড শুরু হবে; নতুন ফাইল এলে সিনক্রোনাইজ করুন।",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(Modifier.height(12.dp))
    Button(
      onClick = onOnlineDownload,
      enabled = !isBusy && !state.isImporting,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("online_download_btn"),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
    ) {
      if (state.isOnlineDownloading) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text("ডাউনলোড হচ্ছে…")
      } else {
        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("অনলাইন থেকে ডাউনলোড করুন")
      }
    }
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(
      onClick = onOnlineSync,
      enabled = !isBusy && !state.isImporting,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("online_sync_btn"),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
    ) {
      if (state.isOnlineSyncing) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text("সিনক্রোনাইজ হচ্ছে…")
      } else {
        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("সিনক্রোনাইজ")
      }
    }
  }
}

@Composable
private fun LibraryHeroHeader(
  title: String,
  subtitle: String,
  themeName: String,
  onOpenThemes: () -> Unit,
  onOpenAiHelper: () -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current

  when (spec.layout.headerVariant) {
    HeaderVariant.HERO_GRADIENT,
    HeaderVariant.CYBER_GRID -> {
      val shape = RoundedCornerShape(spec.layout.cardCornerRadius)
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(shape)
            .background(
              Brush.linearGradient(listOf(spec.semantic.heroStart, spec.semantic.heroEnd))
            )
            .padding(18.dp)
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "MCQ TRAINER",
              style = MaterialTheme.typography.labelMedium,
              color = Color.White.copy(alpha = 0.85f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                modifier =
                  Modifier.heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenThemes)
                    .testTag("header_theme_chip"),
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.16f),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Palette,
                    contentDescription = "Themes",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = themeName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Surface(
                modifier =
                  Modifier.size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenVoiceStudio)
                    .testTag("header_voice_btn"),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.RecordVoiceOver,
                    contentDescription = "Voice Studio settings",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                  )
                }
              }
              Surface(
                modifier =
                  Modifier.size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSettings)
                    .testTag("header_settings_btn"),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                  )
                }
              }
              Surface(
                modifier =
                  Modifier.size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenAiHelper)
                    .testTag("header_info_btn"),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "JSON format and AI prompt",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                  )
                }
              }
            }
          }
          Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f),
          )
        }
      }
    }

    HeaderVariant.BRUTALIST_BLOCK -> {
      ThemedCard(
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outline,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "MCQ TRAINER // PRO",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              modifier =
                Modifier.clip(RoundedCornerShape(4.dp))
                  .clickable(onClick = onOpenThemes)
                  .testTag("header_theme_chip"),
              shape = RoundedCornerShape(4.dp),
              color = spec.semantic.tint,
              border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            ) {
              Text(
                text = themeName.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
            Surface(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .clickable(onClick = onOpenVoiceStudio)
                  .testTag("header_voice_btn"),
              shape = RoundedCornerShape(4.dp),
              color = spec.semantic.tint,
              border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.RecordVoiceOver,
                  contentDescription = "Voice Studio settings",
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
            Surface(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .clickable(onClick = onOpenSettings)
                  .testTag("header_settings_btn"),
              shape = RoundedCornerShape(4.dp),
              color = spec.semantic.tint,
              border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.Settings,
                  contentDescription = "Settings",
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
            Surface(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .clickable(onClick = onOpenAiHelper)
                  .testTag("header_info_btn"),
              shape = RoundedCornerShape(4.dp),
              color = MaterialTheme.colorScheme.primary,
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.Info,
                  contentDescription = "JSON format and AI prompt",
                  tint = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
          }
        }
        Spacer(Modifier.height(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.displaySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    HeaderVariant.EDITORIAL_SERIF,
    HeaderVariant.CLEAN_MINIMAL -> {
      Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "MCQ TRAINER",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              modifier =
                Modifier.clip(RoundedCornerShape(20.dp))
                  .clickable(onClick = onOpenThemes)
                  .testTag("header_theme_chip"),
              shape = RoundedCornerShape(20.dp),
              color = spec.semantic.tint,
              border = BorderStroke(1.dp, spec.semantic.borderSubtle),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Palette,
                  contentDescription = "Themes",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = themeName,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Surface(
              modifier =
                Modifier.size(34.dp)
                  .clip(CircleShape)
                  .clickable(onClick = onOpenVoiceStudio)
                  .testTag("header_voice_btn"),
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, spec.semantic.borderSubtle),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.RecordVoiceOver,
                  contentDescription = "Voice Studio settings",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
            Surface(
              modifier =
                Modifier.size(34.dp)
                  .clip(CircleShape)
                  .clickable(onClick = onOpenSettings)
                  .testTag("header_settings_btn"),
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, spec.semantic.borderSubtle),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.Settings,
                  contentDescription = "Settings",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
            Surface(
              modifier =
                Modifier.size(34.dp)
                  .clip(CircleShape)
                  .clickable(onClick = onOpenAiHelper)
                  .testTag("header_info_btn"),
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, spec.semantic.borderSubtle),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.Info,
                  contentDescription = "JSON format and AI prompt",
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
          }
        }
        Text(
          text = title,
          style = MaterialTheme.typography.displaySmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AnimatedVisibility(visible = spec.layout.headerVariant == HeaderVariant.EDITORIAL_SERIF) {
          HorizontalDivider(
            modifier = Modifier.padding(top = 6.dp),
            thickness = 1.5.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
          )
        }
      }
    }
  }
}

@Composable
private fun StudyTile(
  icon: ImageVector,
  title: String,
  subtitle: String,
  dimmed: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  ThemedCard(
    onClick = onClick,
    modifier = modifier.alpha(if (dimmed) 0.58f else 1f),
    contentPadding = PaddingValues(14.dp),
  ) {
    Box(
      modifier =
        Modifier.size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(spec.semantic.tint),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(21.dp),
      )
    }
    Spacer(Modifier.height(10.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
