package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.CachedVoiceStats
import com.example.ai.configureAppCheck
import com.example.audio.BatchDownloadState
import com.example.audio.DownloadsAudioExporter
import com.example.tts.DeviceVoiceOption
import com.example.ui.components.AiHelperBottomSheet
import com.example.ui.components.BatchDownloadBottomSheet
import com.example.ui.components.DeleteFolderDialog
import com.example.ui.components.ExitAppConfirmDialog
import com.example.ui.components.SessionExitGuardDialog
import com.example.ui.components.ThemedBottomNavBar
import com.example.ui.components.VoiceStudioBottomSheet
import com.example.ui.screens.AudioScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.ExamActiveScreen
import com.example.ui.screens.ExamResultScreen
import com.example.ui.screens.ExamSetupScreen
import com.example.ui.screens.FoldersScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MemorizeDeckScreen
import com.example.ui.screens.MemorizeMenuScreen
import com.example.ui.screens.PracticeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThemeStudioScreen
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.theme.McqTrainerTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.delay

private enum class PendingDownloadAction {
  NONE,
  ONLINE_DOWNLOAD,
  ONLINE_SYNC,
  BATCH_DOWNLOAD,
}

private fun hasValidDownloadFolderPermission(
  context: Context,
  persistedAudioFolderUri: String,
  hasStalePermission: Boolean,
): Boolean {
  if (persistedAudioFolderUri.isBlank() || hasStalePermission) return false
  val parsed = runCatching { Uri.parse(persistedAudioFolderUri) }.getOrNull() ?: return false
  return context.contentResolver.persistedUriPermissions.any {
    it.uri == parsed && it.isWritePermission
  }
}

class MainActivity : ComponentActivity() {
  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
      val isSynthesizing by viewModel.isSynthesizing.collectAsStateWithLifecycle()
      val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
      val previewingElevenLabsVoiceId by
        viewModel.previewingElevenLabsVoiceId.collectAsStateWithLifecycle()
      val offlineVoiceSummary by viewModel.offlineVoiceSummary.collectAsStateWithLifecycle()
      val availableDeviceVoices by viewModel.availableDeviceVoices.collectAsStateWithLifecycle()
      val cachedVoiceStats by viewModel.cachedVoiceStats.collectAsStateWithLifecycle()
      val batchDownloadState by viewModel.batchDownloadState.collectAsStateWithLifecycle()
      val exitApp by viewModel.exitAppEvent.collectAsStateWithLifecycle()

      LaunchedEffect(exitApp) {
        if (exitApp) {
          viewModel.acknowledgeExitEvent()
          finish()
        }
      }

      McqTrainerTheme(themeSpec = uiState.currentTheme) {
        McqTrainerAppRoot(
          viewModel = viewModel,
          uiState = uiState,
          isSpeaking = isSpeaking,
          isSynthesizing = isSynthesizing,
          voiceError = voiceError,
          previewingElevenLabsVoiceId = previewingElevenLabsVoiceId,
          offlineVoiceSummary = offlineVoiceSummary,
          availableDeviceVoices = availableDeviceVoices,
          cachedVoiceStats = cachedVoiceStats,
          batchDownloadState = batchDownloadState,
        )
      }
    }
  }
}

@Composable
private fun McqTrainerAppRoot(
  viewModel: MainViewModel,
  uiState: com.example.ui.viewmodel.MainUiState,
  isSpeaking: Boolean,
  isSynthesizing: Boolean,
  voiceError: String?,
  previewingElevenLabsVoiceId: String?,
  offlineVoiceSummary: String,
  availableDeviceVoices: List<DeviceVoiceOption>,
  cachedVoiceStats: CachedVoiceStats,
  batchDownloadState: BatchDownloadState,
) {
  val context = LocalContext.current
  var pendingDownloadAction by remember { mutableStateOf(PendingDownloadAction.NONE) }
  var showFolderPermissionDialog by remember { mutableStateOf(false) }
  val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
  var minPreloaderElapsed by remember { mutableStateOf(isRobolectric) }
  LaunchedEffect(Unit) {
    if (!isRobolectric) {
      delay(1800L)
      minPreloaderElapsed = true
    }
  }
  val showPreloader = !uiState.isAppReady || !minPreloaderElapsed
  val hasDownloadFolderPermission =
    hasValidDownloadFolderPermission(
      context = context,
      persistedAudioFolderUri = uiState.persistedAudioFolderUri,
      hasStalePermission = uiState.audioSyncResult?.hasStalePermission == true,
    )

  // Intercept every Back press to protect active sessions and confirm app exit
  BackHandler(enabled = true) { viewModel.handleBackPress() }

  val folderPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        viewModel.importFolderTree(uri)
      }
    }

  val audioSyncFolderPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }.onFailure {
          runCatching {
            context.contentResolver.takePersistableUriPermission(
              uri,
              Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
          }
        }
        viewModel.linkAndSyncAudioFolder(uri)
      }
    }

  val downloadPermissionPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val action = pendingDownloadAction
      pendingDownloadAction = PendingDownloadAction.NONE
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }.onFailure {
          runCatching {
            context.contentResolver.takePersistableUriPermission(
              uri,
              Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
          }
        }
        viewModel.linkAudioFolderAndRunPending(
          uri = uri,
          runOnlineDownload = action == PendingDownloadAction.ONLINE_DOWNLOAD,
          runOnlineSync = action == PendingDownloadAction.ONLINE_SYNC,
          runBatchDownload = action == PendingDownloadAction.BATCH_DOWNLOAD,
        )
      } else {
        viewModel.notifyDownloadFolderPermissionDenied()
      }
    }

  fun requestDownloadWithFolderPermission(action: PendingDownloadAction) {
    if (hasDownloadFolderPermission) {
      when (action) {
        PendingDownloadAction.ONLINE_DOWNLOAD -> viewModel.downloadOnlineLibrary()
        PendingDownloadAction.ONLINE_SYNC -> viewModel.syncOnlineLibrary(silent = false)
        PendingDownloadAction.BATCH_DOWNLOAD -> viewModel.startBatchDownload()
        PendingDownloadAction.NONE -> Unit
      }
    } else {
      pendingDownloadAction = action
      showFolderPermissionDialog = true
    }
  }

  val zipPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.importZipFile(uri)
    }

  val jsonMultiPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) viewModel.importJsonFiles(uris)
    }

  val batchJsonPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.loadExternalJsonForBatch(uri)
    }

  val backupSavePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
      uri ->
      if (uri != null) {
        viewModel.buildBackupJson { json ->
          runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
              out.write(json.toByteArray(StandardCharsets.UTF_8))
            }
          }
        }
      }
    }

  val restoreFilePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        val text =
          runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
              BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
            }
          }.getOrNull()
        if (!text.isNullOrBlank()) {
          viewModel.restoreBackup(text) {}
        }
      }
    }

  val showBottomBar =
    uiState.screen in
      setOf(
        AppScreen.LIBRARY,
        AppScreen.FOLDERS,
        AppScreen.AUDIO,
        AppScreen.IMPORT,
        AppScreen.THEMES,
        AppScreen.BACKUP,
      )

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showBottomBar) {
          ThemedBottomNavBar(
            currentScreen = uiState.screen,
            onSelectTab = viewModel::navigateTab,
          )
        }
      },
    ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Box(modifier = Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        Crossfade(
          targetState = uiState.screen,
          animationSpec = tween(durationMillis = 220),
          label = "screenCrossfade",
        ) { screen ->
          when (screen) {
            AppScreen.LIBRARY ->
              LibraryScreen(
                state = uiState,
                onOpenFolders = { viewModel.navigateTab(AppScreen.FOLDERS) },
                onOpenThemes = { viewModel.navigateTab(AppScreen.THEMES) },
                onOpenAiHelper = { viewModel.setAiHelperSheetVisible(true) },
                onOpenVoiceStudio = { viewModel.setVoiceStudioSheetVisible(true) },
                onOpenSettings = viewModel::openSettings,
                onOpenImportTab = { viewModel.navigateTab(AppScreen.IMPORT) },
                onStartPractice = viewModel::startPractice,
                onOpenMemorize = viewModel::openMemorizeMenu,
                onOpenExam = viewModel::openExamSetup,
                onResumePausedSession = viewModel::resumePausedSession,
                onDiscardPausedSession = viewModel::discardPausedSession,
                onDismissBanner = viewModel::clearStatusBanner,
              )

            AppScreen.FOLDERS ->
              FoldersScreen(
                state = uiState,
                onBreadcrumbClick = viewModel::navigateToBreadcrumb,
                onEnterFolder = viewModel::enterFolder,
                onStudyScope = viewModel::openFileOrFolderForStudy,
                onDeleteFolder = viewModel::requestDeleteCurrentFolder,
                onOpenImportTab = { viewModel.navigateTab(AppScreen.IMPORT) },
              )

            AppScreen.AUDIO ->
              AudioScreen(
                state = uiState,
                downloadState = batchDownloadState,
                offlineVoiceSummary = offlineVoiceSummary,
                previewingElevenLabsVoiceId = previewingElevenLabsVoiceId,
                isPreviewSynthesizing = isSynthesizing,
                isPreviewPlaying = isSpeaking,
                voicePreviewError = voiceError,
                onEnterAudioFolder = viewModel::enterAudioFolder,
                onAudioBreadcrumbClick = viewModel::navigateAudioBreadcrumb,
                onClearExternalAudioTarget = viewModel::clearExternalAudioTarget,
                onPickExternalJsonFile = {
                  batchJsonPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onSelectMode = viewModel::selectBatchMode,
                onSelectScope = viewModel::selectBatchScope,
                onAddApiKey = viewModel::addGeminiApiKey,
                onSelectApiKey = viewModel::selectActiveApiKey,
                onDeleteApiKey = viewModel::deleteGeminiApiKey,
                onToggleAutoRotateApiKey = viewModel::setAutoRotateApiKey,
                onChangeGeminiInterval = viewModel::setGeminiIntervalSeconds,
                onAddElevenLabsApiKey = viewModel::addElevenLabsApiKey,
                onSelectElevenLabsApiKey = viewModel::selectActiveElevenLabsApiKey,
                onDeleteElevenLabsApiKey = viewModel::deleteElevenLabsApiKey,
                onToggleAutoRotateElevenLabsKey = viewModel::setAutoRotateElevenLabsKey,
                onSelectElevenLabsVoiceId = viewModel::setElevenLabsVoiceId,
                onSelectElevenLabsModelId = viewModel::setElevenLabsModelId,
                onPreviewElevenLabsVoice = viewModel::previewElevenLabsVoice,
                onStopVoicePreview = viewModel::stopSpeaking,
                onChangeElevenLabsInterval = viewModel::setElevenLabsIntervalSeconds,
                onStartDownload = {
                  requestDownloadWithFolderPermission(PendingDownloadAction.BATCH_DOWNLOAD)
                },
                onCancelDownload = viewModel::cancelBatchDownload,
                onOpenVoiceStudio = { viewModel.setVoiceStudioSheetVisible(true) },
                onOpenSettings = viewModel::openSettings,
                onPickAudioSyncFolder = {
                  audioSyncFolderPicker.launch(null)
                },
                onRefreshAudioFolderSync = { viewModel.refreshAudioFolderSync(silent = false) },
                hasDownloadFolderPermission = hasDownloadFolderPermission,
                onOnlineDownload = {
                  requestDownloadWithFolderPermission(PendingDownloadAction.ONLINE_DOWNLOAD)
                },
                onOnlineSync = {
                  requestDownloadWithFolderPermission(PendingDownloadAction.ONLINE_SYNC)
                },
              )

            AppScreen.IMPORT ->
              ImportScreen(
                isImporting = uiState.isImporting,
                persistedSourceFolderUri = uiState.persistedSourceFolderUri,
                isSyncingSourceFolder = uiState.isSyncingSourceFolder,
                statusBanner = uiState.statusBanner,
                onBack = { viewModel.navigateTab(AppScreen.LIBRARY) },
                onPickFolder = { folderPicker.launch(null) },
                onRefreshSourceFolder = { viewModel.refreshPersistedSourceFolder(silent = false) },
                onPickZip = {
                  zipPicker.launch(
                    arrayOf(
                      "application/zip",
                      "application/x-zip-compressed",
                      "application/octet-stream",
                    )
                  )
                },
                onPickJsonFiles = {
                  jsonMultiPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onImportRawJson = viewModel::importRawJsonText,
                onOpenAiHelper = { viewModel.setAiHelperSheetVisible(true) },
                onlineLibraryEnabled = uiState.onlineLibraryEnabled,
                isOnlineDownloading = uiState.isOnlineDownloading,
                isOnlineSyncing = uiState.isOnlineSyncing,
                onlineProgressCompleted = uiState.onlineProgressCompleted,
                onlineProgressTotal = uiState.onlineProgressTotal,
                onlineProgressLabel = uiState.onlineProgressLabel,
                onlineStatusMessage = uiState.onlineLibraryStatusMessage,
                hasDownloadFolderPermission = hasDownloadFolderPermission,
                onOnlineDownload = {
                  requestDownloadWithFolderPermission(PendingDownloadAction.ONLINE_DOWNLOAD)
                },
                onOnlineSync = {
                  requestDownloadWithFolderPermission(PendingDownloadAction.ONLINE_SYNC)
                },
              )

            AppScreen.THEMES ->
              ThemeStudioScreen(
                selectedThemeId = uiState.currentTheme.id,
                onSelectTheme = viewModel::selectTheme,
              )

            AppScreen.BACKUP ->
              BackupScreen(
                questions = uiState.allQuestions,
                onBack = { viewModel.navigateTab(AppScreen.LIBRARY) },
                onExportBackupText = viewModel::buildBackupJson,
                onSaveBackupFile = { backupSavePicker.launch("mcq_trainer_backup.json") },
                onRestoreBackupText = viewModel::restoreBackup,
                onPickRestoreFile = {
                  restoreFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onOpenSettings = viewModel::openSettings,
              )

            AppScreen.SETTINGS ->
              SettingsScreen(
                voiceSettings = uiState.voiceSettings,
                persistedSourceFolderUri = uiState.persistedSourceFolderUri,
                isSyncingSourceFolder = uiState.isSyncingSourceFolder,
                statusBanner = uiState.statusBanner,
                cachedVoiceStats = cachedVoiceStats,
                offlineVoiceSummary = offlineVoiceSummary,
                onBack = viewModel::closeSettings,
                onToggleAutoDownloadInPractice = viewModel::setAutoDownloadAudioInPractice,
                onRefreshSourceFolder = { viewModel.refreshPersistedSourceFolder(silent = false) },
                onPickSourceFolder = { folderPicker.launch(null) },
                onOpenVoiceStudio = { viewModel.setVoiceStudioSheetVisible(true) },
                onOpenAudioTab = { viewModel.navigateTab(AppScreen.AUDIO) },
                onClearSavedAudio = viewModel::clearSavedAudioCache,
                persistedAudioFolderUri = uiState.persistedAudioFolderUri,
                isSyncingAudioFolder = uiState.isSyncingAudioFolder,
                audioSyncMessage = uiState.audioSyncStatusMessage,
                onPickAudioSyncFolder = {
                  audioSyncFolderPicker.launch(
                    com.example.audio.DownloadsAudioExporter.suggestedInitialDownloadsUri()
                  )
                },
                onRefreshAudioSync = { viewModel.refreshAudioFolderSync(silent = false) },
                persistedDriveSourceUrl = uiState.persistedDriveSourceUrl,
                isSyncingDriveSource = uiState.isSyncingDriveSource,
                onRefreshDriveSourceFolder = { viewModel.refreshDriveSourceFolder(silent = false) },
                persistedDriveAudioUrl = uiState.persistedDriveAudioUrl,
              )

            AppScreen.PRACTICE ->
              uiState.practice?.let { pState ->
                PracticeScreen(
                  state = pState,
                  autoReadTts = uiState.autoReadTts,
                  isSpeaking = isSpeaking,
                  isSynthesizing = isSynthesizing,
                  onBack = viewModel::handleBackPress,
                  onSpeakQuestion = viewModel::speakQuestion,
                  onStopSpeaking = viewModel::stopSpeaking,
                  onToggleAutoRead = viewModel::toggleAutoReadTts,
                  onOpenVoiceStudio = { viewModel.setVoiceStudioSheetVisible(true) },
                  onPickOption = viewModel::pickPracticeOption,
                  onNextQuestion = viewModel::nextPracticeQuestion,
                  onFinishToLibrary = viewModel::finishPracticeToLibrary,
                )
              }

            AppScreen.MEMORIZE_MENU ->
              MemorizeMenuScreen(
                scopedQuestions = uiState.scopedQuestions,
                emptyMessage = uiState.emptySessionMessage,
                onBack = viewModel::handleBackPress,
                onStartDeck = viewModel::startMemorizeDeck,
              )

            AppScreen.MEMORIZE_DECK ->
              uiState.memorize?.let { mState ->
                MemorizeDeckScreen(
                  state = mState,
                  isSpeaking = isSpeaking,
                  isSynthesizing = isSynthesizing,
                  onBack = viewModel::handleBackPress,
                  onSpeakCard = viewModel::speakCurrentFlashcard,
                  onStopSpeaking = viewModel::stopSpeaking,
                  onToggleAutoRead = viewModel::toggleMemorizeAutoRead,
                  onChangeAutoWaitSeconds = viewModel::setMemorizeAutoWaitSeconds,
                  onOpenVoiceStudio = { viewModel.setVoiceStudioSheetVisible(true) },
                  onShowAnswer = viewModel::showMemorizeAnswer,
                  onRate = viewModel::rateMemorizeCard,
                  onBackToMemorize = { viewModel.closeMemorizeDeck(toLibrary = false) },
                  onBackToLibrary = { viewModel.closeMemorizeDeck(toLibrary = true) },
                )
              }

            AppScreen.EXAM_SETUP ->
              ExamSetupScreen(
                setup = uiState.examSetup,
                scopeName = uiState.currentPath.lastOrNull() ?: "your library",
                scopedCount = uiState.scopedQuestions.size,
                categories = uiState.folderChildren,
                onBack = viewModel::handleBackPress,
                onSelectMode = viewModel::updateExamMode,
                onToggleCategory = viewModel::toggleExamCategory,
                onUpdateInputs = viewModel::updateExamInputs,
                onStartExam = viewModel::startExam,
              )

            AppScreen.EXAM_ACTIVE ->
              uiState.activeExam?.let { exam ->
                ExamActiveScreen(
                  exam = exam,
                  onBack = viewModel::handleBackPress,
                  onSelectAnswer = viewModel::selectExamAnswer,
                  onJumpToQuestion = viewModel::jumpToExamQuestion,
                  onSubmitExam = viewModel::submitExam,
                )
              }

            AppScreen.EXAM_RESULT ->
              uiState.examResult?.let { result ->
                ExamResultScreen(
                  result = result,
                  onBackToLibrary = viewModel::closeExamResultToLibrary,
                )
              }
            }
          }
        }
      }
    }

    AnimatedVisibility(
      visible = showPreloader,
      exit = fadeOut(animationSpec = tween(durationMillis = 280)),
    ) {
      StartupPreloaderOverlay()
    }
  }

  // Modal Sheets & Safety Dialogs
  if (uiState.showAiHelperSheet) {
    AiHelperBottomSheet(onDismiss = { viewModel.setAiHelperSheetVisible(false) })
  }

  if (uiState.showVoiceStudioSheet) {
    VoiceStudioBottomSheet(
      voiceSettings = uiState.voiceSettings,
      offlineVoiceSummary = offlineVoiceSummary,
      availableDeviceVoices = availableDeviceVoices,
      cachedVoiceStats = cachedVoiceStats,
      isSpeaking = isSpeaking,
      isSynthesizing = isSynthesizing,
      voiceError = voiceError,
      previewingElevenLabsVoiceId = previewingElevenLabsVoiceId,
      onToggleHumanAiVoice = viewModel::setUseHumanAiVoice,
      onSelectHumanProvider = viewModel::setHumanVoiceProvider,
      onSelectAiVoice = viewModel::setAiVoiceName,
      onSelectDeviceVoice = viewModel::setDeviceVoiceName,
      onToggleAiQuotaSaver = viewModel::setAiQuotaSaver,
      onAddApiKey = viewModel::addGeminiApiKey,
      onSelectApiKey = viewModel::selectActiveApiKey,
      onDeleteApiKey = viewModel::deleteGeminiApiKey,
      onToggleAutoRotateApiKey = viewModel::setAutoRotateApiKey,
      onAddElevenLabsApiKey = viewModel::addElevenLabsApiKey,
      onSelectElevenLabsApiKey = viewModel::selectActiveElevenLabsApiKey,
      onDeleteElevenLabsApiKey = viewModel::deleteElevenLabsApiKey,
      onToggleAutoRotateElevenLabsKey = viewModel::setAutoRotateElevenLabsKey,
      onSelectElevenLabsVoiceId = viewModel::setElevenLabsVoiceId,
      onSelectElevenLabsModelId = viewModel::setElevenLabsModelId,
      onPreviewElevenLabsVoice = viewModel::previewElevenLabsVoice,
      onChangeRate = viewModel::setSpeechRate,
      onChangePitch = viewModel::setSpeechPitch,
      onPreviewVoice = viewModel::previewVoice,
      onStopVoice = viewModel::stopSpeaking,
      onInstallOfflineHdVoices = {
        runCatching { context.startActivity(viewModel.openInstallTtsDataIntent()) }
      },
      onOpenSystemTtsSettings = {
        runCatching { context.startActivity(viewModel.openTtsSettingsIntent()) }
      },
      onClearSavedAudio = viewModel::clearSavedAudioCache,
      onOpenBatchDownload = viewModel::openAudioTabFromStudio,
      onOpenSettings = viewModel::openSettings,
      onDismiss = {
        viewModel.clearVoiceError()
        viewModel.setVoiceStudioSheetVisible(false)
      },
    )
  }

  if (uiState.showBatchDownloadSheet) {
    BatchDownloadBottomSheet(
      availableTargets = uiState.batchTargets,
      selectedTarget = uiState.selectedBatchTarget,
      selectedMode = uiState.selectedBatchMode,
      selectedScope = uiState.selectedBatchScope,
      voiceSettings = uiState.voiceSettings,
      downloadState = batchDownloadState,
      onSelectTarget = viewModel::selectBatchTarget,
      onPickExternalJsonFile = {
        batchJsonPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
      },
      onSelectMode = viewModel::selectBatchMode,
      onSelectScope = viewModel::selectBatchScope,
      onAddApiKey = viewModel::addGeminiApiKey,
      onSelectApiKey = viewModel::selectActiveApiKey,
      onDeleteApiKey = viewModel::deleteGeminiApiKey,
      onToggleAutoRotateApiKey = viewModel::setAutoRotateApiKey,
      onChangeGeminiInterval = viewModel::setGeminiIntervalSeconds,
      onStartDownload = {
        requestDownloadWithFolderPermission(PendingDownloadAction.BATCH_DOWNLOAD)
      },
      onCancelDownload = viewModel::cancelBatchDownload,
      onDismiss = viewModel::closeBatchDownloadSheet,
    )
  }

  if (uiState.showAppExitDialog) {
    ExitAppConfirmDialog(
      onStay = viewModel::dismissAppExitDialog,
      onConfirmExit = viewModel::confirmAppExit,
    )
  }

  if (uiState.showSessionExitGuard) {
    val isExam = uiState.screen == AppScreen.EXAM_ACTIVE
    SessionExitGuardDialog(
      isExam = isExam,
      onContinue = viewModel::dismissSessionExitGuard,
      onPauseAndSave = viewModel::pauseSessionAndGoToLibrary,
      onSubmitExamNow = if (isExam) viewModel::submitExam else null,
      onDiscard = viewModel::discardActiveSessionAndExit,
    )
  }

  if (showFolderPermissionDialog) {
    AlertDialog(
      onDismissRequest = {
        showFolderPermissionDialog = false
        pendingDownloadAction = PendingDownloadAction.NONE
      },
      modifier = Modifier.testTag("download_folder_permission_dialog"),
      title = {
        Text(
          text = "ডাউনলোড ফোল্ডার পারমিশন",
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text =
            "ফোনে ফাইল ও অডিও সংরক্ষণের জন্য একটি ফোল্ডারের পারমিশন প্রয়োজন। নিচের বাটনে চাপ দিয়ে Download বা Documents-এর ভেতরে একটি ফোল্ডার (যেমন: MCQ_Trainer_Audio) বেছে 'Use this folder / Allow' দিন।"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showFolderPermissionDialog = false
            viewModel.notifyAwaitingDownloadFolderPermission()
            downloadPermissionPicker.launch(null)
          },
          modifier = Modifier.testTag("confirm_folder_permission_btn"),
        ) {
          Text("ফোল্ডার পারমিশন দিন")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showFolderPermissionDialog = false
            pendingDownloadAction = PendingDownloadAction.NONE
            viewModel.notifyDownloadFolderPermissionDenied()
          },
          modifier = Modifier.testTag("cancel_folder_permission_btn"),
        ) {
          Text("বাতিল")
        }
      },
    )
  }

  if (uiState.showDeleteFolderConfirm && uiState.currentPath.isNotEmpty()) {
    DeleteFolderDialog(
      folderName = uiState.currentPath.last(),
      questionCount = uiState.scopedQuestions.size,
      onCancel = viewModel::dismissDeleteFolder,
      onConfirm = viewModel::confirmDeleteCurrentFolder,
    )
  }
}

@Composable
fun StartupPreloaderOverlay(modifier: Modifier = Modifier) {
  val spec = LocalAppThemeSpec.current
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Brush.linearGradient(listOf(spec.semantic.heroStart, spec.semantic.heroEnd)))
        .windowInsetsPadding(WindowInsets.statusBars)
        .navigationBarsPadding()
        .padding(horizontal = 24.dp, vertical = 32.dp)
        .testTag("startup_preloader"),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        modifier = Modifier.size(80.dp),
        shape = RoundedCornerShape(24.dp),
        color = Color.White.copy(alpha = 0.18f),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.MenuBook,
            contentDescription = "MCQ Trainer",
            tint = Color.White,
            modifier = Modifier.size(40.dp),
          )
        }
      }
      Text(
        text = "MCQ Trainer",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
      )
      Text(
        text = "প্রস্তুত হচ্ছে…",
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.85f),
      )
      LinearProgressIndicator(
        modifier =
          Modifier.width(210.dp)
            .height(6.dp)
            .clip(CircleShape)
            .testTag("preloader_progress"),
        color = Color.White,
        trackColor = Color.White.copy(alpha = 0.25f),
        strokeCap = StrokeCap.Round,
      )
    }

    Column(
      modifier = Modifier.align(Alignment.BottomCenter),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Developed by Mehedi Hasan",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("preloader_developer_text"),
      )
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.16f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Phone,
            contentDescription = "WhatsApp",
            tint = Color.White,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "WhatsApp: 01987338962",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("preloader_whatsapp_text"),
          )
        }
      }
    }
  }
}
