package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CachedVoiceStats
import com.example.audio.AudioFolderSyncManager
import com.example.audio.AudioSyncResult
import com.example.audio.BatchAudioDownloader
import com.example.audio.BatchAudioScope
import com.example.audio.BatchAudioTarget
import com.example.audio.BatchDownloadState
import com.example.audio.BatchVoiceMode
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager
import com.example.data.local.VoiceSettings
import com.example.data.model.ActiveSessionSnapshot
import com.example.data.model.ExamMode
import com.example.data.model.ExamResultSummary
import com.example.data.model.ExamSetupState
import com.example.data.model.FolderSummary
import com.example.data.model.ImportResult
import com.example.data.model.McqQuestion
import com.example.data.model.MemorizeFilter
import com.example.data.model.PracticeMode
import com.example.data.repository.McqRepository
import com.example.tts.DeviceVoiceOption
import com.example.tts.TtsHelper
import com.example.ui.theme.AppThemeSpec
import com.example.ui.theme.AppThemes
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
  LIBRARY,
  FOLDERS,
  AUDIO,
  IMPORT,
  THEMES,
  BACKUP,
  SETTINGS,
  PRACTICE,
  MEMORIZE_MENU,
  MEMORIZE_DECK,
  EXAM_SETUP,
  EXAM_ACTIVE,
  EXAM_RESULT,
}

data class PracticeUiState(
  val mode: PracticeMode = PracticeMode.ALL,
  val questions: List<McqQuestion> = emptyList(),
  val currentIndex: Int = 0,
  val correctCount: Int = 0,
  val selectedOption: Int? = null,
  val answeredCurrent: Boolean = false,
) {
  val isComplete: Boolean
    get() = questions.isNotEmpty() && currentIndex >= questions.size

  val currentQuestion: McqQuestion?
    get() = questions.getOrNull(currentIndex)
}

enum class MemorizeAutoPhase {
  IDLE,
  READING_QUESTION,
  WAITING_FOR_ANSWER,
  READING_ANSWER,
}

data class MemorizeUiState(
  val filter: MemorizeFilter = MemorizeFilter.UNSEEN,
  val questions: List<McqQuestion> = emptyList(),
  val currentIndex: Int = 0,
  val yesCount: Int = 0,
  val noCount: Int = 0,
  val answerShown: Boolean = false,
  val autoReadActive: Boolean = false,
  val autoWaitSeconds: Int = 4,
  val autoPhase: MemorizeAutoPhase = MemorizeAutoPhase.IDLE,
  val autoCountdownSeconds: Int = 0,
) {
  val isComplete: Boolean
    get() = questions.isNotEmpty() && currentIndex >= questions.size

  val currentQuestion: McqQuestion?
    get() = questions.getOrNull(currentIndex)
}

data class ActiveExamUiState(
  val questions: List<McqQuestion> = emptyList(),
  val selectedAnswers: List<Int> = emptyList(),
  val currentIndex: Int = 0,
  val endTimeMillis: Long = 0L,
  val remainingSeconds: Long = 0L,
  val negativeMarkPerWrong: Double = 0.25,
) {
  val currentQuestion: McqQuestion?
    get() = questions.getOrNull(currentIndex)
}

data class MainUiState(
  val screen: AppScreen = AppScreen.LIBRARY,
  val previousNonSettingsScreen: AppScreen = AppScreen.LIBRARY,
  val currentPath: List<String> = emptyList(),
  val audioBrowserPath: List<String> = emptyList(),
  val externalAudioTarget: BatchAudioTarget? = null,
  val allQuestions: List<McqQuestion> = emptyList(),
  val currentTheme: AppThemeSpec = AppThemes.all.first(),
  val autoReadTts: Boolean = true,
  val memorizeAutoRead: Boolean = false,
  val memorizeAutoWaitSeconds: Int = 4,
  val voiceSettings: VoiceSettings = VoiceSettings(),
  val persistedSourceFolderUri: String = "",
  val isSyncingSourceFolder: Boolean = false,
  val persistedDriveSourceUrl: String = "",
  val isSyncingDriveSource: Boolean = false,
  val persistedAudioFolderUri: String = "",
  val isSyncingAudioFolder: Boolean = false,
  val persistedDriveAudioUrl: String = "",
  val isSyncingDriveAudio: Boolean = false,
  val driveAudioSyncError: String? = null,
  val isAppReady: Boolean = false,
  val onlineLibraryEnabled: Boolean = false,
  val isOnlineDownloading: Boolean = false,
  val isOnlineSyncing: Boolean = false,
  val onlineProgressCompleted: Int = 0,
  val onlineProgressTotal: Int = 0,
  val onlineProgressLabel: String = "",
  val onlineLibraryStatusMessage: String? = null,
  val audioSyncResult: AudioSyncResult? = null,
  val audioSyncStatusMessage: String? = null,
  val syncedClipsByQuestionId: Map<Long, Int> = emptyMap(),
  val syncedFlashcardClipsByQuestionId: Map<Long, Int> = emptyMap(),
  val practice: PracticeUiState? = null,
  val memorize: MemorizeUiState? = null,
  val examSetup: ExamSetupState = ExamSetupState(),
  val activeExam: ActiveExamUiState? = null,
  val examResult: ExamResultSummary? = null,
  val pausedSession: ActiveSessionSnapshot? = null,
  val showAiHelperSheet: Boolean = false,
  val showVoiceStudioSheet: Boolean = false,
  val showBatchDownloadSheet: Boolean = false,
  val batchTargets: List<BatchAudioTarget> = emptyList(),
  val selectedBatchTarget: BatchAudioTarget? = null,
  val selectedBatchMode: BatchVoiceMode = BatchVoiceMode.NATURAL_HD,
  val selectedBatchScope: BatchAudioScope = BatchAudioScope.ALL_MCQ_AND_FLASHCARD,
  val showAppExitDialog: Boolean = false,
  val showSessionExitGuard: Boolean = false,
  val showDeleteFolderConfirm: Boolean = false,
  val statusBanner: String? = null,
  val isImporting: Boolean = false,
  val emptySessionMessage: String? = null,
) {
  val scopedQuestions: List<McqQuestion>
    get() =
      if (currentPath.isEmpty()) allQuestions
      else allQuestions.filter { q -> q.path.size >= currentPath.size && q.path.take(currentPath.size) == currentPath }

  val folderChildren: List<FolderSummary>
    get() {
      val depth = currentPath.size
      val grouped = linkedMapOf<String, MutableList<McqQuestion>>()
      for (q in scopedQuestions) {
        if (q.path.size > depth) {
          val key = q.path[depth]
          grouped.getOrPut(key) { mutableListOf() }.add(q)
        }
      }
      return grouped.map { (name, list) ->
        FolderSummary(
          name = name,
          totalCount = list.size,
          seenCount = list.count { it.seen },
          hasSubfolders = list.any { it.path.size > depth + 1 },
        )
      }
    }

  val audioScopedQuestions: List<McqQuestion>
    get() =
      if (audioBrowserPath.isEmpty()) allQuestions
      else allQuestions.filter { q ->
        q.path.size >= audioBrowserPath.size && q.path.take(audioBrowserPath.size) == audioBrowserPath
      }

  val audioFolderChildren: List<FolderSummary>
    get() {
      val depth = audioBrowserPath.size
      val grouped = linkedMapOf<String, MutableList<McqQuestion>>()
      for (q in audioScopedQuestions) {
        if (q.path.size > depth) {
          val key = q.path[depth]
          grouped.getOrPut(key) { mutableListOf() }.add(q)
        }
      }
      return grouped.map { (name, list) ->
        FolderSummary(
          name = name,
          totalCount = list.size,
          seenCount = list.count { it.seen },
          hasSubfolders = list.any { it.path.size > depth + 1 },
        )
      }
    }

  val effectiveAudioTarget: BatchAudioTarget?
    get() =
      externalAudioTarget
        ?: audioScopedQuestions.takeIf { it.isNotEmpty() }?.let { qs ->
          BatchAudioTarget(
            title =
              if (audioBrowserPath.isEmpty()) "All Library Questions"
              else audioBrowserPath.joinToString(" - "),
            pathSegments = audioBrowserPath,
            questions = qs,
          )
        }

  fun syncedClipProgressFor(questions: List<McqQuestion>): Pair<Int, Int> {
    if (questions.isEmpty()) return 0 to 0
    val totalClips = questions.size * 3
    val syncedClips =
      questions.sumOf { q -> syncedClipsByQuestionId[q.id] ?: 0 }.coerceAtMost(totalClips)
    return syncedClips to totalClips
  }

  fun syncedClipProgressForChildFolder(folderName: String): Pair<Int, Int> {
    val depth = audioBrowserPath.size
    val folderQuestions = audioScopedQuestions.filter { it.path.getOrNull(depth) == folderName }
    return syncedClipProgressFor(folderQuestions)
  }

  fun syncedClipProgressForScope(
    questions: List<McqQuestion>,
    scope: BatchAudioScope = selectedBatchScope,
  ): Pair<Int, Int> {
    if (questions.isEmpty()) return 0 to 0
    val totalClips = questions.size * scope.clipsPerQuestion
    val syncedClips =
      questions
        .sumOf { q ->
          val mcqCount = if (scope.includesMcq) (syncedClipsByQuestionId[q.id] ?: 0) else 0
          val fcCount =
            if (scope.includesFlashcard) (syncedFlashcardClipsByQuestionId[q.id] ?: 0) else 0
          mcqCount + fcCount
        }
        .coerceAtMost(totalClips)
    return syncedClips to totalClips
  }

  fun syncedClipProgressForChildFolderInScope(
    folderName: String,
    scope: BatchAudioScope = selectedBatchScope,
  ): Pair<Int, Int> {
    val depth = audioBrowserPath.size
    val folderQuestions = audioScopedQuestions.filter { it.path.getOrNull(depth) == folderName }
    return syncedClipProgressForScope(folderQuestions, scope)
  }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val db = AppDatabase.getInstance(application)
  private val prefs = PreferencesManager(application)
  private val repository = McqRepository(application, db.mcqDao(), prefs)
  val ttsHelper = TtsHelper(application)
  private val batchDownloader = BatchAudioDownloader(application, ttsHelper)
  private val audioSyncManager =
    AudioFolderSyncManager(application, ttsHelper.aiVoiceEngine, ttsHelper)

  private data class FolderLocationsSnapshot(
    val sourceUri: String,
    val audioUri: String,
    val driveSourceUrl: String,
    val driveAudioUrl: String,
  )

  private data class PrefsSnapshot(
    val themeId: String,
    val autoRead: Boolean,
    val voiceSettings: VoiceSettings,
    val locations: FolderLocationsSnapshot,
    val memorizeAutoRead: Boolean,
    val memorizeAutoWaitSeconds: Int,
  )

  private val folderUrisFlow =
    combine(
      repository.sourceFolderUri,
      repository.audioFolderUri,
      repository.driveSourceFolderUrl,
      repository.driveAudioFolderUrl,
    ) { sourceUri, audioUri, driveSourceUrl, driveAudioUrl ->
      FolderLocationsSnapshot(
        sourceUri = sourceUri,
        audioUri = audioUri,
        driveSourceUrl = driveSourceUrl,
        driveAudioUrl = driveAudioUrl,
      )
    }

  private val memorizePrefsFlow =
    combine(
      repository.memorizeAutoRead,
      repository.memorizeAutoWaitSeconds,
      repository.onlineLibraryEnabled,
    ) { auto, wait, onlineEnabled ->
      Triple(auto, wait, onlineEnabled)
    }

  private val prefsFlow =
    combine(
      repository.selectedThemeId,
      repository.autoReadTts,
      repository.voiceSettings,
      folderUrisFlow,
      memorizePrefsFlow,
    ) { themeId, autoRead, voiceSettings, locations, memPrefs ->
      PrefsSnapshot(
        themeId = themeId,
        autoRead = autoRead,
        voiceSettings = voiceSettings,
        locations = locations,
        memorizeAutoRead = memPrefs.first,
        memorizeAutoWaitSeconds = memPrefs.second,
      ) to memPrefs.third
    }

  private val _uiState = MutableStateFlow(MainUiState())
  val uiState: StateFlow<MainUiState> =
    combine(
        _uiState,
        repository.allQuestions,
        prefsFlow,
        repository.activeSession,
      ) { state, questions, (prefsSnap, onlineEnabled), sessionSnapshot ->
        state.copy(
          allQuestions = questions,
          currentTheme = AppThemes.findById(prefsSnap.themeId),
          autoReadTts = prefsSnap.autoRead,
          memorizeAutoRead = prefsSnap.memorizeAutoRead,
          memorizeAutoWaitSeconds = prefsSnap.memorizeAutoWaitSeconds,
          voiceSettings = prefsSnap.voiceSettings,
          persistedSourceFolderUri = prefsSnap.locations.sourceUri,
          persistedAudioFolderUri = prefsSnap.locations.audioUri,
          persistedDriveSourceUrl = prefsSnap.locations.driveSourceUrl,
          persistedDriveAudioUrl = prefsSnap.locations.driveAudioUrl,
          onlineLibraryEnabled = onlineEnabled,
          pausedSession =
            if (sessionSnapshot != null && sessionSnapshot.isPausedInBackground) sessionSnapshot
            else null,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
      )

  val isSpeaking: StateFlow<Boolean> = ttsHelper.isSpeaking
  val isSynthesizing: StateFlow<Boolean> = ttsHelper.isSynthesizing
  val voiceError: StateFlow<String?> = ttsHelper.voiceError
  val previewingElevenLabsVoiceId: StateFlow<String?> = ttsHelper.previewingElevenLabsVoiceId
  val offlineVoiceSummary: StateFlow<String> = ttsHelper.offlineVoiceSummary
  val cachedVoiceStats: StateFlow<CachedVoiceStats> = ttsHelper.cachedVoiceStats
  val availableDeviceVoices: StateFlow<List<DeviceVoiceOption>> =
    ttsHelper.availableDeviceVoices
  val batchDownloadState: StateFlow<BatchDownloadState> = batchDownloader.state

  private val _exitAppEvent = MutableStateFlow(false)
  val exitAppEvent: StateFlow<Boolean> = _exitAppEvent.asStateFlow()

  private var examTickerJob: Job? = null
  private var batchDownloadJob: Job? = null
  private var audioSyncJob: Job? = null
  private var onlineSyncJob: Job? = null
  private var memorizeAutoReadJob: Job? = null
  private var restoredOnLaunch = false
  private var lastSyncedDriveAudioUrl: String? = null
  private var lastDriveSyncedQuestionCount: Int = -1

  init {
    ttsHelper.onActiveKeyRotated = { nextKeyId ->
      viewModelScope.launch { repository.selectActiveApiKey(nextKeyId) }
    }
    ttsHelper.onActiveElevenLabsKeyRotated = { nextKeyId ->
      viewModelScope.launch { repository.selectActiveElevenLabsApiKey(nextKeyId) }
    }
    viewModelScope.launch {
      repository.voiceSettings.collect { settings ->
        ttsHelper.updateSettings(settings)
      }
    }
    viewModelScope.launch {
      try {
        val savedPath = repository.savedPath.first()
        _uiState.update { it.copy(currentPath = savedPath, audioBrowserPath = savedPath) }
        restoreSessionIfUnpaused()
      } finally {
        _uiState.update { it.copy(isAppReady = true) }
      }
    }
    viewModelScope.launch {
      val savedUri = repository.sourceFolderUri.first()
      if (savedUri.isNotBlank()) {
        refreshPersistedSourceFolder(silent = true)
      }
    }
    viewModelScope.launch {
      val onlineEnabled = repository.onlineLibraryEnabled.first()
      val savedDriveSource = repository.driveSourceFolderUrl.first()
      if (onlineEnabled) {
        syncOnlineLibrary(silent = true)
      } else if (savedDriveSource.isNotBlank()) {
        refreshDriveSourceFolder(silent = true)
      }
    }
    viewModelScope.launch {
      combine(
          repository.allQuestions,
          ttsHelper.aiVoiceEngine.cachedTextHashes,
          _uiState.map { it.externalAudioTarget }.distinctUntilChanged(),
        ) { questions, hashes, extTarget ->
          Triple(questions, hashes, extTarget)
        }
        .collectLatest { (questions, hashes, extTarget) ->
          delay(120L)
          val combined =
            if (extTarget == null) questions
            else (questions + extTarget.questions).distinctBy { it.id }
          val counts = audioSyncManager.computeQuestionSyncedCounts(combined, hashes)
          val fcCounts = audioSyncManager.computeFlashcardSyncedCounts(combined, hashes)
          _uiState.update {
            it.copy(
              syncedClipsByQuestionId = counts,
              syncedFlashcardClipsByQuestionId = fcCounts,
            )
          }
        }
    }
    viewModelScope.launch {
      // Auto-sync previously downloaded audio clips on app startup & whenever question set size changes
      var lastQuestionSignature = -1
      combine(
        repository.allQuestions,
        repository.audioFolderUri,
        repository.driveAudioFolderUrl,
      ) { qs, uri, driveUrl ->
        Triple(qs, uri, driveUrl)
      }.collect { (qs, _, driveUrl) ->
        val sig = qs.size * 31 + qs.hashCode() + driveUrl.hashCode()
        if (sig != lastQuestionSignature) {
          lastQuestionSignature = sig
          refreshAudioFolderSync(silent = true)
        }
      }
    }
  }

  private suspend fun restoreSessionIfUnpaused() {
    if (restoredOnLaunch) return
    restoredOnLaunch = true
    val snapshot = repository.activeSession.first() ?: return
    if (!snapshot.isPausedInBackground) {
      restoreSnapshot(snapshot)
    }
  }

  fun resumePausedSession() {
    viewModelScope.launch {
      val snapshot = repository.activeSession.first() ?: return@launch
      restoreSnapshot(snapshot.copy(isPausedInBackground = false))
    }
  }

  fun discardPausedSession() {
    viewModelScope.launch { repository.clearActiveSession() }
  }

  private suspend fun restoreSnapshot(snapshot: ActiveSessionSnapshot) {
    val questions = repository.getQuestionsByIds(snapshot.questionIds)
    if (questions.isEmpty()) {
      repository.clearActiveSession()
      return
    }
    _uiState.update { it.copy(currentPath = snapshot.scopePath) }
    when (snapshot.type) {
      "PRACTICE" -> {
        val mode =
          runCatching { PracticeMode.valueOf(snapshot.practiceMode ?: "ALL") }
            .getOrDefault(PracticeMode.ALL)
        val pState =
          PracticeUiState(
            mode = mode,
            questions = questions,
            currentIndex = snapshot.currentIndex.coerceIn(0, questions.size),
            correctCount = snapshot.practiceCorrectCount,
            selectedOption = snapshot.practiceSelectedOption,
            answeredCurrent = snapshot.practiceAnsweredCurrent,
          )
        _uiState.update {
          it.copy(screen = AppScreen.PRACTICE, practice = pState, emptySessionMessage = null)
        }
        persistPractice(pState, snapshot.scopePath, isPaused = false)
      }
      "MEMORIZE" -> {
        val filter =
          runCatching { MemorizeFilter.valueOf(snapshot.memorizeFilter ?: "UNSEEN") }
            .getOrDefault(MemorizeFilter.UNSEEN)
        val waitSeconds = repository.memorizeAutoWaitSeconds.first()
        val mState =
          MemorizeUiState(
            filter = filter,
            questions = questions,
            currentIndex = snapshot.currentIndex.coerceIn(0, questions.size),
            yesCount = snapshot.memorizeYesCount,
            noCount = snapshot.memorizeNoCount,
            answerShown = snapshot.memorizeAnswerShown,
            autoReadActive = false,
            autoWaitSeconds = waitSeconds,
          )
        _uiState.update {
          it.copy(screen = AppScreen.MEMORIZE_DECK, memorize = mState, emptySessionMessage = null)
        }
        persistMemorize(mState, snapshot.scopePath, isPaused = false)
      }
      "EXAM" -> {
        val answers =
          if (snapshot.examAnswers.size == questions.size) snapshot.examAnswers
          else List(questions.size) { -1 }
        val remaining = ((snapshot.examEndTimeMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        val eState =
          ActiveExamUiState(
            questions = questions,
            selectedAnswers = answers,
            currentIndex = snapshot.currentIndex.coerceIn(0, questions.lastIndex),
            endTimeMillis = snapshot.examEndTimeMillis,
            remainingSeconds = remaining,
            negativeMarkPerWrong = snapshot.examNegativeMark,
          )
        _uiState.update { it.copy(screen = AppScreen.EXAM_ACTIVE, activeExam = eState) }
        if (remaining <= 0L) {
          submitExam()
        } else {
          persistExam(eState, snapshot.scopePath, isPaused = false)
          startExamTicker()
        }
      }
    }
  }

  fun selectTheme(themeId: String) {
    viewModelScope.launch { repository.setThemeId(themeId) }
  }

  fun toggleAutoReadTts() {
    val next = !uiState.value.autoReadTts
    ttsHelper.stop()
    viewModelScope.launch { repository.setAutoReadTts(next) }
  }

  fun speakQuestion(q: McqQuestion) {
    ttsHelper.speakQuestion(q)
  }

  fun stopSpeaking() {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
  }

  fun setVoiceStudioSheetVisible(visible: Boolean) {
    if (visible) {
      cancelMemorizeAutoRead(clearActiveFlag = true)
      ttsHelper.stop()
      ttsHelper.refreshDeviceVoices()
    }
    _uiState.update { it.copy(showVoiceStudioSheet = visible) }
  }

  fun setUseHumanAiVoice(enabled: Boolean) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.setUseHumanAiVoice(enabled) }
  }

  fun setHumanVoiceProvider(provider: com.example.data.local.HumanVoiceProvider) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.setHumanVoiceProvider(provider) }
  }

  fun setAiVoiceName(name: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.setAiVoiceName(name) }
  }

  fun setDeviceVoiceName(name: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.setDeviceVoiceName(name) }
  }

  fun setAiQuotaSaver(enabled: Boolean) {
    viewModelScope.launch { repository.setAiQuotaSaver(enabled) }
  }

  fun addGeminiApiKey(label: String, rawKey: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.addGeminiApiKey(label, rawKey) }
  }

  fun selectActiveApiKey(id: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.selectActiveApiKey(id) }
  }

  fun deleteGeminiApiKey(id: String) {
    viewModelScope.launch { repository.deleteGeminiApiKey(id) }
  }

  fun setAutoRotateApiKey(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoRotateApiKey(enabled) }
  }

  fun setGeminiIntervalSeconds(seconds: Int) {
    viewModelScope.launch { repository.setGeminiIntervalSeconds(seconds) }
  }

  fun addElevenLabsApiKey(label: String, rawKey: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.addElevenLabsApiKey(label, rawKey) }
  }

  fun selectActiveElevenLabsApiKey(id: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.selectActiveElevenLabsApiKey(id) }
  }

  fun deleteElevenLabsApiKey(id: String) {
    viewModelScope.launch { repository.deleteElevenLabsApiKey(id) }
  }

  fun setAutoRotateElevenLabsKey(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoRotateElevenLabsKey(enabled) }
  }

  fun setElevenLabsVoiceId(voiceId: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.setElevenLabsVoiceId(voiceId) }
  }

  fun setElevenLabsModelId(modelId: String) {
    ttsHelper.clearError()
    viewModelScope.launch { repository.setElevenLabsModelId(modelId) }
  }

  fun setElevenLabsIntervalSeconds(seconds: Int) {
    viewModelScope.launch { repository.setElevenLabsIntervalSeconds(seconds) }
  }

  fun setAutoDownloadAudioInPractice(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoDownloadAudioInPractice(enabled) }
  }

  fun setSpeechRate(rate: Float) {
    viewModelScope.launch { repository.setSpeechRate(rate) }
  }

  fun setSpeechPitch(pitch: Float) {
    viewModelScope.launch { repository.setSpeechPitch(pitch) }
  }

  fun previewVoice() {
    ttsHelper.speak(
      text = "বাংলাদেশের জাতীয় ফুল শাপলা। What is the capital of Bangladesh? Dhaka.",
      allowResetCooldown = true,
      isPreview = true,
    )
  }

  fun previewElevenLabsVoice(voiceId: String, voiceLabel: String) {
    ttsHelper.previewElevenLabsVoice(voiceId = voiceId, voiceLabel = voiceLabel)
  }

  fun clearVoiceError() {
    ttsHelper.clearError()
  }

  fun clearSavedAudioCache() {
    ttsHelper.clearSavedAudioCache()
  }

  fun openInstallTtsDataIntent(): Intent = ttsHelper.openInstallTtsDataIntent()

  fun openTtsSettingsIntent(): Intent = ttsHelper.openTtsSettingsIntent()

  // --- Batch Audio Download & Hierarchical Audio Browser ---
  fun openAudioTabFromStudio() {
    ttsHelper.refreshDeviceVoices()
    _uiState.update {
      it.copy(
        showVoiceStudioSheet = false,
        showBatchDownloadSheet = false,
        screen = AppScreen.AUDIO,
      )
    }
  }

  fun openBatchDownloadSheet() {
    ttsHelper.refreshDeviceVoices()
    batchDownloader.resetState()
    val snapshot = uiState.value
    val target = snapshot.effectiveAudioTarget
    _uiState.update { state ->
      state.copy(
        showVoiceStudioSheet = false,
        showBatchDownloadSheet = true,
        selectedBatchTarget = target,
      )
    }
  }

  fun closeBatchDownloadSheet() {
    _uiState.update { it.copy(showBatchDownloadSheet = false) }
  }

  fun enterAudioFolder(folderName: String) {
    if (batchDownloadState.value.isRunning) return
    batchDownloader.resetState()
    _uiState.update {
      it.copy(
        externalAudioTarget = null,
        audioBrowserPath = it.audioBrowserPath + folderName,
      )
    }
  }

  fun navigateAudioBreadcrumb(index: Int) {
    if (batchDownloadState.value.isRunning) return
    batchDownloader.resetState()
    val nextPath =
      if (index < 0) emptyList() else _uiState.value.audioBrowserPath.take(index + 1)
    _uiState.update {
      it.copy(
        externalAudioTarget = null,
        audioBrowserPath = nextPath,
      )
    }
  }

  fun clearExternalAudioTarget() {
    if (batchDownloadState.value.isRunning) return
    batchDownloader.resetState()
    _uiState.update { it.copy(externalAudioTarget = null) }
  }

  fun selectBatchTarget(target: BatchAudioTarget) {
    batchDownloader.resetState()
    _uiState.update { it.copy(selectedBatchTarget = target) }
  }

  fun selectBatchMode(mode: BatchVoiceMode) {
    _uiState.update { it.copy(selectedBatchMode = mode) }
  }

  fun selectBatchScope(scope: BatchAudioScope) {
    if (batchDownloadState.value.isRunning) return
    batchDownloader.resetState()
    _uiState.update { it.copy(selectedBatchScope = scope) }
  }

  fun loadExternalJsonForBatch(uri: Uri) {
    viewModelScope.launch {
      runCatching { repository.parseExternalJsonFileForBatch(uri) }
        .onSuccess { (title, questions) ->
          if (questions.isEmpty()) {
            _uiState.update {
              it.copy(statusBanner = "নির্বাচিত JSON ফাইলটিতে কোনো বৈধ MCQ প্রশ্ন পাওয়া যায়নি।")
            }
            return@onSuccess
          }
          val extTarget =
            BatchAudioTarget(
              title = title,
              pathSegments = listOf(title),
              questions = questions,
              isExternalJsonFile = true,
            )
          batchDownloader.resetState()
          _uiState.update { state ->
            state.copy(
              externalAudioTarget = extTarget,
              selectedBatchTarget = extTarget,
            )
          }
          refreshAudioFolderSync(silent = true)
        }
        .onFailure {
          _uiState.update {
            it.copy(statusBanner = "JSON ফাইলটি পড়া যায়নি। ফাইল ফরম্যাট সঠিক কি না দেখুন।")
          }
        }
    }
  }

  fun linkAndSyncAudioFolder(uri: Uri) {
    viewModelScope.launch {
      repository.setAudioFolderUri(uri.toString())
      refreshAudioFolderSync(silent = false, overrideAudioUri = uri.toString(), forceDriveScan = false)
    }
  }

  fun notifyAwaitingDownloadFolderPermission() {
    val msg = "ডাউনলোডের জন্য ফোল্ডার পারমিশন দিন (Downloads বেছে 'Allow' চাপুন)।"
    _uiState.update {
      it.copy(
        statusBanner = msg,
        onlineLibraryStatusMessage = msg,
      )
    }
  }

  fun notifyDownloadFolderPermissionDenied() {
    val msg = "ডাউনলোডের জন্য ফোল্ডার পারমিশন দেওয়া হয়নি। ডাউনলোড করতে ফোল্ডার পারমিশন প্রয়োজন।"
    _uiState.update {
      it.copy(
        statusBanner = msg,
        onlineLibraryStatusMessage = msg,
      )
    }
  }

  fun linkAudioFolderAndRunPending(
    uri: Uri,
    runOnlineDownload: Boolean,
    runOnlineSync: Boolean,
    runBatchDownload: Boolean,
  ) {
    viewModelScope.launch {
      repository.setAudioFolderUri(uri.toString())
      when {
        runOnlineDownload -> downloadOnlineLibrary()
        runOnlineSync -> syncOnlineLibrary(silent = false)
        runBatchDownload -> startBatchDownload()
        else ->
          refreshAudioFolderSync(
            silent = false,
            overrideAudioUri = uri.toString(),
            forceDriveScan = false,
          )
      }
    }
  }

  fun linkAndSyncDriveAudioFolder(rawInput: String) {
    val cleaned = rawInput.trim()
    val folderId = com.example.drive.PublicDriveFolderClient.extractFolderId(cleaned)
    if (folderId == null) {
      _uiState.update {
        it.copy(
          driveAudioSyncError = "সঠিক Google Drive পাবলিক ফোল্ডার লিংক বা Folder ID দিন।",
          audioSyncStatusMessage = "সঠিক Google Drive পাবলিক ফোল্ডার লিংক বা Folder ID দিন।",
        )
      }
      return
    }
    viewModelScope.launch {
      repository.setDriveAudioFolderUrl(cleaned)
      refreshAudioFolderSync(
        silent = false,
        overrideDriveAudioUrl = cleaned,
        forceDriveScan = true,
      )
    }
  }

  fun unlinkDriveAudioFolder() {
    viewModelScope.launch {
      repository.setDriveAudioFolderUrl("")
      lastSyncedDriveAudioUrl = null
      lastDriveSyncedQuestionCount = -1
      _uiState.update {
        it.copy(
          driveAudioSyncError = null,
          audioSyncStatusMessage = "Google Drive অডিও ফোল্ডারের সংযোগ বিচ্ছিন্ন করা হয়েছে।",
        )
      }
    }
  }

  fun refreshAudioFolderSync(
    silent: Boolean = false,
    overrideAudioUri: String? = null,
    overrideDriveAudioUrl: String? = null,
    forceDriveScan: Boolean = !silent,
  ) {
    if (audioSyncJob?.isActive == true && silent) return
    audioSyncJob?.cancel()
    audioSyncJob =
      viewModelScope.launch {
        val questions = repository.allQuestions.first()
        val extTarget = _uiState.value.externalAudioTarget
        val audioUri = overrideAudioUri ?: repository.audioFolderUri.first()
        val sourceUri = repository.sourceFolderUri.first()
        val driveAudioUrl = overrideDriveAudioUrl ?: repository.driveAudioFolderUrl.first()
        val driveSourceUrl = repository.driveSourceFolderUrl.first()

        val hasDriveConfigured = driveAudioUrl.isNotBlank() || driveSourceUrl.isNotBlank()
        val shouldScanDrive =
          hasDriveConfigured &&
            (forceDriveScan ||
              driveAudioUrl != lastSyncedDriveAudioUrl ||
              (questions.isNotEmpty() && lastDriveSyncedQuestionCount <= 0))

        if (shouldScanDrive) {
          lastSyncedDriveAudioUrl = driveAudioUrl
          lastDriveSyncedQuestionCount = questions.size
        }

        if (!silent) {
          _uiState.update {
            it.copy(
              isSyncingAudioFolder = true,
              isSyncingDriveAudio = shouldScanDrive && driveAudioUrl.isNotBlank(),
              driveAudioSyncError = null,
            )
          }
        }
        val result =
          audioSyncManager.syncAudioFolders(
            questions = questions,
            externalTarget = extTarget,
            persistedAudioFolderUri = audioUri,
            persistedSourceFolderUri = sourceUri,
            persistedDriveAudioUrl = if (shouldScanDrive) driveAudioUrl else "",
            persistedDriveSourceUrl = if (shouldScanDrive) driveSourceUrl else "",
          )
        val statusMsg =
          when {
            !result.driveError.isNullOrBlank() && result.matchedCount == 0 ->
              result.driveError
            result.hasStalePermission ->
              "আগের সিলেক্ট করা অডিও ফোল্ডারের পারমিশন হারিয়েছে; অনুগ্রহ করে আবার ফোল্ডারটি সিলেক্ট করুন।"
            result.newlyImportedCount > 0 ->
              "সিঙ্ক সম্পন্ন! ${result.newlyImportedCount} টি নতুন অডিও ক্লিপ অ্যাপে ফেরত আনা হয়েছে (মোট ${result.matchedCount} টি ক্লিপ মিলেছে)।"
            result.matchedCount > 0 ->
              "সিঙ্ক সম্পন্ন! ফোল্ডারের ${result.matchedCount} টি অডিও ক্লিপ অ্যাপের সাথে যুক্ত ও অফলাইনে প্রস্তুত আছে।"
            result.discoveredFilesCount > 0 && questions.isEmpty() && extTarget == null ->
              "ফোল্ডারে ${result.discoveredFilesCount} টি অডিও ফাইল পাওয়া গেছে! প্রশ্নগুলো ম্যাচ করতে আগে Import ট্যাব থেকে JSON প্রশ্ন ইমপোর্ট করুন।"
            result.discoveredFilesCount > 0 ->
              "ফোল্ডারে ${result.discoveredFilesCount} টি অডিও পাওয়া গেছে, তবে বর্তমান লাইব্রেরির প্রশ্নের সাথে ম্যাচ পাওয়া যায়নি।"
            !silent && result.driveLinked ->
              "'${result.driveFolderLabel}' ড্রাইভ ফোল্ডারে কোনো অডিও ফাইল (.mp3/.wav) পাওয়া যায়নি।"
            !silent && result.folderLinked ->
              "'${result.linkedFolderLabel}' ফোল্ডারে কোনো অডিও ফাইল (.mp3/.wav) পাওয়া যায়নি।"
            !silent ->
              "পুরোনো অডিও ফেরত আনতে ফোন মেমোরি বা গুগল ড্রাইভ পাবলিক ফোল্ডার সিঙ্ক করুন।"
            else -> null
          }
        _uiState.update { state ->
          state.copy(
            isSyncingAudioFolder = false,
            isSyncingDriveAudio = false,
            driveAudioSyncError = result.driveError,
            audioSyncResult = result,
            audioSyncStatusMessage = statusMsg ?: state.audioSyncStatusMessage,
          )
        }
      }
  }

  fun startBatchDownload() {
    val target = uiState.value.effectiveAudioTarget ?: _uiState.value.selectedBatchTarget ?: return
    val mode = _uiState.value.selectedBatchMode
    val contentScope = _uiState.value.selectedBatchScope
    if (batchDownloadJob?.isActive == true) return
    ttsHelper.stop()
    batchDownloadJob =
      viewModelScope.launch {
        val voiceSettings = repository.voiceSettings.first()
        val persistedAudioUri = repository.audioFolderUri.first()
        batchDownloader.downloadBatch(
          target = target,
          mode = mode,
          voiceName = voiceSettings.aiVoiceName,
          apiKeys = voiceSettings.apiKeys,
          activeApiKeyId = voiceSettings.activeApiKeyId,
          autoRotateKey = voiceSettings.autoRotateApiKey,
          intervalSeconds = voiceSettings.geminiIntervalSeconds,
          onRotateKey = { nextKeyId ->
            viewModelScope.launch { repository.selectActiveApiKey(nextKeyId) }
          },
          elevenLabsApiKeys = voiceSettings.elevenLabsApiKeys,
          activeElevenLabsKeyId = voiceSettings.activeElevenLabsKeyId,
          autoRotateElevenLabsKey = voiceSettings.autoRotateElevenLabsKey,
          elevenLabsVoiceId = voiceSettings.elevenLabsVoiceId,
          elevenLabsModelId = voiceSettings.elevenLabsModelId,
          elevenLabsIntervalSeconds = voiceSettings.elevenLabsIntervalSeconds,
          onRotateElevenLabsKey = { nextElKeyId ->
            viewModelScope.launch { repository.selectActiveElevenLabsApiKey(nextElKeyId) }
          },
          persistedAudioFolderUri = persistedAudioUri,
          contentScope = contentScope,
        )
      }
  }

  fun cancelBatchDownload() {
    batchDownloadJob?.cancel()
    batchDownloadJob = null
  }

  fun navigateTab(screen: AppScreen) {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    if (screen == AppScreen.AUDIO) {
      ttsHelper.refreshDeviceVoices()
      refreshAudioFolderSync(silent = true)
    }
    _uiState.update {
      it.copy(
        screen = screen,
        previousNonSettingsScreen = if (screen != AppScreen.SETTINGS) screen else it.previousNonSettingsScreen,
        statusBanner = null,
        emptySessionMessage = null,
      )
    }
  }

  fun openSettings() {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    _uiState.update {
      val current = it.screen
      it.copy(
        showVoiceStudioSheet = false,
        showBatchDownloadSheet = false,
        previousNonSettingsScreen = if (current != AppScreen.SETTINGS) current else it.previousNonSettingsScreen,
        screen = AppScreen.SETTINGS,
      )
    }
  }

  fun closeSettings() {
    _uiState.update { it.copy(screen = it.previousNonSettingsScreen) }
  }

  fun enterFolder(folderName: String) {
    val nextPath = uiState.value.currentPath + folderName
    _uiState.update { it.copy(currentPath = nextPath, emptySessionMessage = null) }
    viewModelScope.launch { repository.setSavedPath(nextPath) }
  }

  fun openFileOrFolderForStudy(path: List<String>) {
    _uiState.update {
      it.copy(
        currentPath = path,
        screen = AppScreen.LIBRARY,
        emptySessionMessage = null,
      )
    }
    viewModelScope.launch { repository.setSavedPath(path) }
  }

  fun navigateToBreadcrumb(index: Int) {
    val nextPath =
      if (index < 0) emptyList() else uiState.value.currentPath.take(index + 1)
    _uiState.update { it.copy(currentPath = nextPath, emptySessionMessage = null) }
    viewModelScope.launch { repository.setSavedPath(nextPath) }
  }

  fun requestDeleteCurrentFolder() {
    _uiState.update { it.copy(showDeleteFolderConfirm = true) }
  }

  fun dismissDeleteFolder() {
    _uiState.update { it.copy(showDeleteFolderConfirm = false) }
  }

  fun confirmDeleteCurrentFolder() {
    val path = uiState.value.currentPath
    _uiState.update { it.copy(showDeleteFolderConfirm = false) }
    if (path.isEmpty()) return
    viewModelScope.launch {
      repository.deleteFolder(path)
      val parent = path.dropLast(1)
      _uiState.update { it.copy(currentPath = parent, statusBanner = "Removed folder '${path.last()}'") }
      repository.setSavedPath(parent)
    }
  }

  // --- Practice Mode ---
  fun startPractice(mode: PracticeMode) {
    ttsHelper.stop()
    val scoped = uiState.value.scopedQuestions
    val filtered =
      when (mode) {
        PracticeMode.NEW -> scoped.filter { !it.seen }
        PracticeMode.WRONG -> scoped.filter { it.isWrong }
        PracticeMode.ALL -> scoped
      }
    if (filtered.isEmpty()) {
      val msg =
        when (mode) {
          PracticeMode.WRONG -> "No wrong questions to review here. Nice work!"
          PracticeMode.NEW -> "You have seen every question in this folder."
          PracticeMode.ALL -> "No questions in this folder yet."
        }
      _uiState.update { it.copy(emptySessionMessage = msg) }
      return
    }
    val ordered =
      filtered.filter { !it.seen }.shuffled() + filtered.filter { it.seen }.shuffled()
    val pState = PracticeUiState(mode = mode, questions = ordered)
    val path = uiState.value.currentPath
    _uiState.update {
      it.copy(screen = AppScreen.PRACTICE, practice = pState, emptySessionMessage = null)
    }
    viewModelScope.launch { persistPractice(pState, path, isPaused = false) }
    if (uiState.value.autoReadTts) {
      ordered.firstOrNull()?.let { ttsHelper.speakQuestion(it) }
    }
  }

  fun pickPracticeOption(optionIndex: Int) {
    val current = _uiState.value.practice ?: return
    if (current.answeredCurrent) return
    val q = current.currentQuestion ?: return
    val isCorrect = optionIndex == q.answerIndex
    val updated =
      current.copy(
        answeredCurrent = true,
        selectedOption = optionIndex,
        correctCount = current.correctCount + if (isCorrect) 1 else 0,
      )
    val path = _uiState.value.currentPath
    _uiState.update { it.copy(practice = updated) }
    viewModelScope.launch {
      repository.recordMcqAnswer(q.id, isCorrect)
      persistPractice(updated, path, isPaused = false)
    }
    if (uiState.value.autoReadTts) {
      val correctOptText = q.options.getOrElse(q.answerIndex) { "" }
      ttsHelper.speakFeedback(isCorrect, correctOptText, q.explanation)
    }
  }

  fun nextPracticeQuestion() {
    ttsHelper.stop()
    val current = _uiState.value.practice ?: return
    val nextIdx = current.currentIndex + 1
    val updated =
      current.copy(
        currentIndex = nextIdx,
        answeredCurrent = false,
        selectedOption = null,
      )
    val path = _uiState.value.currentPath
    _uiState.update { it.copy(practice = updated) }
    viewModelScope.launch {
      if (updated.isComplete) {
        repository.clearActiveSession()
      } else {
        persistPractice(updated, path, isPaused = false)
      }
    }
    if (!updated.isComplete && uiState.value.autoReadTts) {
      updated.currentQuestion?.let { ttsHelper.speakQuestion(it) }
    }
  }

  fun finishPracticeToLibrary() {
    ttsHelper.stop()
    _uiState.update { it.copy(screen = AppScreen.LIBRARY, practice = null) }
    viewModelScope.launch { repository.clearActiveSession() }
  }

  // --- Memorize Mode ---
  private fun cancelMemorizeAutoRead(clearActiveFlag: Boolean = true) {
    memorizeAutoReadJob?.cancel()
    memorizeAutoReadJob = null
    _uiState.update { state ->
      val m = state.memorize ?: return@update state
      state.copy(
        memorize =
          m.copy(
            autoReadActive = if (clearActiveFlag) false else m.autoReadActive,
            autoPhase = MemorizeAutoPhase.IDLE,
            autoCountdownSeconds = 0,
          )
      )
    }
  }

  private fun startMemorizeAutoReadLoop() {
    memorizeAutoReadJob?.cancel()
    memorizeAutoReadJob =
      viewModelScope.launch {
        while (true) {
          val current = _uiState.value.memorize ?: break
          if (!current.autoReadActive || current.isComplete) {
            _uiState.update { s ->
              s.memorize?.let { m ->
                s.copy(
                  memorize =
                    m.copy(
                      autoReadActive = false,
                      autoPhase = MemorizeAutoPhase.IDLE,
                      autoCountdownSeconds = 0,
                    )
                )
              } ?: s
            }
            break
          }
          val q = current.currentQuestion ?: break
          val path = _uiState.value.currentPath

          if (!current.answerShown) {
            _uiState.update { s ->
              s.memorize?.let { m ->
                s.copy(
                  memorize =
                    m.copy(
                      autoPhase = MemorizeAutoPhase.READING_QUESTION,
                      autoCountdownSeconds = 0,
                    )
                )
              } ?: s
            }
            ttsHelper.speakFlashcardQuestionAndAwait(q)

            val afterQ = _uiState.value.memorize ?: break
            if (!afterQ.autoReadActive || afterQ.currentIndex != current.currentIndex) continue

            val waitSec = afterQ.autoWaitSeconds.coerceIn(2, 15)
            for (sec in waitSec downTo 1) {
              val check = _uiState.value.memorize ?: break
              if (!check.autoReadActive || check.answerShown || check.currentIndex != current.currentIndex) {
                break
              }
              _uiState.update { s ->
                s.memorize?.let { m ->
                  s.copy(
                    memorize =
                      m.copy(
                        autoPhase = MemorizeAutoPhase.WAITING_FOR_ANSWER,
                        autoCountdownSeconds = sec,
                      )
                  )
                } ?: s
              }
              delay(1000L)
            }

            val afterWait = _uiState.value.memorize ?: break
            if (!afterWait.autoReadActive || afterWait.currentIndex != current.currentIndex) continue
            if (!afterWait.answerShown) {
              val revealed = afterWait.copy(answerShown = true)
              _uiState.update { it.copy(memorize = revealed) }
              persistMemorize(revealed, path, isPaused = false)
            }
          }

          val beforeAnswerRead = _uiState.value.memorize ?: break
          if (!beforeAnswerRead.autoReadActive || beforeAnswerRead.currentIndex != current.currentIndex) {
            continue
          }
          _uiState.update { s ->
            s.memorize?.let { m ->
              s.copy(
                memorize =
                  m.copy(
                    autoPhase = MemorizeAutoPhase.READING_ANSWER,
                    autoCountdownSeconds = 0,
                  )
              )
            } ?: s
          }
          ttsHelper.speakFlashcardAnswerAndAwait(q)

          val beforeAdvance = _uiState.value.memorize ?: break
          if (!beforeAdvance.autoReadActive || beforeAdvance.currentIndex != current.currentIndex) {
            continue
          }
          val nextIdx = beforeAdvance.currentIndex + 1
          val advanced =
            beforeAdvance.copy(
              currentIndex = nextIdx,
              answerShown = false,
              autoPhase = MemorizeAutoPhase.IDLE,
              autoCountdownSeconds = 0,
            )
          if (advanced.isComplete) {
            _uiState.update { it.copy(memorize = advanced.copy(autoReadActive = false)) }
            repository.clearActiveSession()
            break
          } else {
            _uiState.update { it.copy(memorize = advanced) }
            persistMemorize(advanced, path, isPaused = false)
          }
        }
      }
  }

  fun openMemorizeMenu() {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    _uiState.update { it.copy(screen = AppScreen.MEMORIZE_MENU, emptySessionMessage = null) }
  }

  fun startMemorizeDeck(filter: MemorizeFilter) {
    cancelMemorizeAutoRead(clearActiveFlag = false)
    ttsHelper.stop()
    val scoped = uiState.value.scopedQuestions
    val filtered =
      when (filter) {
        MemorizeFilter.UNSEEN -> scoped.filter { it.memorized == null }.shuffled()
        MemorizeFilter.NOT_MEMORIZED -> scoped.filter { it.memorized == 0 }.shuffled()
        MemorizeFilter.MEMORIZED -> scoped.filter { it.memorized == 1 }.shuffled()
        MemorizeFilter.ALL ->
          scoped.filter { it.memorized == null }.shuffled() +
            scoped.filter { it.memorized == 0 }.shuffled() +
            scoped.filter { it.memorized == 1 }.shuffled()
      }
    if (filtered.isEmpty()) {
      _uiState.update { it.copy(emptySessionMessage = "No cards in '${filter.label}' yet.") }
      return
    }
    val autoReadActive = uiState.value.memorizeAutoRead
    val waitSeconds = uiState.value.memorizeAutoWaitSeconds
    val mState =
      MemorizeUiState(
        filter = filter,
        questions = filtered,
        autoReadActive = autoReadActive,
        autoWaitSeconds = waitSeconds,
      )
    val path = _uiState.value.currentPath
    _uiState.update {
      it.copy(screen = AppScreen.MEMORIZE_DECK, memorize = mState, emptySessionMessage = null)
    }
    viewModelScope.launch { persistMemorize(mState, path, isPaused = false) }
    if (autoReadActive) {
      startMemorizeAutoReadLoop()
    } else if (uiState.value.autoReadTts) {
      filtered.firstOrNull()?.let { ttsHelper.speakFlashcardQuestion(it) }
    }
  }

  fun speakCurrentFlashcard() {
    val current = _uiState.value.memorize ?: return
    val q = current.currentQuestion ?: return
    if (current.answerShown) {
      ttsHelper.speakFlashcardAnswer(q)
    } else {
      ttsHelper.speakFlashcardQuestion(q)
    }
  }

  fun toggleMemorizeAutoRead() {
    val current = _uiState.value.memorize
    val next = !(current?.autoReadActive ?: uiState.value.memorizeAutoRead)
    viewModelScope.launch { repository.setMemorizeAutoRead(next) }
    if (current == null) return
    if (next) {
      _uiState.update { s ->
        s.memorize?.let { m -> s.copy(memorize = m.copy(autoReadActive = true)) } ?: s
      }
      startMemorizeAutoReadLoop()
    } else {
      cancelMemorizeAutoRead(clearActiveFlag = true)
      ttsHelper.stop()
    }
  }

  fun setMemorizeAutoWaitSeconds(seconds: Int) {
    val clamped = seconds.coerceIn(2, 15)
    viewModelScope.launch { repository.setMemorizeAutoWaitSeconds(clamped) }
    _uiState.update { s ->
      s.memorize?.let { m -> s.copy(memorize = m.copy(autoWaitSeconds = clamped)) } ?: s
    }
  }

  fun showMemorizeAnswer() {
    val current = _uiState.value.memorize ?: return
    val q = current.currentQuestion ?: return
    if (current.autoReadActive) {
      memorizeAutoReadJob?.cancel()
      memorizeAutoReadJob = null
    }
    val updated =
      current.copy(
        answerShown = true,
        autoPhase = MemorizeAutoPhase.IDLE,
        autoCountdownSeconds = 0,
      )
    val path = _uiState.value.currentPath
    _uiState.update { it.copy(memorize = updated) }
    viewModelScope.launch { persistMemorize(updated, path, isPaused = false) }
    if (updated.autoReadActive) {
      startMemorizeAutoReadLoop()
    } else if (uiState.value.autoReadTts) {
      ttsHelper.speakFlashcardAnswer(q)
    }
  }

  fun rateMemorizeCard(memorized: Boolean) {
    memorizeAutoReadJob?.cancel()
    memorizeAutoReadJob = null
    ttsHelper.stop()
    val current = _uiState.value.memorize ?: return
    val q = current.currentQuestion ?: return
    val nextIndex = current.currentIndex + 1
    val nextAutoActive = current.autoReadActive && nextIndex < current.questions.size
    val updated =
      current.copy(
        currentIndex = nextIndex,
        yesCount = current.yesCount + if (memorized) 1 else 0,
        noCount = current.noCount + if (!memorized) 1 else 0,
        answerShown = false,
        autoReadActive = nextAutoActive,
        autoPhase = MemorizeAutoPhase.IDLE,
        autoCountdownSeconds = 0,
      )
    val path = _uiState.value.currentPath
    _uiState.update { it.copy(memorize = updated) }
    viewModelScope.launch {
      repository.updateMemorized(q.id, if (memorized) 1 else 0)
      if (updated.isComplete) {
        repository.clearActiveSession()
      } else {
        persistMemorize(updated, path, isPaused = false)
      }
    }
    if (!updated.isComplete) {
      if (updated.autoReadActive) {
        startMemorizeAutoReadLoop()
      } else if (uiState.value.autoReadTts) {
        updated.currentQuestion?.let { ttsHelper.speakFlashcardQuestion(it) }
      }
    }
  }

  fun closeMemorizeDeck(toLibrary: Boolean) {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    _uiState.update {
      it.copy(
        screen = if (toLibrary) AppScreen.LIBRARY else AppScreen.MEMORIZE_MENU,
        memorize = null,
      )
    }
    viewModelScope.launch { repository.clearActiveSession() }
  }

  // --- Exam Mode ---
  fun openExamSetup() {
    ttsHelper.stop()
    val scopedSize = uiState.value.scopedQuestions.size
    _uiState.update {
      it.copy(
        screen = AppScreen.EXAM_SETUP,
        examSetup =
          ExamSetupState(
            mode = ExamMode.FULL,
            selectedCategories = emptySet(),
            questionCountInput = minOf(20, maxOf(1, scopedSize)).toString(),
            timeLimitMinutesInput = "",
            negativeMarkInput = "0.25",
          ),
        emptySessionMessage = null,
      )
    }
  }

  fun updateExamMode(mode: ExamMode) {
    val scopedSize = uiState.value.scopedQuestions.size
    _uiState.update { state ->
      val nextCount =
        when (mode) {
          ExamMode.RANDOM ->
            state.examSetup.questionCountInput.toIntOrNull()?.takeIf { it > 0 }?.toString()
              ?: minOf(20, maxOf(1, scopedSize)).toString()
          ExamMode.CATEGORY -> ""
          ExamMode.FULL -> state.examSetup.questionCountInput
        }
      state.copy(
        examSetup =
          state.examSetup.copy(mode = mode, questionCountInput = nextCount, errorMessage = null)
      )
    }
  }

  fun toggleExamCategory(categoryName: String) {
    _uiState.update { state ->
      val next = state.examSetup.selectedCategories.toMutableSet()
      if (!next.add(categoryName)) next.remove(categoryName)
      state.copy(examSetup = state.examSetup.copy(selectedCategories = next, errorMessage = null))
    }
  }

  fun updateExamInputs(
    questionCount: String? = null,
    timeLimit: String? = null,
    negativeMark: String? = null,
  ) {
    _uiState.update { state ->
      state.copy(
        examSetup =
          state.examSetup.copy(
            questionCountInput = questionCount ?: state.examSetup.questionCountInput,
            timeLimitMinutesInput = timeLimit ?: state.examSetup.timeLimitMinutesInput,
            negativeMarkInput = negativeMark ?: state.examSetup.negativeMarkInput,
            errorMessage = null,
          )
      )
    }
  }

  fun startExam() {
    val state = uiState.value
    val setup = state.examSetup
    val depth = state.currentPath.size
    var pool = state.scopedQuestions
    if (setup.mode == ExamMode.CATEGORY) {
      if (setup.selectedCategories.isEmpty()) {
        _uiState.update {
          it.copy(examSetup = setup.copy(errorMessage = "Select at least one category."))
        }
        return
      }
      pool = pool.filter { q -> q.path.getOrNull(depth) in setup.selectedCategories }
    }
    pool = pool.shuffled()
    val requestedCount = setup.questionCountInput.trim().toIntOrNull()
    if (setup.mode != ExamMode.FULL && requestedCount != null && requestedCount > 0) {
      pool = pool.take(requestedCount)
    }
    if (pool.isEmpty()) {
      _uiState.update {
        it.copy(examSetup = setup.copy(errorMessage = "No questions available for these filters."))
      }
      return
    }
    val minutes = setup.timeLimitMinutesInput.trim().toIntOrNull()?.takeIf { it > 0 } ?: pool.size
    val negMark = setup.negativeMarkInput.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.25
    val endTime = System.currentTimeMillis() + minutes * 60_000L
    val active =
      ActiveExamUiState(
        questions = pool,
        selectedAnswers = List(pool.size) { -1 },
        currentIndex = 0,
        endTimeMillis = endTime,
        remainingSeconds = minutes * 60L,
        negativeMarkPerWrong = negMark,
      )
    _uiState.update { it.copy(screen = AppScreen.EXAM_ACTIVE, activeExam = active) }
    viewModelScope.launch { persistExam(active, state.currentPath, isPaused = false) }
    startExamTicker()
  }

  private fun startExamTicker() {
    examTickerJob?.cancel()
    examTickerJob =
      viewModelScope.launch {
        while (true) {
          val active = _uiState.value.activeExam ?: break
          val remaining = ((active.endTimeMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
          _uiState.update { it.copy(activeExam = active.copy(remainingSeconds = remaining)) }
          if (remaining <= 0L) {
            submitExam()
            break
          }
          delay(1000L)
        }
      }
  }

  fun selectExamAnswer(optionIndex: Int) {
    val active = _uiState.value.activeExam ?: return
    val updatedAnswers = active.selectedAnswers.toMutableList()
    if (active.currentIndex in updatedAnswers.indices) {
      updatedAnswers[active.currentIndex] = optionIndex
    }
    val updated = active.copy(selectedAnswers = updatedAnswers)
    val path = _uiState.value.currentPath
    _uiState.update { it.copy(activeExam = updated) }
    viewModelScope.launch { persistExam(updated, path, isPaused = false) }
  }

  fun jumpToExamQuestion(index: Int) {
    val active = _uiState.value.activeExam ?: return
    if (index !in active.questions.indices) return
    val updated = active.copy(currentIndex = index)
    val path = _uiState.value.currentPath
    _uiState.update { it.copy(activeExam = updated) }
    viewModelScope.launch { persistExam(updated, path, isPaused = false) }
  }

  fun submitExam() {
    examTickerJob?.cancel()
    val active = _uiState.value.activeExam ?: return
    var correct = 0
    var wrong = 0
    val answerPairs = mutableListOf<Pair<Long, Boolean>>()
    active.questions.forEachIndexed { idx, q ->
      val chosen = active.selectedAnswers.getOrElse(idx) { -1 }
      if (chosen >= 0) {
        val isCorrect = chosen == q.answerIndex
        if (isCorrect) correct++ else wrong++
        answerPairs += q.id to isCorrect
      }
    }
    val skipped = active.questions.size - correct - wrong
    val rawScore = correct - wrong * active.negativeMarkPerWrong
    val finalScore = kotlin.math.round(rawScore * 100.0) / 100.0
    val summary =
      ExamResultSummary(
        questions = active.questions,
        selectedAnswers = active.selectedAnswers,
        correctCount = correct,
        wrongCount = wrong,
        skippedCount = skipped,
        negativeMarkPerWrong = active.negativeMarkPerWrong,
        finalScore = finalScore,
      )
    _uiState.update {
      it.copy(
        screen = AppScreen.EXAM_RESULT,
        activeExam = null,
        examResult = summary,
        showSessionExitGuard = false,
      )
    }
    viewModelScope.launch {
      for ((qId, isOk) in answerPairs) {
        repository.recordMcqAnswer(qId, isOk)
      }
      repository.clearActiveSession()
    }
  }

  fun closeExamResultToLibrary() {
    _uiState.update { it.copy(screen = AppScreen.LIBRARY, examResult = null) }
  }

  // --- Imports & Backup ---
  fun importFolderTree(uri: Uri) {
    viewModelScope.launch {
      repository.setSourceFolderUri(uri.toString())
    }
    runImport { repository.importFromDocumentTree(uri) }
  }

  fun refreshPersistedSourceFolder(silent: Boolean = false) {
    viewModelScope.launch {
      val savedUri = repository.sourceFolderUri.first()
      if (savedUri.isBlank()) {
        if (!silent) {
          _uiState.update {
            it.copy(statusBanner = "এখনো কোনো Source Folder সেট করা হয়নি। Import থেকে বেছে নিন।")
          }
        }
        return@launch
      }
      _uiState.update { it.copy(isSyncingSourceFolder = true) }
      val result =
        runCatching { repository.importFromDocumentTree(Uri.parse(savedUri)) }
          .getOrNull()
      _uiState.update { state ->
        val banner =
          when {
            result == null ->
              if (silent) state.statusBanner else "Source Folder পাওয়া যায়নি; পুনরায় সিলেক্ট করুন।"
            result.filesImported > 0 ->
              "Source Folder রিফ্রেশ হয়েছে: ${result.filesImported} টি ফাইল (${result.questionsAddedOrUpdated} টি প্রশ্ন)।"
            !silent -> "Source Folder-এ কোনো নতুন JSON ফাইল পাওয়া যায়নি।"
            else -> state.statusBanner
          }
        state.copy(isSyncingSourceFolder = false, statusBanner = banner)
      }
    }
  }

  fun downloadOnlineLibrary() {
    runOnlineLibrarySync(incrementalOnly = false, silent = false)
  }

  fun syncOnlineLibrary(silent: Boolean = false) {
    runOnlineLibrarySync(incrementalOnly = true, silent = silent)
  }

  private fun runOnlineLibrarySync(incrementalOnly: Boolean, silent: Boolean) {
    if (onlineSyncJob?.isActive == true) {
      if (silent) return
      // Cancel background silent check if user explicitly tapped Download or Synchronize
      onlineSyncJob?.cancel()
    }
    onlineSyncJob =
      viewModelScope.launch {
        val activeUrl = com.example.drive.PublicDriveFolderClient.DEFAULT_PUBLIC_DRIVE_URL
        if (!silent) {
          _uiState.update {
            val progressMsg =
              if (incrementalOnly) "নতুন ফাইল খোঁজা ও সিনক্রোনাইজ হচ্ছে…"
              else "অনলাইন থেকে ডাউনলোড শুরু হয়েছে…"
            it.copy(
              isOnlineDownloading = !incrementalOnly,
              isOnlineSyncing = incrementalOnly,
              isSyncingDriveSource = true,
              isSyncingDriveAudio = true,
              driveAudioSyncError = null,
              onlineProgressCompleted = 0,
              onlineProgressTotal = 0,
              onlineProgressLabel = "ড্রাইভ ফোল্ডার স্ক্যান হচ্ছে…",
              onlineLibraryStatusMessage = progressMsg,
              statusBanner = progressMsg,
            )
          }
        }
        val outcome =
          runCatching {
            val jsonOutcome =
              repository.syncPublicDriveLibrary(
                urlOrId = activeUrl,
                onlyNewFiles = incrementalOnly,
                onScanProgress = { visited, files, folderName ->
                  if (!silent) {
                    _uiState.update { state ->
                      state.copy(
                        onlineProgressCompleted = 0,
                        onlineProgressTotal = 0,
                        onlineProgressLabel =
                          if (folderName.isNotBlank()) {
                            "ফোল্ডার স্ক্যান ($visited টি ফোল্ডার, $files টি ফাইল): $folderName"
                          } else {
                            "ফোল্ডার স্ক্যান ($visited টি ফোল্ডার, $files টি ফাইল)…"
                          },
                      )
                    }
                  }
                },
                onProgress = { completed, total, fileName ->
                  if (!silent) {
                    _uiState.update { state ->
                      state.copy(
                        onlineProgressCompleted = completed,
                        onlineProgressTotal = total,
                        onlineProgressLabel =
                          if (total > 0) "প্রশ্ন ফাইল ($completed/$total): $fileName"
                          else "ড্রাইভ ফোল্ডার স্ক্যান হচ্ছে…",
                      )
                    }
                  }
                },
              )
            val updatedQuestions = repository.allQuestions.first()
            val extTarget = _uiState.value.externalAudioTarget
            val audioUri = repository.audioFolderUri.first()
            val sourceUri = repository.sourceFolderUri.first()
            if (!silent) {
              _uiState.update { state ->
                state.copy(
                  onlineProgressCompleted = 0,
                  onlineProgressTotal = 0,
                  onlineProgressLabel = "অডিও ফাইল যাচাই ও ডাউনলোড হচ্ছে…",
                )
              }
            }
            val audioRes =
              audioSyncManager.syncAudioFolders(
                questions = updatedQuestions,
                externalTarget = extTarget,
                persistedAudioFolderUri = audioUri,
                persistedSourceFolderUri = sourceUri,
                persistedDriveAudioUrl = activeUrl,
                persistedDriveSourceUrl = activeUrl,
                preWalkedDriveResult = jsonOutcome.walkResult,
                onProgress = { completed, total, fileName ->
                  if (!silent) {
                    _uiState.update { state ->
                      state.copy(
                        onlineProgressCompleted = completed,
                        onlineProgressTotal = total,
                        onlineProgressLabel =
                          if (total > 0) "অডিও ডাউনলোড ($completed/$total): $fileName"
                          else "অডিও ফাইল যাচাই হচ্ছে…",
                      )
                    }
                  }
                },
              )
            jsonOutcome to audioRes
          }

        outcome
          .onSuccess { (jsonOutcome, audioRes) ->
            val newJson = jsonOutcome.newJsonFilesDownloaded
            val newQuestions = jsonOutcome.importResult.questionsAddedOrUpdated
            val newAudio = audioRes.newlyImportedCount
            val hasUpdates = newJson > 0 || newAudio > 0
            val msg =
              when {
                newJson > 0 && newAudio > 0 ->
                  "${if (incrementalOnly) "সিনক্রোনাইজ" else "ডাউনলোড"} সম্পন্ন! $newJson টি ফাইল ($newQuestions টি প্রশ্ন) ও $newAudio টি অডিও ফাইল ডাউনলোড হয়েছে।"
                newJson > 0 ->
                  "${if (incrementalOnly) "সিনক্রোনাইজ" else "ডাউনলোড"} সম্পন্ন! $newJson টি ফাইল থেকে $newQuestions টি প্রশ্ন যোগ হয়েছে।"
                newAudio > 0 ->
                  "${if (incrementalOnly) "সিনক্রোনাইজ" else "ডাউনলোড"} সম্পন্ন! $newAudio টি নতুন অডিও ফাইল ডাউনলোড হয়েছে।"
                jsonOutcome.totalJsonFilesInDrive == 0 && audioRes.discoveredFilesCount == 0 ->
                  "অনলাইন ফোল্ডারে এখনো কোনো JSON বা অডিও ফাইল পাওয়া যায়নি।"
                else ->
                  "সব ফাইল ইতোমধ্যে আপডেটেড আছে! নতুন কোনো ফাইল পাওয়া যায়নি।"
              }
            _uiState.update { state ->
              state.copy(
                isOnlineDownloading = false,
                isOnlineSyncing = false,
                isSyncingDriveSource = false,
                isSyncingDriveAudio = false,
                onlineProgressCompleted = 0,
                onlineProgressTotal = 0,
                onlineProgressLabel = "",
                driveAudioSyncError = audioRes.driveError,
                audioSyncResult = audioRes,
                onlineLibraryStatusMessage =
                  if (silent && !hasUpdates) state.onlineLibraryStatusMessage else msg,
                audioSyncStatusMessage =
                  if (silent && !hasUpdates) state.audioSyncStatusMessage else msg,
                statusBanner =
                  if (silent && !hasUpdates) state.statusBanner else msg,
              )
            }
          }
          .onFailure { err ->
            val errMsg =
              err.message ?: "অনলাইন ড্রাইভ ফোল্ডার থেকে ডাউনলোড করা যায়নি। ইন্টারনেট সংযোগ দেখুন।"
            _uiState.update { state ->
              state.copy(
                isOnlineDownloading = false,
                isOnlineSyncing = false,
                isSyncingDriveSource = false,
                isSyncingDriveAudio = false,
                onlineProgressCompleted = 0,
                onlineProgressTotal = 0,
                onlineProgressLabel = "",
                driveAudioSyncError = if (silent) state.driveAudioSyncError else errMsg,
                onlineLibraryStatusMessage =
                  if (silent) state.onlineLibraryStatusMessage else errMsg,
                statusBanner = if (silent) state.statusBanner else errMsg,
              )
            }
          }
      }
  }

  fun linkAndSyncDriveSourceFolder(rawInput: String) {
    val cleaned = rawInput.trim()
    if (com.example.drive.PublicDriveFolderClient.extractFolderId(cleaned) == null) {
      _uiState.update {
        it.copy(statusBanner = "সঠিক Google Drive পাবলিক ফোল্ডার লিংক বা Folder ID দিন।")
      }
      return
    }
    viewModelScope.launch {
      repository.setDriveSourceFolderUrl(cleaned)
      refreshDriveSourceFolder(silent = false, overrideUrl = cleaned)
    }
  }

  fun refreshDriveSourceFolder(silent: Boolean = false, overrideUrl: String? = null) {
    viewModelScope.launch {
      val savedUrl = overrideUrl ?: repository.driveSourceFolderUrl.first()
      if (savedUrl.isBlank()) {
        if (!silent) {
          _uiState.update {
            it.copy(statusBanner = "কোনো Google Drive পাবলিক ফোল্ডার লিংক যুক্ত করা হয়নি।")
          }
        }
        return@launch
      }
      _uiState.update {
        it.copy(
          isSyncingDriveSource = true,
          statusBanner = if (silent) it.statusBanner else "Google Drive ফোল্ডার পড়া হচ্ছে…",
        )
      }
      val outcome = runCatching { repository.importFromPublicDriveFolder(savedUrl) }
      outcome
        .onSuccess { (folderLabel, res) ->
          val msg =
            when {
              res.filesImported > 0 ->
                "Drive ফোল্ডার '$folderLabel' থেকে ${res.filesImported} টি JSON ফাইল (${res.questionsAddedOrUpdated} টি প্রশ্ন) ইমপোর্ট হয়েছে।"
              !silent ->
                "Drive ফোল্ডার '$folderLabel'-এ কোনো JSON ফাইল পাওয়া যায়নি (সাব-ফোল্ডারে .json আছে কি না দেখুন)।"
              else -> null
            }
          _uiState.update { state ->
            state.copy(
              isSyncingDriveSource = false,
              statusBanner = msg ?: state.statusBanner,
            )
          }
          if (res.filesImported > 0) {
            refreshAudioFolderSync(silent = true, forceDriveScan = true)
          }
        }
        .onFailure { err ->
          _uiState.update { state ->
            state.copy(
              isSyncingDriveSource = false,
              statusBanner =
                if (silent) state.statusBanner
                else (err.message ?: "Google Drive ফোল্ডার পড়া যায়নি। ফোল্ডারটি পাবলিক করা আছে কি না দেখুন।"),
            )
          }
        }
    }
  }

  fun unlinkDriveSourceFolder() {
    viewModelScope.launch {
      repository.setDriveSourceFolderUrl("")
      _uiState.update {
        it.copy(statusBanner = "Google Drive JSON ফোল্ডারের সংযোগ বিচ্ছিন্ন করা হয়েছে।")
      }
    }
  }

  fun importZipFile(uri: Uri) {
    runImport { repository.importFromZipUri(uri) }
  }

  fun importJsonFiles(uris: List<Uri>) {
    if (uris.isEmpty()) return
    runImport { repository.importFromJsonUris(uris) }
  }

  fun importRawJsonText(rawText: String, folderPath: String, onDone: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImporting = true) }
      val msg =
        try {
          val res = repository.importRawJson(rawText, folderPath)
          "${res.questionsAddedOrUpdated} questions added" +
            if (res.skippedCount > 0) ", ${res.skippedCount} skipped (duplicate or invalid)." else "."
        } catch (_: Exception) {
          "Could not read JSON. Make sure it starts with [ and ends with ]."
        }
      _uiState.update { it.copy(isImporting = false, statusBanner = msg) }
      onDone(msg)
    }
  }

  private fun runImport(block: suspend () -> ImportResult) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImporting = true, statusBanner = "Reading files…") }
      val result =
        runCatching { block() }
          .getOrElse {
            _uiState.update { it.copy(isImporting = false, statusBanner = "Could not read selected source.") }
            return@launch
          }
      val summary =
        if (result.filesImported == 0) {
          "No valid JSON files found."
        } else {
          buildString {
            append("Imported ${result.filesImported} file(s): ${result.questionsAddedOrUpdated} questions added or updated.")
            if (result.skippedCount > 0) append(" Skipped ${result.skippedCount} duplicate/invalid.")
            if (result.failedFiles.isNotEmpty()) append(" Failed: ${result.failedFiles.joinToString(", ")}.")
          }
        }
      _uiState.update { it.copy(isImporting = false, statusBanner = summary) }
    }
  }

  fun buildBackupJson(onReady: (String) -> Unit) {
    viewModelScope.launch {
      val json = repository.exportBackupJson()
      onReady(json)
    }
  }

  fun restoreBackup(rawText: String, onDone: (String) -> Unit) {
    viewModelScope.launch {
      val msg =
        try {
          val res = repository.restoreBackupJson(rawText)
          "${res.questionsAddedOrUpdated} questions restored."
        } catch (_: Exception) {
          "Could not read backup JSON."
        }
      _uiState.update { it.copy(statusBanner = msg) }
      onDone(msg)
    }
  }

  fun clearStatusBanner() {
    _uiState.update { it.copy(statusBanner = null, emptySessionMessage = null) }
  }

  fun setAiHelperSheetVisible(visible: Boolean) {
    _uiState.update { it.copy(showAiHelperSheet = visible) }
  }

  // --- Back-Press & Accidental Exit Safety Guard ---
  fun handleBackPress() {
    val state = _uiState.value
    if (state.showBatchDownloadSheet) {
      _uiState.update { it.copy(showBatchDownloadSheet = false) }
      return
    }
    if (state.showVoiceStudioSheet) {
      _uiState.update { it.copy(showVoiceStudioSheet = false) }
      return
    }
    if (state.showAiHelperSheet) {
      _uiState.update { it.copy(showAiHelperSheet = false) }
      return
    }
    if (state.showDeleteFolderConfirm) {
      _uiState.update { it.copy(showDeleteFolderConfirm = false) }
      return
    }
    if (state.showSessionExitGuard) {
      _uiState.update { it.copy(showSessionExitGuard = false) }
      return
    }
    if (state.showAppExitDialog) {
      _uiState.update { it.copy(showAppExitDialog = false) }
      return
    }

    when (state.screen) {
      AppScreen.PRACTICE -> {
        if (state.practice?.isComplete == true) {
          finishPracticeToLibrary()
        } else {
          _uiState.update { it.copy(showSessionExitGuard = true) }
        }
      }
      AppScreen.MEMORIZE_DECK -> {
        if (state.memorize?.isComplete == true) {
          closeMemorizeDeck(toLibrary = false)
        } else {
          cancelMemorizeAutoRead(clearActiveFlag = true)
          ttsHelper.stop()
          _uiState.update { it.copy(showSessionExitGuard = true) }
        }
      }
      AppScreen.EXAM_ACTIVE -> {
        _uiState.update { it.copy(showSessionExitGuard = true) }
      }
      AppScreen.MEMORIZE_MENU,
      AppScreen.EXAM_SETUP -> {
        _uiState.update { it.copy(screen = AppScreen.LIBRARY) }
      }
      AppScreen.EXAM_RESULT -> {
        closeExamResultToLibrary()
      }
      AppScreen.SETTINGS -> {
        closeSettings()
      }
      AppScreen.FOLDERS -> {
        if (state.currentPath.isNotEmpty()) {
          navigateToBreadcrumb(state.currentPath.lastIndex - 1)
        } else {
          _uiState.update { it.copy(showAppExitDialog = true) }
        }
      }
      AppScreen.AUDIO -> {
        if (state.audioBrowserPath.isNotEmpty()) {
          navigateAudioBreadcrumb(state.audioBrowserPath.lastIndex - 1)
        } else {
          _uiState.update { it.copy(showAppExitDialog = true) }
        }
      }
      AppScreen.LIBRARY,
      AppScreen.IMPORT,
      AppScreen.THEMES,
      AppScreen.BACKUP -> {
        _uiState.update { it.copy(showAppExitDialog = true) }
      }
    }
  }

  fun dismissSessionExitGuard() {
    _uiState.update { it.copy(showSessionExitGuard = false) }
  }

  fun pauseSessionAndGoToLibrary() {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    examTickerJob?.cancel()
    val state = _uiState.value
    val path = state.currentPath
    viewModelScope.launch {
      when (state.screen) {
        AppScreen.PRACTICE -> state.practice?.let { persistPractice(it, path, isPaused = true) }
        AppScreen.MEMORIZE_DECK -> state.memorize?.let { persistMemorize(it, path, isPaused = true) }
        AppScreen.EXAM_ACTIVE -> state.activeExam?.let { persistExam(it, path, isPaused = true) }
        else -> Unit
      }
      _uiState.update {
        it.copy(
          screen = AppScreen.LIBRARY,
          practice = null,
          memorize = null,
          activeExam = null,
          showSessionExitGuard = false,
          statusBanner = "Session saved safely in cache. Tap Resume anytime!",
        )
      }
    }
  }

  fun discardActiveSessionAndExit() {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    examTickerJob?.cancel()
    _uiState.update {
      it.copy(
        screen = AppScreen.LIBRARY,
        practice = null,
        memorize = null,
        activeExam = null,
        showSessionExitGuard = false,
      )
    }
    viewModelScope.launch { repository.clearActiveSession() }
  }

  fun dismissAppExitDialog() {
    _uiState.update { it.copy(showAppExitDialog = false) }
  }

  fun confirmAppExit() {
    cancelMemorizeAutoRead(clearActiveFlag = true)
    ttsHelper.stop()
    _uiState.update { it.copy(showAppExitDialog = false) }
    _exitAppEvent.value = true
  }

  fun acknowledgeExitEvent() {
    _exitAppEvent.value = false
  }

  private suspend fun persistPractice(
    state: PracticeUiState,
    scopePath: List<String>,
    isPaused: Boolean,
  ) {
    repository.saveActiveSession(
      ActiveSessionSnapshot(
        type = "PRACTICE",
        scopePath = scopePath,
        questionIds = state.questions.map { it.id },
        currentIndex = state.currentIndex,
        practiceMode = state.mode.name,
        practiceCorrectCount = state.correctCount,
        practiceAnsweredCurrent = state.answeredCurrent,
        practiceSelectedOption = state.selectedOption,
        isPausedInBackground = isPaused,
      )
    )
  }

  private suspend fun persistMemorize(
    state: MemorizeUiState,
    scopePath: List<String>,
    isPaused: Boolean,
  ) {
    repository.saveActiveSession(
      ActiveSessionSnapshot(
        type = "MEMORIZE",
        scopePath = scopePath,
        questionIds = state.questions.map { it.id },
        currentIndex = state.currentIndex,
        memorizeFilter = state.filter.name,
        memorizeYesCount = state.yesCount,
        memorizeNoCount = state.noCount,
        memorizeAnswerShown = state.answerShown,
        isPausedInBackground = isPaused,
      )
    )
  }

  private suspend fun persistExam(
    state: ActiveExamUiState,
    scopePath: List<String>,
    isPaused: Boolean,
  ) {
    repository.saveActiveSession(
      ActiveSessionSnapshot(
        type = "EXAM",
        scopePath = scopePath,
        questionIds = state.questions.map { it.id },
        currentIndex = state.currentIndex,
        examAnswers = state.selectedAnswers,
        examEndTimeMillis = state.endTimeMillis,
        examNegativeMark = state.negativeMarkPerWrong,
        isPausedInBackground = isPaused,
      )
    )
  }

  override fun onCleared() {
    super.onCleared()
    memorizeAutoReadJob?.cancel()
    examTickerJob?.cancel()
    ttsHelper.shutdown()
  }
}
