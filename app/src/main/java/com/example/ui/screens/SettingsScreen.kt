package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.CachedVoiceStats
import com.example.data.local.VoiceSettings
import com.example.ui.components.ThemedCard
import com.example.ui.components.ThemedTopBar
import com.example.ui.theme.LocalAppThemeSpec

@Composable
fun SettingsScreen(
  voiceSettings: VoiceSettings,
  persistedSourceFolderUri: String,
  isSyncingSourceFolder: Boolean,
  statusBanner: String?,
  cachedVoiceStats: CachedVoiceStats,
  offlineVoiceSummary: String,
  onBack: () -> Unit,
  onToggleAutoDownloadInPractice: (Boolean) -> Unit,
  onRefreshSourceFolder: () -> Unit,
  onPickSourceFolder: () -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onOpenAudioTab: () -> Unit,
  onClearSavedAudio: () -> Unit,
  persistedAudioFolderUri: String = "",
  isSyncingAudioFolder: Boolean = false,
  audioSyncMessage: String? = null,
  onPickAudioSyncFolder: () -> Unit = {},
  onRefreshAudioSync: () -> Unit = {},
  persistedDriveSourceUrl: String = "",
  isSyncingDriveSource: Boolean = false,
  onRefreshDriveSourceFolder: () -> Unit = {},
  persistedDriveAudioUrl: String = "",
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val hasSourceFolder = persistedSourceFolderUri.isNotBlank()
  val hasAudioFolder = persistedAudioFolderUri.isNotBlank()
  val hasDriveSource = persistedDriveSourceUrl.isNotBlank()
  val hasDriveAudio = persistedDriveAudioUrl.isNotBlank()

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
      title = "Settings",
      onBack = onBack,
      backTag = "settings_back_btn",
    )

    if (!statusBanner.isNullOrBlank()) {
      ThemedCard(containerColor = spec.semantic.tint) {
        Text(text = statusBanner, style = MaterialTheme.typography.bodyMedium)
      }
    }

    // 1. Practice Auto-Download Permission Gate (Default OFF)
    ThemedCard(
      containerColor =
        if (voiceSettings.autoDownloadAudioInPractice) spec.semantic.tint
        else MaterialTheme.colorScheme.surface,
      borderColor =
        if (voiceSettings.autoDownloadAudioInPractice) MaterialTheme.colorScheme.primary
        else spec.semantic.borderSubtle,
      modifier = Modifier.fillMaxWidth().testTag("settings_auto_download_card"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CloudDownload,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "প্র্যাকটিসে অটো-ডাউনলোড অনুমতি (Auto-Download)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              if (voiceSettings.autoDownloadAudioInPractice) {
                "চালু (ON): প্র্যাকটিস ও মেমোরাইজ মোডে নতুন প্রশ্ন শুনলে মেমোরিতে অটো-ডাউনলোড ও সেভ হবে।"
              } else {
                "বন্ধ (OFF · ডিফল্ট): প্র্যাকটিস মোডে কোনো নতুন অডিও ডাউনলোড বা মেমোরিতে সেভ হবে না — সরাসরি লাইভ গুগল ভয়েসে চলবে (আগে থেকে সেভ করা অডিও অফলাইনে চলবে)।"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = voiceSettings.autoDownloadAudioInPractice,
          onCheckedChange = onToggleAutoDownloadInPractice,
          modifier = Modifier.testTag("settings_auto_download_switch"),
        )
      }
    }

    // 2. Source Folder Auto-Refresh
    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Source Folder অটো-রিফ্রেশ",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              if (hasSourceFolder) {
                "সংযুক্ত আছে — প্রতিবার অ্যাপ চালু করার সাথে সাথে নতুন বা আপডেট হওয়া JSON ফাইলগুলো অটোমেটিক লাইব্রেরিতে যুক্ত হবে।"
              } else {
                "এখনো কোনো Source Folder সেট করা হয়নি। নিচের বাটন বা Import ট্যাব থেকে ফোল্ডার সিলেক্ট করলে প্রতিবার অ্যাপে ঢোকার সময় অটো-রিফ্রেশ হবে।"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      if (hasSourceFolder) {
        Button(
          onClick = onRefreshSourceFolder,
          enabled = !isSyncingSourceFolder,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_refresh_source_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          if (isSyncingSourceFolder) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
            Text("রিফ্রেশ হচ্ছে...")
          } else {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("এখনই Source Folder রিফ্রেশ করুন")
          }
        }
        Spacer(Modifier.height(8.dp))
      }
      OutlinedButton(
        onClick = onPickSourceFolder,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_pick_source_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (hasSourceFolder) "Source Folder পরিবর্তন করুন" else "Source Folder বেছে নিন")
      }
      if (hasDriveSource) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = "Google Drive পাবলিক JSON ফোল্ডার সংযুক্ত আছে।",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
          onClick = onRefreshDriveSourceFolder,
          enabled = !isSyncingDriveSource,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_refresh_drive_source_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          if (isSyncingDriveSource) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("ড্রাইভ রিফ্রেশ হচ্ছে...")
          } else {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Google Drive JSON রিফ্রেশ করুন")
          }
        }
      }
    }

    // 3. Voice & Cached Clips Card
    ThemedCard(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = "ভয়েস ও অডিও স্টোরেজ",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Google Voice: $offlineVoiceSummary",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
      )
      val sizeKb = (cachedVoiceStats.totalBytes / 1024L).coerceAtLeast(0L)
      val sizeLabel =
        if (sizeKb >= 1024L) {
          val mbTenths = (sizeKb * 10L) / 1024L
          "${mbTenths / 10}.${mbTenths % 10} MB"
        } else {
          "$sizeKb KB"
        }
      Text(
        text =
          "${cachedVoiceStats.clipCount} টি অডিও ক্লিপ ($sizeLabel) সেভ করা আছে (${cachedVoiceStats.folderName}/)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(10.dp))
      if (!audioSyncMessage.isNullOrBlank()) {
        Text(
          text = audioSyncMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(6.dp))
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onPickAudioSyncFolder,
          enabled = !isSyncingAudioFolder,
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_pick_audio_sync_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (hasAudioFolder) "অডিও ফোল্ডার বদলান" else "অডিও ফোল্ডার সিঙ্ক করুন")
        }
        if (hasAudioFolder || hasDriveAudio) {
          OutlinedButton(
            onClick = onRefreshAudioSync,
            enabled = !isSyncingAudioFolder,
            modifier = Modifier.heightIn(min = 48.dp).testTag("settings_refresh_audio_sync_btn"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          ) {
            if (isSyncingAudioFolder) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text("সিঙ্ক")
          }
        }
      }
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onOpenVoiceStudio,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_voice_studio_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Voice Studio")
        }
        OutlinedButton(
          onClick = onOpenAudioTab,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_open_audio_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(
            Icons.Filled.DownloadForOffline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Batch Audio")
        }
      }
      if (cachedVoiceStats.clipCount > 0) {
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = onClearSavedAudio,
          modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("clear_voice_cache_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Clear Saved Audio Clips")
        }
      }
    }
  }
}
