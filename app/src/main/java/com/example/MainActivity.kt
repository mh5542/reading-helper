package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.CachedVoiceStats
import com.example.ai.configureAppCheck
import com.example.audio.BatchDownloadState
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
import com.example.ui.theme.McqTrainerTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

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
                onOnlineDownload = viewModel::downloadOnlineLibrary,
                onOnlineSync = { viewModel.syncOnlineLibrary(silent = false) },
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
                onStartDownload = viewModel::startBatchDownload,
                onCancelDownload = viewModel::cancelBatchDownload,
                onOpenVoiceStudio = { viewModel.setVoiceStudioSheetVisible(true) },
                onOpenSettings = viewModel::openSettings,
                onPickAudioSyncFolder = {
                  audioSyncFolderPicker.launch(
                    com.example.audio.DownloadsAudioExporter.suggestedInitialDownloadsUri()
                  )
                },
                onRefreshAudioFolderSync = { viewModel.refreshAudioFolderSync(silent = false) },
                onOnlineDownload = viewModel::downloadOnlineLibrary,
                onOnlineSync = { viewModel.syncOnlineLibrary(silent = false) },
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
                onlineStatusMessage = uiState.onlineLibraryStatusMessage,
                onOnlineDownload = viewModel::downloadOnlineLibrary,
                onOnlineSync = { viewModel.syncOnlineLibrary(silent = false) },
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
      onStartDownload = viewModel::startBatchDownload,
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

  if (uiState.showDeleteFolderConfirm && uiState.currentPath.isNotEmpty()) {
    DeleteFolderDialog(
      folderName = uiState.currentPath.last(),
      questionCount = uiState.scopedQuestions.size,
      onCancel = viewModel::dismissDeleteFolder,
      onConfirm = viewModel::confirmDeleteCurrentFolder,
    )
  }
}
