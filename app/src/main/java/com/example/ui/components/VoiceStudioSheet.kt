package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiVoicePersonas
import com.example.ai.CachedVoiceStats
import com.example.data.local.HumanVoiceProvider
import com.example.data.local.VoiceSettings
import com.example.tts.DeviceVoiceOption
import com.example.ui.theme.LocalAppThemeSpec
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceStudioBottomSheet(
  voiceSettings: VoiceSettings,
  offlineVoiceSummary: String,
  availableDeviceVoices: List<DeviceVoiceOption>,
  cachedVoiceStats: CachedVoiceStats,
  isSpeaking: Boolean,
  isSynthesizing: Boolean,
  voiceError: String?,
  previewingElevenLabsVoiceId: String? = null,
  onToggleHumanAiVoice: (Boolean) -> Unit,
  onSelectHumanProvider: (HumanVoiceProvider) -> Unit,
  onSelectAiVoice: (String) -> Unit,
  onSelectDeviceVoice: (String) -> Unit,
  onToggleAiQuotaSaver: (Boolean) -> Unit,
  onAddApiKey: (label: String, key: String) -> Unit,
  onSelectApiKey: (String) -> Unit,
  onDeleteApiKey: (String) -> Unit,
  onToggleAutoRotateApiKey: (Boolean) -> Unit,
  onAddElevenLabsApiKey: (label: String, key: String) -> Unit,
  onSelectElevenLabsApiKey: (String) -> Unit,
  onDeleteElevenLabsApiKey: (String) -> Unit,
  onToggleAutoRotateElevenLabsKey: (Boolean) -> Unit,
  onSelectElevenLabsVoiceId: (String) -> Unit,
  onSelectElevenLabsModelId: (String) -> Unit,
  onPreviewElevenLabsVoice: (voiceId: String, label: String) -> Unit = { _, _ -> },
  onChangeRate: (Float) -> Unit,
  onChangePitch: (Float) -> Unit,
  onPreviewVoice: () -> Unit,
  onStopVoice: () -> Unit,
  onInstallOfflineHdVoices: () -> Unit,
  onOpenSystemTtsSettings: () -> Unit,
  onClearSavedAudio: () -> Unit,
  onOpenBatchDownload: () -> Unit,
  onOpenSettings: () -> Unit,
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
            imageVector = Icons.Filled.RecordVoiceOver,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(text = "Voice Studio", style = MaterialTheme.typography.headlineMedium)
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Filled.Close, contentDescription = "Close")
        }
      }

      Text(
        text =
          "Use Gemini Human AI or ElevenLabs AI Voice (with your API Key), or Google Bengali (IN) #2 Neural Voice with zero quota limits.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Human AI Voice Toggle Card
      ThemedCard(
        containerColor =
          if (voiceSettings.useHumanAiVoice) spec.semantic.tint
          else MaterialTheme.colorScheme.surface,
        borderColor =
          if (voiceSettings.useHumanAiVoice) MaterialTheme.colorScheme.primary
          else spec.semantic.borderSubtle,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Human AI Voice (Gemini / ElevenLabs)",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text =
                if (voiceSettings.autoDownloadAudioInPractice) {
                  "Practice Auto-Download ON: new listened questions are saved to voice_audio/."
                } else {
                  "Practice Auto-Download OFF: plays live Google Bengali (IN) #2 without saving or spending quota (Settings can enable)."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = voiceSettings.useHumanAiVoice,
            onCheckedChange = onToggleHumanAiVoice,
            modifier = Modifier.testTag("voice_ai_switch"),
          )
        }

        if (voiceSettings.useHumanAiVoice) {
          Spacer(Modifier.height(10.dp))
          Text(
            text = "প্রোভাইডার বেছে নিন:",
            style = MaterialTheme.typography.labelLarge,
          )
          Spacer(Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            HumanVoiceProvider.entries.forEach { provider ->
              val selected = voiceSettings.humanVoiceProvider == provider
              FilterChip(
                selected = selected,
                onClick = { onSelectHumanProvider(provider) },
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
                label = { Text(provider.label) },
                modifier = Modifier.testTag("voice_provider_${provider.name.lowercase()}"),
              )
            }
          }

          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Save AI Quota for Questions",
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text = "Uses Google Bengali (IN) #2 for short 'সঠিক/ভুল' replies so credits last longer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = voiceSettings.aiQuotaSaver,
              onCheckedChange = onToggleAiQuotaSaver,
              modifier = Modifier.testTag("voice_quota_saver_switch"),
            )
          }
        }
      }

      if (voiceSettings.useHumanAiVoice) {
        if (voiceSettings.humanVoiceProvider == HumanVoiceProvider.ELEVEN_LABS) {
          ElevenLabsVoiceAndModelCard(
            selectedVoiceId = voiceSettings.elevenLabsVoiceId,
            selectedModelId = voiceSettings.elevenLabsModelId,
            isBusy = false,
            activePreviewVoiceId = previewingElevenLabsVoiceId,
            isPreviewSynthesizing = isSynthesizing,
            isPreviewPlaying = isSpeaking,
            previewError = voiceError,
            onSelectVoiceId = onSelectElevenLabsVoiceId,
            onSelectModelId = onSelectElevenLabsModelId,
            onPreviewVoice = onPreviewElevenLabsVoice,
            onStopPreview = onStopVoice,
          )
          ElevenLabsApiKeyManagerCard(
            apiKeys = voiceSettings.elevenLabsApiKeys,
            activeApiKeyId = voiceSettings.activeElevenLabsKeyId,
            autoRotateApiKey = voiceSettings.autoRotateElevenLabsKey,
            isBusy = isSynthesizing,
            highlightWarning = voiceSettings.elevenLabsApiKeys.isEmpty(),
            onAddApiKey = onAddElevenLabsApiKey,
            onSelectApiKey = onSelectElevenLabsApiKey,
            onDeleteApiKey = onDeleteElevenLabsApiKey,
            onToggleAutoRotate = onToggleAutoRotateElevenLabsKey,
          )
        } else {
          Text(
            text = "SELECT GEMINI AI VOICE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AiVoicePersonas.all.forEach { persona ->
              val selected = voiceSettings.aiVoiceName == persona.id
              FilterChip(
                selected = selected,
                onClick = { onSelectAiVoice(persona.id) },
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
                label = { Text("${persona.label} · ${persona.description}") },
              )
            }
          }

          GeminiApiKeyManagerCard(
            apiKeys = voiceSettings.apiKeys,
            activeApiKeyId = voiceSettings.activeApiKeyId,
            autoRotateApiKey = voiceSettings.autoRotateApiKey,
            onAddApiKey = onAddApiKey,
            onSelectApiKey = onSelectApiKey,
            onDeleteApiKey = onDeleteApiKey,
            onToggleAutoRotate = onToggleAutoRotateApiKey,
          )
        }
      }

      // Single Clearest Google Voice: Bengali (IN) #2 · Neural (Online)
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = "Google Voice (Free · No Quota)",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "Active: $offlineVoiceSummary",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.testTag("voice_device_summary_text"),
        )

        val singleGoogleVoice = availableDeviceVoices.firstOrNull()
        if (singleGoogleVoice != null) {
          Spacer(Modifier.height(8.dp))
          FilterChip(
            selected = true,
            onClick = { onSelectDeviceVoice(singleGoogleVoice.id) },
            leadingIcon = {
              Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text(singleGoogleVoice.label) },
            modifier = Modifier.testTag("single_google_voice_chip"),
          )
        }

        Spacer(Modifier.height(10.dp))

        val ratePct = (voiceSettings.speechRate * 100).roundToInt()
        Text(
          text = "Speaking Speed: ${ratePct}%",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = voiceSettings.speechRate,
          onValueChange = onChangeRate,
          valueRange = 0.70f..1.30f,
        )

        val pitchPct = (voiceSettings.speechPitch * 100).roundToInt()
        Text(
          text = "Voice Pitch: ${pitchPct}%",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = voiceSettings.speechPitch,
          onValueChange = onChangePitch,
          valueRange = 0.85f..1.20f,
        )

        Spacer(Modifier.height(6.dp))
        OutlinedButton(
          onClick = { runCatching { onInstallOfflineHdVoices() } },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Download / Update HD Bengali Voice Data")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = { runCatching { onOpenSystemTtsSettings() } },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("System TTS Settings (Pick Google Speech Engine)")
        }
      }

      // Saved Offline Voice Folder & Settings Card
      ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Saved Offline Voice Folder",
              style = MaterialTheme.typography.titleMedium,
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
                "${cachedVoiceStats.clipCount} audio clips · $sizeLabel saved in ${cachedVoiceStats.folderName}/ for offline replay",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("voice_cache_stats_text"),
            )
          }
        }
        Spacer(Modifier.height(10.dp))
        Button(
          onClick = onOpenBatchDownload,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("voice_studio_batch_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.DownloadForOffline, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Open Batch Audio Downloader")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = onOpenSettings,
          modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("voice_studio_settings_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            if (voiceSettings.autoDownloadAudioInPractice)
              "Settings · Practice Auto-Download: ON"
            else
              "Settings · Practice Auto-Download: OFF"
          )
        }
        if (cachedVoiceStats.clipCount > 0) {
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = onClearSavedAudio,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("clear_voice_cache_btn"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          ) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Clear Saved Audio Clips")
          }
        }
      }

      if (!voiceError.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = spec.semantic.dangerContainer,
          border = BorderStroke(1.dp, spec.semantic.danger),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = voiceError,
            style = MaterialTheme.typography.bodyMedium,
            color = spec.semantic.danger,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Button(
        onClick = { if (isSpeaking || isSynthesizing) onStopVoice() else onPreviewVoice() },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("voice_preview_btn"),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        if (isSynthesizing) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(Modifier.width(10.dp))
          Text("Preparing Natural Voice… (Tap to Stop)")
        } else {
          Icon(
            imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
          )
          Spacer(Modifier.width(8.dp))
          Text(if (isSpeaking) "Stop Preview" else "Test Clear Voice Now")
        }
      }
    }
  }
}
