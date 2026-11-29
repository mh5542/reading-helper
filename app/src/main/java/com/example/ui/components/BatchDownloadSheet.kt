package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.BatchAudioScope
import com.example.audio.BatchAudioTarget
import com.example.audio.BatchDownloadState
import com.example.audio.BatchVoiceMode
import com.example.audio.DownloadsAudioExporter
import com.example.data.local.VoiceSettings
import com.example.ui.theme.LocalAppThemeSpec

private val GEMINI_INTERVAL_PRESETS = listOf(5, 10, 15, 21, 30, 45)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchDownloadBottomSheet(
  availableTargets: List<BatchAudioTarget>,
  selectedTarget: BatchAudioTarget?,
  selectedMode: BatchVoiceMode,
  selectedScope: BatchAudioScope = BatchAudioScope.ALL_MCQ_AND_FLASHCARD,
  voiceSettings: VoiceSettings,
  downloadState: BatchDownloadState,
  onSelectTarget: (BatchAudioTarget) -> Unit,
  onPickExternalJsonFile: () -> Unit,
  onSelectMode: (BatchVoiceMode) -> Unit,
  onSelectScope: (BatchAudioScope) -> Unit = {},
  onAddApiKey: (label: String, key: String) -> Unit,
  onSelectApiKey: (String) -> Unit,
  onDeleteApiKey: (String) -> Unit,
  onToggleAutoRotateApiKey: (Boolean) -> Unit,
  onChangeGeminiInterval: (Int) -> Unit,
  onStartDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onDismiss: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.DownloadForOffline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Batch Audio Download",
            style = MaterialTheme.typography.headlineMedium,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Filled.Close, contentDescription = "Close")
        }
      }

      Text(
        text =
          "যেকোনো একটি ফোল্ডার বা JSON ফাইল বেছে নিয়ে সব প্রশ্নের অডিও একসাথে আপনার ফোনের Downloads ফোল্ডারে ও অফলাইন মেমোরিতে সেভ করুন।",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Pick external JSON file option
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

      // Folder / JSON target list from Library (or selected external JSON)
      if (availableTargets.isNotEmpty()) {
        Text(
          text = "OR CHOOSE FOLDER / TOPIC",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          availableTargets.forEachIndexed { idx, target ->
            val isSelected =
              selectedTarget?.title == target.title &&
                selectedTarget.pathSegments == target.pathSegments &&
                selectedTarget.isExternalJsonFile == target.isExternalJsonFile
            val subfolderPreview = DownloadsAudioExporter.displayLocation(target.title)
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(spec.layout.cardCornerRadius))
                  .clickable(enabled = !downloadState.isRunning) { onSelectTarget(target) }
                  .testTag("batch_target_$idx"),
              shape = RoundedCornerShape(spec.layout.cardCornerRadius),
              color = if (isSelected) spec.semantic.tint else MaterialTheme.colorScheme.surface,
              border =
                BorderStroke(
                  1.dp,
                  if (isSelected) MaterialTheme.colorScheme.primary else spec.semantic.borderSubtle,
                ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector =
                    if (target.isExternalJsonFile) Icons.Filled.FileOpen else Icons.Filled.Folder,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${target.questions.size} টি প্রশ্ন → $subfolderPreview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (isSelected) {
                  Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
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

      // Audio Content Scope Selector
      Text(
        text = "অডিও ধরন বেছে নিন (MCQ / ফ্ল্যাশকার্ড)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          BatchAudioScope.entries.forEach { scope ->
            val selected = selectedScope == scope
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(enabled = !downloadState.isRunning) { onSelectScope(scope) }
                  .padding(vertical = 4.dp)
                  .testTag("batch_sheet_scope_${scope.name.lowercase()}"),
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

      // Strictly Two Manual Modes (Natural HD vs Gemini Human AI — NO auto-fallback)
      Text(
        text = "ভয়েস মোড বেছে নিন (ম্যানুয়াল)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          BatchVoiceMode.entries.forEach { mode ->
            val selected = selectedMode == mode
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
                  text = mode.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // Gemini Human AI controls: API Key Manager + Anti-Block Interval
      if (selectedMode == BatchVoiceMode.GEMINI_HUMAN_AI) {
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

        ThemedCard(
          modifier = Modifier.fillMaxWidth().testTag("gemini_interval_card"),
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
              text = "গুগল ব্লক প্রতিরোধ ইন্টারভেল",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text =
              "প্রতিটি অডিও ডাউনলোডের মাঝে এই বিরতি দিলে গুগল আপনার API Key ব্লক করবে না এবং বিরতির পর অটোমেটিক পরের অডিও ডাউনলোড হয়ে যাবে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GEMINI_INTERVAL_PRESETS.forEach { sec ->
              val selected = voiceSettings.geminiIntervalSeconds == sec
              FilterChip(
                selected = selected,
                enabled = !downloadState.isRunning,
                onClick = { onChangeGeminiInterval(sec) },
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
                label = {
                  Text(if (sec == 21) "21s (Recommended)" else "${sec}s")
                },
                modifier = Modifier.testTag("interval_chip_$sec"),
              )
            }
          }
        }
      }

      // Progress & Status Panel
      if (downloadState.isRunning || downloadState.isFinished) {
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
                "Gemini AI: ${downloadState.aiGeneratedCount} · Natural HD: ${downloadState.hdGeneratedCount} · আগে সেভ করা: ${downloadState.cachedReusedCount}" +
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
        val hasTarget = selectedTarget != null && selectedTarget.questions.isNotEmpty()
        val hasKeyIfGemini =
          selectedMode != BatchVoiceMode.GEMINI_HUMAN_AI || voiceSettings.apiKeys.isNotEmpty()
        val canStart = hasTarget && hasKeyIfGemini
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
              downloadState.needsApiKey -> "নতুন API Key দিয়ে বাকি অডিও ডাউনলোড করুন"
              else -> "${selectedScope.label} ডাউনলোড (${selectedTarget!!.questions.size})"
            }
          )
        }
      }
    }
  }
}
