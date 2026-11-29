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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.ElevenLabsModels
import com.example.ai.ElevenLabsVoicePresets
import com.example.data.local.GeminiApiKeyEntry
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.theme.MonoTelemetryFamily

@Composable
fun GeminiApiKeyManagerCard(
  apiKeys: List<GeminiApiKeyEntry>,
  activeApiKeyId: String,
  autoRotateApiKey: Boolean,
  isBusy: Boolean = false,
  highlightWarning: Boolean = false,
  onAddApiKey: (label: String, key: String) -> Unit,
  onSelectApiKey: (String) -> Unit,
  onDeleteApiKey: (String) -> Unit,
  onToggleAutoRotate: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  ProviderApiKeyManagerCard(
    title = "Gemini API Keys (${apiKeys.size})",
    emptyHint =
      "এখনো কোনো Gemini API Key যোগ করা হয়নি। একাধিক Key যোগ করে রাখলে একটির কোটা পূর্ণ হলে সাথে সাথে অন্যটি দিয়ে ডাউনলোড শেষ করতে পারবেন।",
    nonEmptyHint =
      "একটি Key-এর কোটা পূর্ণ হলে নিচ থেকে অন্য Key সিলেক্ট করুন অথবা নতুন Key যোগ করে ডাউনলোড সম্পন্ন করুন।",
    keyInputLabel = "Gemini API Key (AIza...)",
    getKeyUrl = "https://aistudio.google.com/apikey",
    itemTagPrefix = "api_key_item_",
    deleteTagPrefix = "delete_api_key_",
    labelInputTag = "gemini_api_key_label_input",
    keyInputTag = "gemini_api_key_input",
    addButtonTag = "add_gemini_api_key_btn",
    autoRotateSwitchTag = "auto_rotate_key_switch",
    apiKeys = apiKeys,
    activeApiKeyId = activeApiKeyId,
    autoRotateApiKey = autoRotateApiKey,
    isBusy = isBusy,
    highlightWarning = highlightWarning,
    onAddApiKey = onAddApiKey,
    onSelectApiKey = onSelectApiKey,
    onDeleteApiKey = onDeleteApiKey,
    onToggleAutoRotate = onToggleAutoRotate,
    modifier = modifier,
  )
}

@Composable
fun ElevenLabsApiKeyManagerCard(
  apiKeys: List<GeminiApiKeyEntry>,
  activeApiKeyId: String,
  autoRotateApiKey: Boolean,
  isBusy: Boolean = false,
  highlightWarning: Boolean = false,
  onAddApiKey: (label: String, key: String) -> Unit,
  onSelectApiKey: (String) -> Unit,
  onDeleteApiKey: (String) -> Unit,
  onToggleAutoRotate: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  ProviderApiKeyManagerCard(
    title = "ElevenLabs API Keys (${apiKeys.size})",
    emptyHint =
      "এখনো কোনো ElevenLabs API Key যোগ করা হয়নি। আপনার ElevenLabs অ্যাকাউন্ট থেকে API Key (sk_...) এনে এখানে যোগ করুন — একাধিক Key রাখলে একটির ক্রেডিট শেষ হলে অন্যটিতে সুইচ করবে।",
    nonEmptyHint =
      "একটি Key-এর ক্রেডিট শেষ হলে নিচ থেকে অন্য ElevenLabs Key সিলেক্ট করুন অথবা নতুন Key যোগ করুন।",
    keyInputLabel = "ElevenLabs API Key (sk_...)",
    getKeyUrl = "https://elevenlabs.io/app/settings/api-keys",
    itemTagPrefix = "elevenlabs_api_key_item_",
    deleteTagPrefix = "delete_elevenlabs_api_key_",
    labelInputTag = "elevenlabs_api_key_label_input",
    keyInputTag = "elevenlabs_api_key_input",
    addButtonTag = "add_elevenlabs_api_key_btn",
    autoRotateSwitchTag = "auto_rotate_elevenlabs_key_switch",
    apiKeys = apiKeys,
    activeApiKeyId = activeApiKeyId,
    autoRotateApiKey = autoRotateApiKey,
    isBusy = isBusy,
    highlightWarning = highlightWarning,
    onAddApiKey = onAddApiKey,
    onSelectApiKey = onSelectApiKey,
    onDeleteApiKey = onDeleteApiKey,
    onToggleAutoRotate = onToggleAutoRotate,
    modifier = modifier,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElevenLabsVoiceAndModelCard(
  selectedVoiceId: String,
  selectedModelId: String,
  isBusy: Boolean = false,
  activePreviewVoiceId: String? = null,
  isPreviewSynthesizing: Boolean = false,
  isPreviewPlaying: Boolean = false,
  previewError: String? = null,
  onSelectVoiceId: (String) -> Unit,
  onSelectModelId: (String) -> Unit,
  onPreviewVoice: (voiceId: String, label: String) -> Unit = { _, _ -> },
  onStopPreview: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val isPresetVoice = ElevenLabsVoicePresets.all.any { it.id == selectedVoiceId }
  var customVoiceDraft by remember(selectedVoiceId) {
    mutableStateOf(if (isPresetVoice) "" else selectedVoiceId)
  }

  ThemedCard(modifier = modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.RecordVoiceOver,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "ElevenLabs ভয়েস ও মডেল",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }

      Text(
        text = "মডেল বেছে নিন (বাংলা উচ্চারণের জন্য Eleven v3 সেরা):",
        style = MaterialTheme.typography.labelLarge,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ElevenLabsModels.all.forEach { model ->
          val selected = selectedModelId == model.id
          FilterChip(
            selected = selected,
            enabled = !isBusy,
            onClick = { onSelectModelId(model.id) },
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
            label = { Text(model.label) },
            modifier = Modifier.testTag("elevenlabs_model_${model.id}"),
          )
        }
      }

      Text(
        text = "ভয়েস শুনে বেছে নিন ('শুনুন' চেপে কণ্ঠ পরীক্ষা করুন):",
        style = MaterialTheme.typography.labelLarge,
      )
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ElevenLabsVoicePresets.all.forEach { preset ->
          val selected = selectedVoiceId == preset.id
          val isThisPreviewing =
            activePreviewVoiceId == preset.id && (isPreviewSynthesizing || isPreviewPlaying)
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !isBusy) {
                  customVoiceDraft = ""
                  onSelectVoiceId(preset.id)
                }
                .testTag("elevenlabs_voice_${preset.label.lowercase()}"),
            shape = RoundedCornerShape(12.dp),
            color =
              if (selected) spec.semantic.tint
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border =
              BorderStroke(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else spec.semantic.borderSubtle,
              ),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              RadioButton(
                selected = selected,
                onClick =
                  if (!isBusy) {
                    {
                      customVoiceDraft = ""
                      onSelectVoiceId(preset.id)
                    }
                  } else null,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = preset.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              FilledTonalButton(
                onClick = {
                  if (isThisPreviewing) {
                    onStopPreview()
                  } else {
                    onPreviewVoice(preset.id, preset.label)
                  }
                },
                enabled = !isBusy,
                modifier =
                  Modifier.heightIn(min = 48.dp)
                    .testTag("elevenlabs_preview_${preset.label.lowercase()}"),
                shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
              ) {
                if (activePreviewVoiceId == preset.id && isPreviewSynthesizing) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("থামান", style = MaterialTheme.typography.labelMedium)
                } else if (isThisPreviewing) {
                  Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Stop ${preset.label} preview",
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text("থামান", style = MaterialTheme.typography.labelMedium)
                } else {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Listen to ${preset.label}",
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text("শুনুন", style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }
        }
      }

      if (!previewError.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = spec.semantic.dangerContainer,
          border = BorderStroke(1.dp, spec.semantic.danger),
          modifier = Modifier.fillMaxWidth().testTag("elevenlabs_preview_error"),
        ) {
          Text(
            text = previewError,
            style = MaterialTheme.typography.bodySmall,
            color = spec.semantic.danger,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      OutlinedTextField(
        value = customVoiceDraft,
        onValueChange = { customVoiceDraft = it },
        enabled = !isBusy,
        singleLine = true,
        label = { Text("কাস্টম ElevenLabs Voice ID (ঐচ্ছিক)") },
        modifier = Modifier.fillMaxWidth().testTag("elevenlabs_custom_voice_input"),
      )
      val trimmedCustom = customVoiceDraft.trim()
      if (trimmedCustom.isNotEmpty()) {
        val isCustomPreviewing =
          activePreviewVoiceId == trimmedCustom && (isPreviewSynthesizing || isPreviewPlaying)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (trimmedCustom != selectedVoiceId) {
            FilledTonalButton(
              onClick = { onSelectVoiceId(trimmedCustom) },
              enabled = !isBusy,
              modifier =
                Modifier.weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("apply_elevenlabs_custom_voice_btn"),
              shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
            ) {
              Text("সেট করুন")
            }
          }
          OutlinedButton(
            onClick = {
              if (isCustomPreviewing) onStopPreview()
              else onPreviewVoice(trimmedCustom, "কাস্টম ভয়েস")
            },
            enabled = !isBusy,
            modifier =
              Modifier.weight(1f)
                .heightIn(min = 48.dp)
                .testTag("elevenlabs_preview_custom_btn"),
            shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          ) {
            Icon(
              imageVector =
                if (isCustomPreviewing) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isCustomPreviewing) "থামান" else "কাস্টম শুনুন")
          }
        }
      }
    }
  }
}

@Composable
private fun ProviderApiKeyManagerCard(
  title: String,
  emptyHint: String,
  nonEmptyHint: String,
  keyInputLabel: String,
  getKeyUrl: String,
  itemTagPrefix: String,
  deleteTagPrefix: String,
  labelInputTag: String,
  keyInputTag: String,
  addButtonTag: String,
  autoRotateSwitchTag: String,
  apiKeys: List<GeminiApiKeyEntry>,
  activeApiKeyId: String,
  autoRotateApiKey: Boolean,
  isBusy: Boolean,
  highlightWarning: Boolean,
  onAddApiKey: (label: String, key: String) -> Unit,
  onSelectApiKey: (String) -> Unit,
  onDeleteApiKey: (String) -> Unit,
  onToggleAutoRotate: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val spec = LocalAppThemeSpec.current
  var labelInput by remember { mutableStateOf("") }
  var keyInput by remember { mutableStateOf("") }
  var revealKey by remember { mutableStateOf(false) }

  val resolvedActiveId =
    apiKeys.firstOrNull { it.id == activeApiKeyId }?.id ?: apiKeys.firstOrNull()?.id.orEmpty()

  ThemedCard(
    modifier = modifier.fillMaxWidth(),
    containerColor =
      if (highlightWarning) spec.semantic.dangerContainer.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.surface,
    borderColor =
      if (highlightWarning) spec.semantic.danger
      else if (apiKeys.isNotEmpty()) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
      else spec.semantic.borderSubtle,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Key,
            contentDescription = null,
            tint = if (highlightWarning) spec.semantic.danger else MaterialTheme.colorScheme.primary,
          )
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        TextButton(
          onClick = { openExternalUrl(context, getKeyUrl) },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Get Key")
          Spacer(Modifier.width(4.dp))
          Icon(Icons.Filled.OpenInNew, contentDescription = "Open API Keys page", modifier = Modifier.size(16.dp))
        }
      }

      Text(
        text = if (apiKeys.isEmpty()) emptyHint else nonEmptyHint,
        style = MaterialTheme.typography.bodySmall,
        color = if (highlightWarning && apiKeys.isEmpty()) spec.semantic.danger else MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (apiKeys.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          apiKeys.forEachIndexed { idx, entry ->
            val isSelected = entry.id == resolvedActiveId
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(enabled = !isBusy) { onSelectApiKey(entry.id) }
                  .testTag("$itemTagPrefix$idx"),
              shape = RoundedCornerShape(10.dp),
              color = if (isSelected) spec.semantic.tint else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              border =
                BorderStroke(
                  1.dp,
                  if (isSelected) MaterialTheme.colorScheme.primary else spec.semantic.borderSubtle,
                ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                RadioButton(
                  selected = isSelected,
                  onClick = if (!isBusy) ({ onSelectApiKey(entry.id) }) else null,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = entry.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = entry.maskedKey,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoTelemetryFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (isSelected) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                  ) {
                    Text(
                      text = "Active",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                }
                IconButton(
                  onClick = { onDeleteApiKey(entry.id) },
                  enabled = !isBusy,
                  modifier = Modifier.size(48.dp).testTag("$deleteTagPrefix$idx"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete ${entry.label}",
                    tint = spec.semantic.danger,
                  )
                }
              }
            }
          }
        }
      }

      OutlinedTextField(
        value = labelInput,
        onValueChange = { labelInput = it },
        enabled = !isBusy,
        singleLine = true,
        label = { Text("কী-এর নাম (ঐচ্ছিক, যেমন: Key 1)") },
        modifier = Modifier.fillMaxWidth().testTag(labelInputTag),
      )

      OutlinedTextField(
        value = keyInput,
        onValueChange = { keyInput = it },
        enabled = !isBusy,
        singleLine = true,
        label = { Text(keyInputLabel) },
        visualTransformation =
          if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(
            onClick = { revealKey = !revealKey },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = if (revealKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (revealKey) "Hide API Key" else "Show API Key",
            )
          }
        },
        modifier = Modifier.fillMaxWidth().testTag(keyInputTag),
      )

      FilledTonalButton(
        onClick = {
          val trimmed = keyInput.trim()
          if (trimmed.isNotEmpty()) {
            onAddApiKey(labelInput.trim(), trimmed)
            labelInput = ""
            keyInput = ""
          }
        },
        enabled = !isBusy && keyInput.trim().isNotEmpty(),
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(addButtonTag),
        shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
      ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("API Key যোগ ও সিলেক্ট করুন")
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "কোটা/ক্রেডিট শেষ হলে অটোমেটিক পরের Key ব্যবহার",
            style = MaterialTheme.typography.labelLarge,
          )
          Text(
            text = "একাধিক Key সেভ থাকলে একটার কোটা শেষ হলে স্বয়ংক্রিয়ভাবে পরেরটিতে সুইচ করবে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = autoRotateApiKey,
          onCheckedChange = onToggleAutoRotate,
          enabled = !isBusy,
          modifier = Modifier.testTag(autoRotateSwitchTag),
        )
      }
    }
  }
}
