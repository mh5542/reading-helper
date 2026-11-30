package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.McqQuestion
import com.example.ui.components.AiPromptConstants
import com.example.ui.components.ThemedCard
import com.example.ui.components.ThemedTopBar
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.theme.MonoTelemetryFamily

@Composable
fun ImportScreen(
  isImporting: Boolean,
  persistedSourceFolderUri: String,
  isSyncingSourceFolder: Boolean,
  statusBanner: String?,
  onBack: () -> Unit,
  onPickFolder: () -> Unit,
  onRefreshSourceFolder: () -> Unit,
  onPickZip: () -> Unit,
  onPickJsonFiles: () -> Unit,
  onImportRawJson: (rawText: String, folderPath: String, onDone: (String) -> Unit) -> Unit,
  onOpenAiHelper: () -> Unit,
  onlineLibraryEnabled: Boolean = false,
  isOnlineDownloading: Boolean = false,
  isOnlineSyncing: Boolean = false,
  onlineProgressCompleted: Int = 0,
  onlineProgressTotal: Int = 0,
  onlineProgressLabel: String = "",
  onlineStatusMessage: String? = null,
  hasDownloadFolderPermission: Boolean = false,
  onOnlineDownload: () -> Unit = {},
  onOnlineSync: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val spec = LocalAppThemeSpec.current
  var folderInput by remember { mutableStateOf("") }
  var jsonInput by remember { mutableStateOf("") }
  var pasteFeedback by remember { mutableStateOf<String?>(null) }
  var copiedPrompt by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .padding(bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ThemedTopBar(
      title = "Import",
      onBack = onBack,
      backTag = "import_back_btn",
      trailing = {
        IconButton(onClick = onOpenAiHelper) {
          Icon(Icons.Filled.Info, contentDescription = "JSON format and AI prompt")
        }
      },
    )

    if (!statusBanner.isNullOrBlank()) {
      ThemedCard(containerColor = spec.semantic.tint) {
        Text(text = statusBanner, style = MaterialTheme.typography.bodyMedium)
      }
    }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(text = "Import from your folders", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(4.dp))
      Text(
        text =
          "Folder and file names become categories automatically (e.g. Bangla/Grammar/Sandhi.json). Linked Source Folder auto-refreshes every time you open the app while preserving study progress.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      Button(
        onClick = onPickFolder,
        enabled = !isImporting && !isSyncingSourceFolder,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import_folder_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.FolderOpen, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
          if (persistedSourceFolderUri.isNotBlank()) "Change Source Folder (Auto-Sync Linked)"
          else "Choose Source Folder"
        )
      }
      if (persistedSourceFolderUri.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = onRefreshSourceFolder,
          enabled = !isImporting && !isSyncingSourceFolder,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import_refresh_source_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          if (isSyncingSourceFolder) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Refreshing Source Folder…")
          } else {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Refresh Source Folder Now")
          }
        }
      }
      Spacer(Modifier.height(8.dp))
      OutlinedButton(
        onClick = onPickZip,
        enabled = !isImporting && !isSyncingSourceFolder,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import_zip_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.Archive, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Choose a ZIP File")
      }
      Spacer(Modifier.height(8.dp))
      OutlinedButton(
        onClick = onPickJsonFiles,
        enabled = !isImporting && !isSyncingSourceFolder,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import_json_files_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.Description, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Choose JSON Files")
      }
    }

    val isOnlineBusy = isOnlineDownloading || isOnlineSyncing
    ThemedCard(
      containerColor =
        if (onlineLibraryEnabled) spec.semantic.tint
        else MaterialTheme.colorScheme.surface,
      borderColor =
        if (onlineLibraryEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else spec.semantic.borderSubtle,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
      modifier = Modifier.fillMaxWidth().testTag("import_drive_card"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CloudDownload,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "অনলাইন লাইব্রেরি",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              onlineStatusMessage
                ?: "গুগল ড্রাইভ যুক্ত আছে — এক ক্লিকে ডাউনলোড বা নতুন ফাইল সিনক্রোনাইজ করুন।",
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
      if (isOnlineBusy) {
        Spacer(Modifier.height(8.dp))
        val percentText =
          if (onlineProgressTotal > 0) {
            val pct =
              ((onlineProgressCompleted.toFloat() / onlineProgressTotal.toFloat()) * 100f)
                .toInt()
                .coerceIn(0, 100)
            "$pct% ($onlineProgressCompleted/$onlineProgressTotal)"
          } else {
            "স্ক্যান হচ্ছে…"
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = onlineProgressLabel.ifBlank { "ডাউনলোড প্রস্তুতি চলছে…" },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).testTag("import_online_progress_text"),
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
        if (onlineProgressTotal > 0) {
          val fraction =
            (onlineProgressCompleted.toFloat() / onlineProgressTotal.toFloat()).coerceIn(0f, 1f)
          LinearProgressIndicator(
            progress = { fraction },
            modifier =
              Modifier.fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .testTag("import_online_progress"),
            strokeCap = StrokeCap.Round,
          )
        } else {
          LinearProgressIndicator(
            modifier =
              Modifier.fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .testTag("import_online_progress"),
            strokeCap = StrokeCap.Round,
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onOnlineDownload,
          enabled = !isImporting && !isOnlineBusy,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_online_download_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          if (isOnlineDownloading) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(6.dp))
            Text("চলছে…", maxLines = 1, overflow = TextOverflow.Ellipsis)
          } else {
            Icon(
              imageVector = Icons.Filled.CloudDownload,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("ডাউনলোড করুন", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        FilledTonalButton(
          onClick = onOnlineSync,
          enabled = !isImporting && !isOnlineBusy,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_online_sync_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          if (isOnlineSyncing) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
            Text("সিঙ্ক হচ্ছে…", maxLines = 1, overflow = TextOverflow.Ellipsis)
          } else {
            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("সিনক্রোনাইজ", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    ThemedCard(containerColor = spec.semantic.tint, modifier = Modifier.fillMaxWidth()) {
      Text(text = "Auto-Refresh on Launch", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(4.dp))
      Text(
        text =
          "Once you choose a Phone Memory Source Folder or download from the connected Online Library, newly added files automatically sync when you open the app or tap সিনক্রোনাইজ.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(text = "Paste JSON", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = folderInput,
        onValueChange = { folderInput = it },
        label = { Text("Folder, e.g. Bangla/Grammar/Sandhi") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("paste_folder_input"),
      )
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = jsonInput,
        onValueChange = { jsonInput = it },
        label = { Text("[ {\"question\":\"...\",\"options\":[...],\"answer\":0} ]") },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoTelemetryFamily),
        minLines = 5,
        maxLines = 10,
        modifier = Modifier.fillMaxWidth().testTag("paste_json_input"),
      )
      if (!pasteFeedback.isNullOrBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = pasteFeedback!!,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.testTag("paste_feedback_text"),
        )
      }
      Spacer(Modifier.height(10.dp))
      Button(
        onClick = {
          onImportRawJson(jsonInput, folderInput) { resultMsg ->
            pasteFeedback = resultMsg
            if (resultMsg.contains("added")) jsonInput = ""
          }
        },
        enabled = !isImporting && jsonInput.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_pasted_json_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Text("Save Questions")
      }
      Spacer(Modifier.height(8.dp))
      OutlinedButton(
        onClick = {
          copyToClipboard(context, "AI Prompt", AiPromptConstants.AI_PROMPT)
          copiedPrompt = true
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(if (copiedPrompt) "AI Prompt Copied!" else "Copy the AI Prompt")
      }
    }
  }
}

@Composable
fun BackupScreen(
  questions: List<McqQuestion>,
  onBack: () -> Unit,
  onExportBackupText: (onReady: (String) -> Unit) -> Unit,
  onSaveBackupFile: () -> Unit,
  onRestoreBackupText: (rawText: String, onDone: (String) -> Unit) -> Unit,
  onPickRestoreFile: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val spec = LocalAppThemeSpec.current
  val total = questions.size
  val studied = questions.count { it.seen }
  val attempts = questions.sumOf { it.attempts }
  val correct = questions.sumOf { it.correctCount }
  val accuracy = if (attempts > 0) (correct * 100 / attempts) else 0

  var copiedAll by remember { mutableStateOf(false) }
  var restoreText by remember { mutableStateOf("") }
  var restoreStatus by remember { mutableStateOf<String?>(null) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .padding(bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ThemedTopBar(
      title = "Backup & Cache",
      onBack = onBack,
      backTag = "backup_back_btn",
      trailing = {
        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("backup_settings_btn"),
        ) {
          Icon(Icons.Filled.Settings, contentDescription = "Settings")
        }
      },
    )

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        StatBlock("$total", "Questions", MaterialTheme.colorScheme.onSurface)
        StatBlock("$studied", "Studied", MaterialTheme.colorScheme.primary)
        StatBlock("$accuracy%", "Accuracy", spec.semantic.success)
      }
    }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(text = "Save a copy", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(4.dp))
      Text(
        text =
          "All questions, study history, and active exam sessions are stored in persistent local cache. Export a backup copy anytime.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      Button(
        onClick = {
          onExportBackupText { json ->
            copyToClipboard(context, "MCQ Trainer Backup", json)
            copiedAll = true
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("copy_backup_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(if (copiedAll) "All Data Copied!" else "Copy All Data")
      }
      Spacer(Modifier.height(8.dp))
      OutlinedButton(
        onClick = onSaveBackupFile,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_backup_file_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.Download, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Save Backup .json File")
      }
    }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(text = "Restore", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = restoreText,
        onValueChange = { restoreText = it },
        label = { Text("Paste your backup JSON here") },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoTelemetryFamily),
        minLines = 4,
        maxLines = 8,
        modifier = Modifier.fillMaxWidth().testTag("restore_backup_input"),
      )
      if (!restoreStatus.isNullOrBlank()) {
        Spacer(Modifier.height(6.dp))
        Text(
          text = restoreStatus!!,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
      }
      Spacer(Modifier.height(10.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = {
            onRestoreBackupText(restoreText) { msg ->
              restoreStatus = msg
              if (msg.contains("restored")) restoreText = ""
            }
          },
          enabled = restoreText.isNotBlank(),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("restore_paste_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Restore Text")
        }
        OutlinedButton(
          onClick = onPickRestoreFile,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("restore_file_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("From File")
        }
      }
    }
  }
}
