package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.BatchAudioScope
import com.example.audio.BatchDownloadState
import com.example.audio.BatchVoiceMode
import com.example.audio.DownloadsAudioExporter
import com.example.data.model.FolderSummary
import com.example.ui.components.ElevenLabsApiKeyManagerCard
import com.example.ui.components.ElevenLabsVoiceAndModelCard
import com.example.ui.components.GeminiApiKeyManagerCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.viewmodel.MainUiState

private val AUDIO_GEMINI_INTERVAL_PRESETS = listOf(5, 10, 15, 21, 30, 45)
private val AUDIO_ELEVENLABS_INTERVAL_PRESETS = listOf(2, 3, 5, 10, 15, 21)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioScreen(
  state: MainUiState,
  downloadState: BatchDownloadState,
  offlineVoiceSummary: String,
  previewingElevenLabsVoiceId: String? = null,
  isPreviewSynthesizing: Boolean = false,
  isPreviewPlaying: Boolean = false,
  voicePreviewError: String? = null,
  onEnterAudioFolder: (String) -> Unit,
  onAudioBreadcrumbClick: (Int) -> Unit,
  onClearExternalAudioTarget: () -> Unit,
  onPickExternalJsonFile: () -> Unit,
  onSelectMode: (BatchVoiceMode) -> Unit,
  onSelectScope: (BatchAudioScope) -> Unit = {},
  onAddApiKey: (label: String, key: String) -> Unit,
  onSelectApiKey: (String) -> Unit,
  onDeleteApiKey: (String) -> Unit,
  onToggleAutoRotateApiKey: (Boolean) -> Unit,
  onChangeGeminiInterval: (Int) -> Unit,
  onAddElevenLabsApiKey: (label: String, key: String) -> Unit,
  onSelectElevenLabsApiKey: (String) -> Unit,
  onDeleteElevenLabsApiKey: (String) -> Unit,
  onToggleAutoRotateElevenLabsKey: (Boolean) -> Unit,
  onSelectElevenLabsVoiceId: (String) -> Unit,
  onSelectElevenLabsModelId: (String) -> Unit,
  onPreviewElevenLabsVoice: (voiceId: String, label: String) -> Unit = { _, _ -> },
  onStopVoicePreview: () -> Unit = {},
  onChangeElevenLabsInterval: (Int) -> Unit,
  onStartDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onOpenSettings: () -> Unit,
  onPickAudioSyncFolder: () -> Unit = {},
  onRefreshAudioFolderSync: () -> Unit = {},
  hasDownloadFolderPermission: Boolean = false,
  onOnlineDownload: () -> Unit = {},
  onOnlineSync: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val voiceSettings = state.voiceSettings
  val externalTarget = state.externalAudioTarget
  val effectiveTarget = state.effectiveAudioTarget
  val childFolders = state.audioFolderChildren
  val isRoot = state.audioBrowserPath.isEmpty()

  LazyColumn(
    modifier = modifier.fillMaxWidth().testTag("audio_lazy_column"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Header row with Voice Studio & Settings quick access
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Batch Audio Download",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "যেকোনো ফোল্ডার বা JSON ফাইলের MCQ ও ফ্ল্যাশকার্ড অডিও একসাথে Downloads ফোল্ডারে সেভ করুন।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(
            onClick = onOpenVoiceStudio,
            modifier = Modifier.testTag("audio_voice_studio_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.RecordVoiceOver,
              contentDescription = "Voice Studio",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("audio_settings_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.Settings,
              contentDescription = "Settings",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Practice Auto-Download Permission indicator pill
    item {
      val autoSaveOn = voiceSettings.autoDownloadAudioInPractice
      ThemedCard(
        onClick = onOpenSettings,
        containerColor = if (autoSaveOn) spec.semantic.tint else MaterialTheme.colorScheme.surface,
        borderColor = spec.semantic.borderSubtle,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth().testTag("audio_practice_perm_pill"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (autoSaveOn) "প্র্যাকটিসে অটো-ডাউনলোড: চালু (ON)"
                else "প্র্যাকটিসে অটো-ডাউনলোড: বন্ধ (OFF)",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (autoSaveOn) "প্র্যাকটিস করলে নতুন শোনা অডিও সেভ হবে · Settings থেকে বদলান"
                else "প্র্যাকটিসে লাইভ গুগল ভয়েস চলবে, কোনো অডিও সেভ বা কোটা খরচ হবে না · Settings",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = "Open Settings",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    // External JSON picker
    item {
      OutlinedButton(
        onClick = onPickExternalJsonFile,
        enabled = !downloadState.isRunning,
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("batch_pick_json_file_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("ফোন স্টোরেজ থেকে .json ফাইল বেছে নিন")
      }
    }

    // Previously Downloaded Audio Folder Sync Card (reinstall recovery & auto-sync)
    item {
      AudioFolderSyncCard(
        persistedAudioFolderUri = state.persistedAudioFolderUri,
        isSyncing = state.isSyncingAudioFolder,
        syncResult = state.audioSyncResult,
        syncMessage = state.audioSyncStatusMessage,
        isBusy = downloadState.isRunning,
        onPickSyncFolder = onPickAudioSyncFolder,
        onRefreshSync = onRefreshAudioFolderSync,
      )
    }

    // Direct Pre-Connected Google Drive Online Library Sync Card (zero API key)
    item {
      AudioDriveSyncCard(
        onlineLibraryEnabled = state.onlineLibraryEnabled,
        isOnlineDownloading = state.isOnlineDownloading,
        isOnlineSyncing = state.isOnlineSyncing || state.isSyncingDriveAudio,
        progressCompleted = state.onlineProgressCompleted,
        progressTotal = state.onlineProgressTotal,
        progressLabel = state.onlineProgressLabel,
        hasDownloadFolderPermission = hasDownloadFolderPermission,
        driveError = state.driveAudioSyncError,
        statusMessage = state.onlineLibraryStatusMessage,
        isBusy = downloadState.isRunning,
        onOnlineDownload = onOnlineDownload,
        onOnlineSync = onOnlineSync,
      )
    }

    // Selected Target Card & Hierarchical Folder Browser
    if (externalTarget != null) {
      item {
        val dest = DownloadsAudioExporter.displayLocation(externalTarget.title)
        val (syncedClips, totalClips) =
          state.syncedClipProgressForScope(externalTarget.questions, state.selectedBatchScope)
        ThemedCard(
          containerColor = spec.semantic.tint,
          borderColor = MaterialTheme.colorScheme.primary,
          modifier = Modifier.fillMaxWidth().testTag("audio_external_target_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = externalTarget.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text =
                  "${externalTarget.questions.size} টি প্রশ্ন (${state.selectedBatchScope.label}) → $dest",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (syncedClips > 0) {
                Text(
                  text = "সিঙ্ক করা অডিও: $syncedClips / $totalClips টি ক্লিপ অফলাইনে রেডি",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = spec.semantic.success,
                  modifier = Modifier.testTag("audio_external_synced_badge"),
                )
              }
            }
            if (!downloadState.isRunning) {
              FilledTonalButton(
                onClick = onClearExternalAudioTarget,
                modifier = Modifier.heightIn(min = 38.dp).testTag("audio_clear_external_btn"),
              ) {
                Text("Folders", style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }
      }
    } else {
      // Breadcrumbs matching Library/Folders hierarchy
      item {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = { onAudioBreadcrumbClick(-1) },
            enabled = !downloadState.isRunning,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 40.dp).testTag("audio_breadcrumb_root"),
          ) {
            Text(
              text = "All Folders",
              fontWeight = if (isRoot) FontWeight.Bold else FontWeight.SemiBold,
            )
          }
          state.audioBrowserPath.forEachIndexed { idx, segment ->
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
            TextButton(
              onClick = { onAudioBreadcrumbClick(idx) },
              enabled = !downloadState.isRunning,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              modifier = Modifier.heightIn(min = 40.dp).testTag("audio_breadcrumb_$idx"),
            ) {
              Text(
                text = segment,
                fontWeight =
                  if (idx == state.audioBrowserPath.lastIndex) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }

      // Current Selected Target Summary Card
      item {
        if (effectiveTarget != null) {
          val dest = DownloadsAudioExporter.displayLocation(effectiveTarget.title)
          val (syncedClips, totalClips) =
            state.syncedClipProgressForScope(effectiveTarget.questions, state.selectedBatchScope)
          ThemedCard(
            containerColor = spec.semantic.tint,
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth().testTag("audio_selected_target_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "নির্বাচিত ফোল্ডার: ${effectiveTarget.title}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text =
                    "${effectiveTarget.questions.size} টি প্রশ্ন (${state.selectedBatchScope.label}) → $dest",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                if (syncedClips > 0) {
                  Text(
                    text = "সিঙ্ক করা অডিও: $syncedClips / $totalClips টি ক্লিপ অফলাইনে রেডি",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = spec.semantic.success,
                    modifier = Modifier.testTag("audio_target_synced_badge"),
                  )
                }
              }
            }
          }
        } else {
          ThemedCard(containerColor = spec.semantic.tint) {
            Text(
              text =
                "লাইব্রেরিতে এখনো কোনো প্রশ্ন ইমপোর্ট করা হয়নি। উপরে 'ফোন স্টোরেজ থেকে .json ফাইল বেছে নিন' বাটনে ট্যাপ করে সরাসরি যেকোনো JSON ফাইলের অডিও ডাউনলোড করতে পারেন।",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      }

      // Immediate child folders ONLY (hierarchical drill-down)
      if (childFolders.isNotEmpty()) {
        item {
          Text(
            text = "SUBFOLDERS & FILES (${childFolders.size})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(childFolders, key = { it.name }) { folder ->
          val (fSynced, fTotal) =
            state.syncedClipProgressForChildFolderInScope(folder.name, state.selectedBatchScope)
          AudioChildFolderRow(
            folder = folder,
            syncedClips = fSynced,
            totalClips = fTotal,
            enabled = !downloadState.isRunning,
            onClick = { onEnterAudioFolder(folder.name) },
          )
        }
      }
    }

    // Audio Content Scope Selector (All MCQ + Flashcard, Flashcard Only, MCQ Only)
    item {
      Text(
        text = "অডিও ধরন বেছে নিন (MCQ / ফ্ল্যাশকার্ড)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(6.dp))
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          BatchAudioScope.entries.forEach { scope ->
            val selected = state.selectedBatchScope == scope
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(enabled = !downloadState.isRunning) { onSelectScope(scope) }
                  .padding(vertical = 4.dp)
                  .testTag("batch_scope_${scope.name.lowercase()}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              RadioButton(
                selected = selected,
                onClick = if (!downloadState.isRunning) ({ onSelectScope(scope) }) else null,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = scope.label,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = scope.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // Strict Manual 3-Mode Voice Selector (Natural HD, Gemini Human AI, ElevenLabs AI)
    item {
      Text(
        text = "ভয়েস মোড বেছে নিন (ম্যানুয়াল)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(6.dp))
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          BatchVoiceMode.entries.forEach { mode ->
            val selected = state.selectedBatchMode == mode
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(enabled = !downloadState.isRunning) { onSelectMode(mode) }
                  .padding(vertical = 4.dp)
                  .testTag("batch_mode_${mode.name.lowercase()}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              RadioButton(
                selected = selected,
                onClick = if (!downloadState.isRunning) ({ onSelectMode(mode) }) else null,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = mode.label,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    if (mode == BatchVoiceMode.NATURAL_HD) {
                      "${mode.subtitle}\nভয়েস: $offlineVoiceSummary"
                    } else {
                      mode.subtitle
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // Gemini API Key Manager & Anti-Block Interval
    if (state.selectedBatchMode == BatchVoiceMode.GEMINI_HUMAN_AI) {
      item {
        GeminiApiKeyManagerCard(
          apiKeys = voiceSettings.apiKeys,
          activeApiKeyId = voiceSettings.activeApiKeyId,
          autoRotateApiKey = voiceSettings.autoRotateApiKey,
          isBusy = downloadState.isRunning,
          highlightWarning = downloadState.needsApiKey || voiceSettings.apiKeys.isEmpty(),
          onAddApiKey = onAddApiKey,
          onSelectApiKey = onSelectApiKey,
          onDeleteApiKey = onDeleteApiKey,
          onToggleAutoRotate = onToggleAutoRotateApiKey,
        )
      }

      item {
        IntervalConfigCard(
          title = "গুগল ব্লক প্রতিরোধ ইন্টারভেল",
          subtitle =
            "প্রতিটি অডিও ডাউনলোডের মাঝে এই বিরতি দিলে গুগল আপনার API Key ব্লক করবে না এবং বিরতির পর অটোমেটিক পরের অডিও ডাউনলোড হয়ে যাবে।",
          presets = AUDIO_GEMINI_INTERVAL_PRESETS,
          recommendedSec = 21,
          selectedSeconds = voiceSettings.geminiIntervalSeconds,
          isBusy = downloadState.isRunning,
          cardTag = "gemini_interval_card",
          chipPrefix = "interval_chip_",
          onSelectInterval = onChangeGeminiInterval,
        )
      }
    }

    // ElevenLabs Voice/Model Selector, API Key Manager & Interval
    if (state.selectedBatchMode == BatchVoiceMode.ELEVEN_LABS_AI) {
      item {
        ElevenLabsVoiceAndModelCard(
          selectedVoiceId = voiceSettings.elevenLabsVoiceId,
          selectedModelId = voiceSettings.elevenLabsModelId,
          isBusy = downloadState.isRunning,
          activePreviewVoiceId = previewingElevenLabsVoiceId,
          isPreviewSynthesizing = isPreviewSynthesizing,
          isPreviewPlaying = isPreviewPlaying,
          previewError = voicePreviewError,
          onSelectVoiceId = onSelectElevenLabsVoiceId,
          onSelectModelId = onSelectElevenLabsModelId,
          onPreviewVoice = onPreviewElevenLabsVoice,
          onStopPreview = onStopVoicePreview,
        )
      }

      item {
        ElevenLabsApiKeyManagerCard(
          apiKeys = voiceSettings.elevenLabsApiKeys,
          activeApiKeyId = voiceSettings.activeElevenLabsKeyId,
          autoRotateApiKey = voiceSettings.autoRotateElevenLabsKey,
          isBusy = downloadState.isRunning,
          highlightWarning = downloadState.needsApiKey || voiceSettings.elevenLabsApiKeys.isEmpty(),
          onAddApiKey = onAddElevenLabsApiKey,
          onSelectApiKey = onSelectElevenLabsApiKey,
          onDeleteApiKey = onDeleteElevenLabsApiKey,
          onToggleAutoRotate = onToggleAutoRotateElevenLabsKey,
        )
      }

      item {
        IntervalConfigCard(
          title = "ElevenLabs রিকোয়েস্ট ইন্টারভেল",
          subtitle =
            "প্রতিটি অডিও জেনারেট করার মাঝে সংক্ষিপ্ত বিরতি দিলে রেট-লিমিট বা কানেকশন এরর ছাড়াই ধারাবাহিকভাবে MP3 ডাউনলোড হবে।",
          presets = AUDIO_ELEVENLABS_INTERVAL_PRESETS,
          recommendedSec = 3,
          selectedSeconds = voiceSettings.elevenLabsIntervalSeconds,
          isBusy = downloadState.isRunning,
          cardTag = "elevenlabs_interval_card",
          chipPrefix = "el_interval_chip_",
          onSelectInterval = onChangeElevenLabsInterval,
        )
      }
    }

    // Live Progress & Countdown
    if (downloadState.isRunning || downloadState.isFinished) {
      item {
        val progress =
          if (downloadState.totalCount > 0) {
            downloadState.processedCount.toFloat() / downloadState.totalCount.toFloat()
          } else 0f

        val isSuccessFinished =
          downloadState.isFinished && !downloadState.wasCancelled && !downloadState.needsApiKey &&
            (downloadState.exportedCount > 0 || downloadState.failedCount == 0)

        ThemedCard(
          containerColor =
            when {
              downloadState.needsApiKey -> spec.semantic.dangerContainer
              isSuccessFinished -> spec.semantic.successContainer
              else -> spec.semantic.tint
            },
          borderColor =
            when {
              downloadState.needsApiKey -> spec.semantic.danger
              isSuccessFinished -> spec.semantic.success
              else -> MaterialTheme.colorScheme.primary
            },
          modifier = Modifier.fillMaxWidth().testTag("batch_progress_card"),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val header =
              when {
                downloadState.isRunning ->
                  "ডাউনলোড হচ্ছে: ${downloadState.processedCount} / ${downloadState.totalCount}"
                downloadState.needsApiKey ->
                  "নতুন API Key প্রয়োজন (${downloadState.exportedCount} / ${downloadState.totalCount} সেভ হয়েছে)"
                downloadState.wasCancelled ->
                  "বাতিল করা হয়েছে (${downloadState.exportedCount} / ${downloadState.totalCount} সেভ হয়েছে)"
                else ->
                  "সম্পন্ন! ${downloadState.exportedCount} টি অডিও ডাউনলোড ফোল্ডারে সেভ হয়েছে"
              }
            Text(
              text = header,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxWidth().height(8.dp),
              strokeCap = StrokeCap.Round,
            )
            if (downloadState.activeKeyLabel.isNotBlank()) {
              Text(
                text = "ব্যবহৃত API Key: ${downloadState.activeKeyLabel}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            if (downloadState.waitSecondsRemaining > 0 && !downloadState.waitReason.isNullOrBlank()) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("batch_wait_countdown"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                  )
                  Text(
                    text = downloadState.waitReason,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
            if (downloadState.currentQuestionSnippet.isNotBlank()) {
              Text(
                text = downloadState.currentQuestionSnippet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text = "ফোল্ডার: ${downloadState.outputFolderDisplay}",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text =
                "ElevenLabs: ${downloadState.elevenLabsGeneratedCount} · Gemini AI: ${downloadState.aiGeneratedCount} · Natural HD: ${downloadState.hdGeneratedCount} · আগে সেভ করা: ${downloadState.cachedReusedCount}" +
                  if (downloadState.failedCount > 0) " · ব্যর্থ: ${downloadState.failedCount}" else "",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!downloadState.engineNote.isNullOrBlank()) {
              Text(
                text = downloadState.engineNote,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = spec.semantic.danger,
              )
            }
          }
        }
      }
    }

    // Start / Cancel CTA
    item {
      if (downloadState.isRunning) {
        Button(
          onClick = onCancelDownload,
          colors = ButtonDefaults.buttonColors(containerColor = spec.semantic.danger),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("batch_cancel_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.Stop, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("ডাউনলোড বন্ধ করুন")
        }
      } else {
        val hasTarget = effectiveTarget != null && effectiveTarget.questions.isNotEmpty()
        val (syncedClips, totalClips) =
          effectiveTarget?.let {
            state.syncedClipProgressForScope(it.questions, state.selectedBatchScope)
          } ?: (0 to 0)
        val hasKeyIfGemini =
          state.selectedBatchMode != BatchVoiceMode.GEMINI_HUMAN_AI || voiceSettings.apiKeys.isNotEmpty()
        val hasKeyIfElevenLabs =
          state.selectedBatchMode != BatchVoiceMode.ELEVEN_LABS_AI ||
            voiceSettings.elevenLabsApiKeys.isNotEmpty()
        val canStart = hasTarget && hasKeyIfGemini && hasKeyIfElevenLabs
        Button(
          onClick = onStartDownload,
          enabled = canStart,
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("batch_start_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.DownloadForOffline, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            when {
              !hasTarget -> "ডাউনলোডের জন্য একটি ফোল্ডার/ফাইল বেছে নিন"
              !hasKeyIfGemini -> "আগে Gemini API Key যোগ করুন (অন্যথায় ডাউনলোড হবে না)"
              !hasKeyIfElevenLabs -> "আগে ElevenLabs API Key যোগ করুন (অন্যথায় ডাউনলোড হবে না)"
              downloadState.needsApiKey -> "নতুন API Key দিয়ে বাকি অডিও ডাউনলোড করুন"
              totalClips > 0 && syncedClips >= totalClips ->
                "সব অডিও ইতিমধ্যে সিঙ্ক আছে ($syncedClips/$totalClips) · যাচাই করুন"
              syncedClips > 0 ->
                "বাকি ${totalClips - syncedClips}টি ক্লিপ ডাউনলোড ($syncedClips/$totalClips সিঙ্ক)"
              else -> "${state.selectedBatchScope.label} ডাউনলোড (${effectiveTarget!!.questions.size})"
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalConfigCard(
  title: String,
  subtitle: String,
  presets: List<Int>,
  recommendedSec: Int,
  selectedSeconds: Int,
  isBusy: Boolean,
  cardTag: String,
  chipPrefix: String,
  onSelectInterval: (Int) -> Unit,
) {
  ThemedCard(
    modifier = Modifier.fillMaxWidth().testTag(cardTag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Schedule,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      presets.forEach { sec ->
        val selected = selectedSeconds == sec
        FilterChip(
          selected = selected,
          enabled = !isBusy,
          onClick = { onSelectInterval(sec) },
          leadingIcon =
            if (selected) {
              {
                Icon(
                  Icons.Filled.CheckCircle,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              }
            } else null,
          label = { Text(if (sec == recommendedSec) "${sec}s (Recommended)" else "${sec}s") },
          modifier = Modifier.testTag("$chipPrefix$sec"),
        )
      }
    }
  }
}

@Composable
private fun AudioFolderSyncCard(
  persistedAudioFolderUri: String,
  isSyncing: Boolean,
  syncResult: com.example.audio.AudioSyncResult?,
  syncMessage: String?,
  isBusy: Boolean,
  onPickSyncFolder: () -> Unit,
  onRefreshSync: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  val isLinkedValid =
    persistedAudioFolderUri.isNotBlank() && syncResult?.hasStalePermission != true
  ThemedCard(
    containerColor = if (isLinkedValid) spec.semantic.tint else MaterialTheme.colorScheme.surface,
    borderColor =
      when {
        syncResult?.hasStalePermission == true -> spec.semantic.danger
        isLinkedValid -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else -> spec.semantic.borderSubtle
      },
    modifier = Modifier.fillMaxWidth().testTag("audio_sync_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Sync,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            if (isLinkedValid) "পুরোনো অডিও ফোল্ডার সিঙ্ক: সংযুক্ত"
            else "আগের ডাউনলোড করা অডিও ফেরত আনুন",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text =
            syncMessage
              ?: if (isLinkedValid) {
                "সংযুক্ত ফোল্ডার (${syncResult?.linkedFolderLabel?.ifBlank { "MCQ_Trainer_Audio" } ?: "MCQ_Trainer_Audio"}) থেকে প্রতিবার অ্যাপ চালুর সাথে সাথে পুরোনো অডিও অটোমেটিক সিঙ্ক হবে।"
              } else {
                "অ্যাপ আনইনস্টল করে নতুন করে ইনস্টল করলে Android-এর নিরাপত্তার কারণে পুরোনো Downloads/MCQ_Trainer_Audio ফোল্ডারটি একবার সিলেক্ট করে দিতে হয় — এরপর সব অডিও অটোমেটিক অ্যাপে শো করবে এবং পুনরায় ডাউনলোড লাগবে না।"
              },
          style = MaterialTheme.typography.bodySmall,
          color =
            if (syncResult?.hasStalePermission == true) spec.semantic.danger
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
        onClick = onPickSyncFolder,
        enabled = !isBusy && !isSyncing,
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("audio_pick_sync_folder_btn"),
      ) {
        Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text = if (isLinkedValid) "ফোল্ডার বদলান" else "অডিও ফোল্ডার সিঙ্ক করুন",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = onRefreshSync,
        enabled = !isBusy && !isSyncing,
        modifier = Modifier.heightIn(min = 48.dp).testTag("audio_refresh_sync_btn"),
      ) {
        if (isSyncing) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
          Icon(Icons.Filled.Refresh, contentDescription = "অডিও সিঙ্ক রিফ্রেশ করুন", modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text("রিফ্রেশ")
      }
    }
  }
}

@Composable
private fun AudioDriveSyncCard(
  onlineLibraryEnabled: Boolean,
  isOnlineDownloading: Boolean,
  isOnlineSyncing: Boolean,
  progressCompleted: Int,
  progressTotal: Int,
  progressLabel: String,
  hasDownloadFolderPermission: Boolean,
  driveError: String?,
  statusMessage: String?,
  isBusy: Boolean,
  onOnlineDownload: () -> Unit,
  onOnlineSync: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  val isSyncBusy = isOnlineDownloading || isOnlineSyncing

  ThemedCard(
    containerColor = if (onlineLibraryEnabled && driveError.isNullOrBlank()) spec.semantic.tint else MaterialTheme.colorScheme.surface,
    borderColor =
      when {
        !driveError.isNullOrBlank() -> spec.semantic.danger
        onlineLibraryEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else -> spec.semantic.borderSubtle
      },
    modifier = Modifier.fillMaxWidth().testTag("audio_drive_sync_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.CloudDownload,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "গুগল ড্রাইভ অডিও ডাউনলোড (অনলাইন)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text =
            statusMessage
              ?: "সরাসরি গুগল ড্রাইভ ফোল্ডার যুক্ত আছে। অনলাইন থেকে অডিও ডাউনলোড করুন বা নতুন ফাইল এলে সিনক্রোনাইজ করুন।",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text =
            if (hasDownloadFolderPermission) "সেভ ফোল্ডার পারমিশন: অনুমোদিত"
            else "সেভ ফোল্ডার পারমিশন: ডাউনলোড চাপলে চাওয়া হবে",
          style = MaterialTheme.typography.labelSmall,
          color =
            if (hasDownloadFolderPermission) spec.semantic.success
            else MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
        )
      }
    }
    if (isSyncBusy) {
      Spacer(Modifier.height(8.dp))
      val percentText =
        if (progressTotal > 0) {
          val pct =
            ((progressCompleted.toFloat() / progressTotal.toFloat()) * 100f)
              .toInt()
              .coerceIn(0, 100)
          "$pct% ($progressCompleted/$progressTotal)"
        } else {
          "স্ক্যান হচ্ছে…"
        }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = progressLabel.ifBlank { "অডিও ডাউনলোড প্রস্তুতি চলছে…" },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f).testTag("audio_drive_progress_text"),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = percentText,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Spacer(Modifier.height(4.dp))
      if (progressTotal > 0) {
        val fraction =
          (progressCompleted.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { fraction },
          modifier =
            Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .testTag("audio_drive_progress"),
          strokeCap = StrokeCap.Round,
        )
      } else {
        LinearProgressIndicator(
          modifier =
            Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .testTag("audio_drive_progress"),
          strokeCap = StrokeCap.Round,
        )
      }
    }
    if (!driveError.isNullOrBlank()) {
      Spacer(Modifier.height(6.dp))
      Text(
        text = driveError,
        style = MaterialTheme.typography.bodySmall,
        color = spec.semantic.danger,
        fontWeight = FontWeight.Medium,
      )
    }
    Spacer(Modifier.height(10.dp))
    Button(
      onClick = onOnlineDownload,
      enabled = !isBusy && !isSyncBusy,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("audio_drive_download_btn"),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
    ) {
      if (isOnlineDownloading) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.width(6.dp))
        Text("ডাউনলোড হচ্ছে…")
      } else {
        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("অনলাইন থেকে ডাউনলোড করুন")
      }
    }
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(
      onClick = onOnlineSync,
      enabled = !isBusy && !isSyncBusy,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("audio_drive_sync_btn"),
      shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
    ) {
      if (isOnlineSyncing) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(6.dp))
        Text("সিনক্রোনাইজ হচ্ছে…")
      } else {
        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("সিনক্রোনাইজ")
      }
    }
  }
}

@Composable
private fun AudioChildFolderRow(
  folder: FolderSummary,
  syncedClips: Int,
  totalClips: Int,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  ThemedCard(
    onClick = if (enabled) onClick else null,
    modifier = Modifier.fillMaxWidth().testTag("audio_folder_row_${folder.name}"),
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = if (folder.hasSubfolders) Icons.Filled.Folder else Icons.Filled.Description,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = folder.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            buildString {
              append("${folder.totalCount} টি প্রশ্ন")
              if (syncedClips > 0) {
                append(" · $syncedClips/$totalClips অডিও রেডি")
              }
              append(if (folder.hasSubfolders) " · সাব-ফোল্ডার খুলুন" else " · ফাইল সিলেক্ট করুন")
            },
          style = MaterialTheme.typography.bodySmall,
          color =
            if (totalClips > 0 && syncedClips >= totalClips) spec.semantic.success
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.Filled.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
