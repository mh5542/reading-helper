package com.example

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.McqQuestion
import com.example.data.model.QuestionJsonDto
import com.example.data.model.QuestionJsonNormalizer
import com.example.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name and 10 distinct themes are configured`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("MCQ Trainer", context.getString(R.string.app_name))
    assertEquals(10, AppThemes.all.size)
    assertEquals(10, AppThemes.all.map { it.id }.toSet().size)
  }

  @Test
  fun `json normalizer handles bengali and english answer formats`() {
    val bnDto =
      QuestionJsonDto(
        question = "বাংলাদেশের রাজধানী?",
        options = listOf("চট্টগ্রাম", "ঢাকা", "সিলেট", "রাজশাহী"),
        answer = "খ",
        explanation = "ঢাকা",
      )
    val parsedBn = QuestionJsonNormalizer.toMcqQuestion(bnDto)
    assertNotNull(parsedBn)
    assertEquals(1, parsedBn!!.answerIndex)

    val strDto =
      QuestionJsonDto(
        q = "2 + 2 = ?",
        o = listOf("3", "4", "5", "6"),
        a = "2",
      )
    val parsedStr = QuestionJsonNormalizer.toMcqQuestion(strDto)
    assertNotNull(parsedStr)
    assertEquals(2, parsedStr!!.answerIndex)
  }

  @Test
  fun `six bottom nav tabs exist and study library stays uncluttered`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_library").assertIsDisplayed()
    composeRule.onNodeWithTag("nav_folders").assertIsDisplayed()
    composeRule.onNodeWithTag("nav_audio").assertIsDisplayed()
    composeRule.onNodeWithTag("nav_import").assertIsDisplayed()
    composeRule.onNodeWithTag("nav_themes").assertIsDisplayed()
    composeRule.onNodeWithTag("nav_backup").assertIsDisplayed()

    composeRule.onNodeWithTag("header_settings_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("study_change_folder_btn").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("root_source_folder_btn").fetchSemanticsNodes().isEmpty())
    assertTrue(composeRule.onAllNodesWithTag("root_zip_btn").fetchSemanticsNodes().isEmpty())
    assertTrue(composeRule.onAllNodesWithTag("tile_batch_audio").fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun `settings auto download toggle defaults off and persists toggle`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("header_settings_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("settings_auto_download_switch").fetchSemanticsNodes().isNotEmpty()
    }
    val switchNode = composeRule.onNodeWithTag("settings_auto_download_switch")
    switchNode.assertIsDisplayed()
    assertEquals(
      ToggleableState.Off,
      switchNode.fetchSemanticsNode().config[SemanticsProperties.ToggleableState],
    )

    switchNode.performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onNodeWithTag("settings_auto_download_switch")
        .fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On
    }

    composeRule.onNodeWithTag("settings_back_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("library_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun `theme switching and back press exit safety guard work`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("header_theme_chip").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_themes").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("themes_grid")
      .performScrollToNode(hasTestTag("theme_card_obsidian_pro"))
    composeRule.onNodeWithTag("theme_card_obsidian_pro").performClick()
    composeRule
      .onNodeWithTag("themes_grid")
      .performScrollToNode(hasTestTag("active_theme_banner"))
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithText("Active: Obsidian Pro").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("Active: Obsidian Pro").assertIsDisplayed()

    composeRule.activityRule.scenario.onActivity { activity ->
      activity.onBackPressedDispatcher.onBackPressed()
    }
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("stay_in_app_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("stay_in_app_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("stay_in_app_btn").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `import json folders browsing and active exam back guard protect session`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_import").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("paste_folder_input").performScrollTo().performTextReplacement("Bangla/Grammar")
    composeRule
      .onNodeWithTag("paste_json_input")
      .performScrollTo()
      .performTextReplacement(
        "[{\"question\":\"'বিদ্যালয়' এর সন্ধি বিচ্ছেদ?\",\"options\":[\"বিদ্যা+আলয়\",\"বিদ্য+আলয়\",\"বিদ্যা+লয়\",\"বি+দয়ালয়\"],\"answer\":0,\"explanation\":\"স্বরসন্ধি\"}]"
      )
    composeRule.onNodeWithTag("save_pasted_json_btn").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("paste_feedback_text").fetchSemanticsNodes().isNotEmpty()
    }

    // Open Folders tab, drill into Bangla, click leaf Grammar file to scope Study
    composeRule.onNodeWithTag("nav_folders").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("folders_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("folders_lazy_column")
      .performScrollToNode(hasTestTag("folder_row_Bangla"))
    composeRule.onNodeWithTag("folder_row_Bangla").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("folder_breadcrumb_0").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("folders_lazy_column")
      .performScrollToNode(hasTestTag("folder_row_Grammar"))
    composeRule.onNodeWithTag("folder_row_Grammar").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("library_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("Bangla › Grammar").assertIsDisplayed()

    composeRule.onNodeWithTag("library_lazy_column").performScrollToNode(hasTestTag("tile_take_exam"))
    composeRule.onNodeWithTag("tile_take_exam").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("start_exam_btn").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("exam_option_0").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("exam_option_0").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("exam_active_back_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("pause_session_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("pause_session_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("library_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("library_lazy_column")
      .performScrollToNode(hasTestTag("resume_session_btn"))
    composeRule.onNodeWithTag("resume_session_btn").assertIsDisplayed()
  }

  @Test
  fun `voice studio sheet opens and toggles human ai voice`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("header_voice_btn").assertIsDisplayed().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("voice_ai_switch").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("Voice Studio").assertIsDisplayed()
    composeRule.onNodeWithTag("voice_cache_stats_text").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("voice_studio_settings_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("voice_preview_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("voice_ai_switch").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `persistent voice folder caches and resolves saved audio offline`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = com.example.ai.AiVoiceEngine(context)
    engine.clearPersistentCache()
    assertEquals(0, engine.cachedStats.value.clipCount)

    // Simulate a saved WAV clip in filesDir/voice_audio using AiVoiceEngine's folder naming
    val voiceDir = java.io.File(context.filesDir, "voice_audio")
    voiceDir.mkdirs()
    val sampleText = "বাংলাদেশের রাজধানী ঢাকা"
    val digest =
      java.security.MessageDigest.getInstance("SHA-256")
        .digest(sampleText.toByteArray(Charsets.UTF_8))
        .take(12)
        .joinToString("") { "%02x".format(it) }
    val clipFile = java.io.File(voiceDir, "${digest}_kore.wav")
    clipFile.writeBytes(ByteArray(128) { 1 })

    val resolvedExact = engine.findCachedAudioFile(sampleText, "Kore")
    assertNotNull(resolvedExact)
    assertEquals(clipFile.absolutePath, resolvedExact!!.absolutePath)

    // Also resolves for offline fallback even if another voice persona is selected
    val resolvedFallback = engine.findCachedAudioFile(sampleText, "Puck")
    assertNotNull(resolvedFallback)

    engine.clearPersistentCache()
    assertEquals(0, engine.cachedStats.value.clipCount)
  }

  @Test
  fun `practice playback does not write audio cache when auto download is off`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ttsHelper = com.example.tts.TtsHelper(context)
    ttsHelper.clearSavedAudioCache()
    ttsHelper.updateSettings(
      com.example.data.local.VoiceSettings(
        useHumanAiVoice = true,
        autoDownloadAudioInPractice = false,
      )
    )
    val q =
      McqQuestion(
        id = 10L,
        path = listOf("Bangla"),
        subject = "Bangla",
        topic = "Test",
        question = "বাংলাদেশের জাতীয় পাখি কী?",
        options = listOf("দোয়েল", "টিয়া", "ময়না", "কাক"),
        answerIndex = 0,
      )
    ttsHelper.speakQuestion(q)
    assertEquals(0, ttsHelper.cachedVoiceStats.value.clipCount)
    ttsHelper.shutdown()
  }

  @Test
  fun `audio tab enforces strict gemini api key mode and interval controls`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_audio").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("batch_pick_json_file_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("Batch Audio Download").assertIsDisplayed()
    composeRule.onNodeWithTag("batch_pick_json_file_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("audio_practice_perm_pill").assertIsDisplayed()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("batch_mode_natural_hd"))
    composeRule.onNodeWithTag("batch_mode_natural_hd").assertIsDisplayed()
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("batch_mode_gemini_human_ai"))
    composeRule.onNodeWithTag("batch_mode_gemini_human_ai").performClick()
    composeRule.waitForIdle()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("gemini_api_key_input"))
    composeRule.onNodeWithTag("gemini_api_key_input").assertIsDisplayed()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("interval_chip_30"))
    composeRule.onNodeWithTag("gemini_interval_card").assertIsDisplayed()
    composeRule.onNodeWithTag("interval_chip_30").performClick()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("gemini_api_key_label_input"))
    composeRule.onNodeWithTag("gemini_api_key_label_input").performTextReplacement("My Key 1")
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("gemini_api_key_input"))
    composeRule.onNodeWithTag("gemini_api_key_input").performTextReplacement("AIzaSyTestKeyExample123456789")
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("add_gemini_api_key_btn"))
    composeRule.onNodeWithTag("add_gemini_api_key_btn").performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("api_key_item_0").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("audio_lazy_column").performScrollToNode(hasTestTag("api_key_item_0"))
    composeRule.onNodeWithTag("api_key_item_0").assertIsDisplayed()
  }

  @Test
  fun `gemini batch mode never falls back to natural hd when api key is missing`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val ttsHelper = com.example.tts.TtsHelper(context)
      val downloader = com.example.audio.BatchAudioDownloader(context, ttsHelper)
      val q =
        McqQuestion(
          id = 1L,
          path = listOf("Bangla"),
          subject = "Bangla",
          topic = "General",
          question = "বাংলাদেশের রাজধানী কোনটি?",
          options = listOf("চট্টগ্রাম", "ঢাকা", "সিলেট", "রাজশাহী"),
          answerIndex = 1,
        )
      val target =
        com.example.audio.BatchAudioTarget(
          title = "Bangla",
          pathSegments = listOf("Bangla"),
          questions = listOf(q),
        )

      downloader.downloadBatch(
        target = target,
        mode = com.example.audio.BatchVoiceMode.GEMINI_HUMAN_AI,
        voiceName = "Kore",
        apiKeys = emptyList(),
        activeApiKeyId = "",
        autoRotateKey = true,
        intervalSeconds = 21,
        onRotateKey = {},
      )

      val state = downloader.state.value
      assertTrue(state.isFinished)
      assertTrue(state.needsApiKey)
      assertEquals(0, state.hdGeneratedCount)
      assertEquals(0, state.exportedCount)
      ttsHelper.shutdown()
    }

  @Test
  fun `gemini cache lookup ignores device hd clips`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = com.example.ai.AiVoiceEngine(context)
    engine.clearPersistentCache()

    val voiceDir = java.io.File(context.filesDir, "voice_audio")
    voiceDir.mkdirs()
    val sampleText = "একটি নমুনা প্রশ্ন"
    val digest =
      java.security.MessageDigest.getInstance("SHA-256")
        .digest(sampleText.toByteArray(Charsets.UTF_8))
        .take(12)
        .joinToString("") { "%02x".format(it) }
    val hdClip = java.io.File(voiceDir, "${digest}_ghd.wav")
    hdClip.writeBytes(ByteArray(128) { 2 })

    org.junit.Assert.assertNull(engine.findCachedGeminiAudioFile(sampleText, "Kore"))
    assertNotNull(engine.findCachedDeviceTtsFile(sampleText))

    engine.clearPersistentCache()
  }

  @Test
  fun `voice studio switches to elevenlabs provider and adds api key`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("header_voice_btn").assertIsDisplayed().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("voice_provider_eleven_labs").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("voice_provider_eleven_labs").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("elevenlabs_model_eleven_v3").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("elevenlabs_model_eleven_v3").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("elevenlabs_voice_sarah").performScrollTo().assertIsDisplayed()

    composeRule
      .onNodeWithTag("elevenlabs_api_key_label_input")
      .performScrollTo()
      .performTextReplacement("EL Studio Key")
    composeRule
      .onNodeWithTag("elevenlabs_api_key_input")
      .performScrollTo()
      .performTextReplacement("sk_test_elevenlabs_studio_123456")
    composeRule.onNodeWithTag("add_elevenlabs_api_key_btn").performScrollTo().performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("elevenlabs_api_key_item_0").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("elevenlabs_api_key_item_0").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `audio tab displays elevenlabs voice model api key and interval controls`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_audio").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("audio_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("batch_mode_eleven_labs_ai"))
    composeRule.onNodeWithTag("batch_mode_eleven_labs_ai").performClick()
    composeRule.waitForIdle()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_model_eleven_v3"))
    composeRule.onNodeWithTag("elevenlabs_model_eleven_v3").assertIsDisplayed()
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_model_eleven_flash_v2_5"))
    composeRule.onNodeWithTag("elevenlabs_model_eleven_flash_v2_5").performClick()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("el_interval_chip_5"))
    composeRule.onNodeWithTag("elevenlabs_interval_card").assertIsDisplayed()
    composeRule.onNodeWithTag("el_interval_chip_5").performClick()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_api_key_label_input"))
    composeRule.onNodeWithTag("elevenlabs_api_key_label_input").performTextReplacement("EL Batch Key")
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_api_key_input"))
    composeRule.onNodeWithTag("elevenlabs_api_key_input").performTextReplacement("sk_test_elevenlabs_batch_987654")
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("add_elevenlabs_api_key_btn"))
    composeRule.onNodeWithTag("add_elevenlabs_api_key_btn").performClick()

    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("elevenlabs_api_key_item_0").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("audio_lazy_column").performScrollToNode(hasTestTag("elevenlabs_api_key_item_0"))
    composeRule.onNodeWithTag("elevenlabs_api_key_item_0").assertIsDisplayed()
  }

  @Test
  fun `elevenlabs batch mode never falls back to natural hd or gemini when api key is missing`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val ttsHelper = com.example.tts.TtsHelper(context)
      val downloader = com.example.audio.BatchAudioDownloader(context, ttsHelper)
      val q =
        McqQuestion(
          id = 2L,
          path = listOf("Bangla"),
          subject = "Bangla",
          topic = "General",
          question = "বাংলাদেশের জাতীয় ফুল কোনটি?",
          options = listOf("গোলাপ", "শাপলা", "জবা", "বেলী"),
          answerIndex = 1,
        )
      val target =
        com.example.audio.BatchAudioTarget(
          title = "Bangla",
          pathSegments = listOf("Bangla"),
          questions = listOf(q),
        )

      downloader.downloadBatch(
        target = target,
        mode = com.example.audio.BatchVoiceMode.ELEVEN_LABS_AI,
        voiceName = "Kore",
        apiKeys = emptyList(),
        activeApiKeyId = "",
        autoRotateKey = true,
        intervalSeconds = 21,
        onRotateKey = {},
        elevenLabsApiKeys = emptyList(),
        activeElevenLabsKeyId = "",
        autoRotateElevenLabsKey = true,
        elevenLabsVoiceId = "EXAVITQu4vr4xnSDxMaL",
        elevenLabsModelId = "eleven_v3",
        elevenLabsIntervalSeconds = 3,
        onRotateElevenLabsKey = {},
      )

      val state = downloader.state.value
      assertTrue(state.isFinished)
      assertTrue(state.needsApiKey)
      assertEquals(0, state.hdGeneratedCount)
      assertEquals(0, state.aiGeneratedCount)
      assertEquals(0, state.elevenLabsGeneratedCount)
      assertEquals(0, state.exportedCount)
      ttsHelper.shutdown()
    }

  @Test
  fun `elevenlabs cache lookup resolves mp3 clips and ignores device hd or gemini clips`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = com.example.ai.AiVoiceEngine(context)
    engine.clearPersistentCache()

    val voiceDir = java.io.File(context.filesDir, "voice_audio")
    voiceDir.mkdirs()
    val sampleText = "একটি নমুনা ইলেভেন ল্যাবস প্রশ্ন"
    val digest =
      java.security.MessageDigest.getInstance("SHA-256")
        .digest(sampleText.toByteArray(Charsets.UTF_8))
        .take(12)
        .joinToString("") { "%02x".format(it) }

    val hdClip = java.io.File(voiceDir, "${digest}_ghd.wav")
    hdClip.writeBytes(ByteArray(128) { 2 })
    val geminiClip = java.io.File(voiceDir, "${digest}_kore.wav")
    geminiClip.writeBytes(ByteArray(128) { 3 })

    org.junit.Assert.assertNull(
      engine.findCachedElevenLabsAudioFile(sampleText, "EXAVITQu4vr4xnSDxMaL", "eleven_v3")
    )

    val elClip = java.io.File(voiceDir, "${digest}_el_exavitqu4v_elevenv3.mp3")
    elClip.writeBytes(ByteArray(128) { 4 })

    val resolvedExact =
      engine.findCachedElevenLabsAudioFile(sampleText, "EXAVITQu4vr4xnSDxMaL", "eleven_v3")
    assertNotNull(resolvedExact)
    assertEquals(elClip.absolutePath, resolvedExact!!.absolutePath)
    assertNotNull(engine.findCachedAudioFile(sampleText, "Sarah"))

    engine.clearPersistentCache()
  }

  @Test
  fun `batch downloader processes question correct and wrong clips for each mcq`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()

      val q =
        McqQuestion(
          id = 3L,
          path = listOf("Bangla"),
          subject = "Bangla",
          topic = "General",
          question = "বাংলাদেশের রাজধানী কোনটি?",
          options = listOf("চট্টগ্রাম", "ঢাকা", "সিলেট", "রাজশাহী"),
          answerIndex = 1,
          explanation = "ঢাকা বাংলাদেশের রাজধানী।",
        )
      val qScript = ttsHelper.buildQuestionAiScript(q)
      val correctScript =
        ttsHelper.buildFeedbackSpeechText(
          isCorrect = true,
          correctOption = "ঢাকা",
          explanation = q.explanation,
        )
      val wrongScript =
        ttsHelper.buildFeedbackSpeechText(
          isCorrect = false,
          correctOption = "ঢাকা",
          explanation = q.explanation,
        )

      val voiceDir = java.io.File(context.filesDir, "voice_audio")
      voiceDir.mkdirs()
      listOf(qScript, correctScript, wrongScript).forEach { script ->
        val digest =
          java.security.MessageDigest.getInstance("SHA-256")
            .digest(script.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        java.io.File(voiceDir, "${digest}_el_exavitqu4v_elevenv3.mp3").writeBytes(ByteArray(128) { 5 })
      }

      val cm =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
      val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
      org.robolectric.Shadows.shadowOf(caps)
        .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
      org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

      val downloader = com.example.audio.BatchAudioDownloader(context, ttsHelper)
      val target =
        com.example.audio.BatchAudioTarget(
          title = "Bangla",
          pathSegments = listOf("Bangla"),
          questions = listOf(q),
        )
      downloader.downloadBatch(
        target = target,
        mode = com.example.audio.BatchVoiceMode.ELEVEN_LABS_AI,
        voiceName = "Kore",
        apiKeys = emptyList(),
        activeApiKeyId = "",
        autoRotateKey = true,
        intervalSeconds = 21,
        onRotateKey = {},
        elevenLabsApiKeys =
          listOf(com.example.data.local.GeminiApiKeyEntry(id = "k1", label = "EL", key = "sk_test")),
        activeElevenLabsKeyId = "k1",
        autoRotateElevenLabsKey = true,
        elevenLabsVoiceId = "EXAVITQu4vr4xnSDxMaL",
        elevenLabsModelId = "eleven_v3",
        elevenLabsIntervalSeconds = 3,
        onRotateElevenLabsKey = {},
      )

      val state = downloader.state.value
      assertTrue(state.isFinished)
      org.junit.Assert.assertNull(state.engineNote)
      assertEquals(3, state.totalCount)
      assertEquals(3, state.processedCount)
      assertEquals(3, state.cachedReusedCount)
      assertEquals(0, state.failedCount)

      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `elevenlabs voice options have listen buttons and show helpful guidance if key missing`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_audio").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("audio_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("batch_mode_eleven_labs_ai"))
    composeRule.onNodeWithTag("batch_mode_eleven_labs_ai").performClick()
    composeRule.waitForIdle()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_preview_sarah"))
    composeRule.onNodeWithTag("elevenlabs_preview_sarah").assertIsDisplayed().performClick()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_preview_error"))
    composeRule.onNodeWithTag("elevenlabs_preview_error").assertIsDisplayed()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("elevenlabs_preview_aria"))
    composeRule.onNodeWithTag("elevenlabs_preview_aria").assertIsDisplayed()
    composeRule.onNodeWithTag("elevenlabs_voice_aria").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `elevenlabs error classifier separates quota and unusual activity from invalid key`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = com.example.ai.AiVoiceEngine(context)

    val quotaOutcome =
      engine.classifyElevenLabsError(
        httpCode = 401,
        rawBody =
          """{"detail":{"status":"quota_exceeded","message":"This request exceeds your quota of 10000 credits."}}""",
        retryAfterHeader = null,
      )
    assertTrue(quotaOutcome is com.example.ai.ApiKeySynthesisOutcome.RateLimited)
    assertTrue((quotaOutcome as com.example.ai.ApiKeySynthesisOutcome.RateLimited).isHardZero)

    val unusualOutcome =
      engine.classifyElevenLabsError(
        httpCode = 401,
        rawBody =
          """{"detail":{"status":"detected_unusual_activity","message":"Unusual activity detected. Free Tier usage disabled."}}""",
        retryAfterHeader = null,
      )
    assertTrue(unusualOutcome is com.example.ai.ApiKeySynthesisOutcome.Error)
    assertTrue(
      (unusualOutcome as com.example.ai.ApiKeySynthesisOutcome.Error).message.contains(
        "Unusual activity",
        ignoreCase = true,
      )
    )

    val permOutcome =
      engine.classifyElevenLabsError(
        httpCode = 401,
        rawBody =
          """{"detail":{"status":"missing_permissions","message":"The API key is missing permissions: text_to_speech"}}""",
        retryAfterHeader = null,
      )
    assertTrue(permOutcome is com.example.ai.ApiKeySynthesisOutcome.InvalidKey)
    assertTrue(
      (permOutcome as com.example.ai.ApiKeySynthesisOutcome.InvalidKey).message.contains(
        "text_to_speech",
        ignoreCase = true,
      )
    )
  }

  @Test
  fun `audio sync restores legacy downloaded clips after reinstall and reuses them without redownload`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()
      assertEquals(0, engine.cachedStats.value.clipCount)

      val q =
        McqQuestion(
          id = 101L,
          path = listOf("Bangla"),
          subject = "Bangla",
          topic = "General",
          question = "বাংলাদেশের রাজধানী কোনটি?",
          options = listOf("চট্টগ্রাম", "ঢাকা", "সিলেট", "রাজশাহী"),
          answerIndex = 1,
          explanation = "ঢাকা বাংলাদেশের রাজধানী।",
        )

      // Simulate old downloaded clips sitting in external Downloads/MCQ_Trainer_Audio/Bangla (without manifest)
      val extBase =
        context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
          ?: java.io.File(context.filesDir, "Downloads")
      val oldFolder = java.io.File(extBase, "MCQ_Trainer_Audio/Bangla").apply { mkdirs() }
      oldFolder.listFiles()?.forEach { it.delete() }

      val qFileName =
        com.example.audio.DownloadsAudioExporter.buildClipFileName(0, q.question, "mp3", "1_প্রশ্ন")
      val cFileName =
        com.example.audio.DownloadsAudioExporter.buildClipFileName(0, q.question, "mp3", "2_সঠিক")
      val wFileName =
        com.example.audio.DownloadsAudioExporter.buildClipFileName(0, q.question, "mp3", "3_ভুল")
      listOf(qFileName, cFileName, wFileName).forEach { name ->
        java.io.File(oldFolder, name).writeBytes(ByteArray(128) { 9 })
      }

      val syncManager = com.example.audio.AudioFolderSyncManager(context, engine, ttsHelper)
      val syncResult =
        syncManager.syncAudioFolders(
          questions = listOf(q),
          externalTarget = null,
          persistedAudioFolderUri = "",
        )

      assertEquals(3, syncResult.matchedCount)
      assertEquals(3, syncResult.newlyImportedCount)
      assertEquals(3, engine.cachedStats.value.clipCount)

      // Now run BatchAudioDownloader in ELEVEN_LABS_AI mode — it should reuse all 3 restored clips!
      val cm =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
      val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
      org.robolectric.Shadows.shadowOf(caps)
        .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
      org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

      val downloader = com.example.audio.BatchAudioDownloader(context, ttsHelper)
      val target =
        com.example.audio.BatchAudioTarget(
          title = "Bangla",
          pathSegments = listOf("Bangla"),
          questions = listOf(q),
        )
      downloader.downloadBatch(
        target = target,
        mode = com.example.audio.BatchVoiceMode.ELEVEN_LABS_AI,
        voiceName = "Kore",
        apiKeys = emptyList(),
        activeApiKeyId = "",
        autoRotateKey = true,
        intervalSeconds = 21,
        onRotateKey = {},
        elevenLabsApiKeys =
          listOf(com.example.data.local.GeminiApiKeyEntry(id = "k1", label = "EL", key = "sk_test")),
        activeElevenLabsKeyId = "k1",
        autoRotateElevenLabsKey = true,
        elevenLabsVoiceId = "EXAVITQu4vr4xnSDxMaL",
        elevenLabsModelId = "eleven_v3",
        elevenLabsIntervalSeconds = 3,
        onRotateElevenLabsKey = {},
      )

      val state = downloader.state.value
      assertTrue(state.isFinished)
      assertEquals(3, state.cachedReusedCount)
      assertEquals(0, state.elevenLabsGeneratedCount)
      assertEquals(0, state.failedCount)

      oldFolder.deleteRecursively()
      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `audio screen displays audio sync card and sync controls`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_audio").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("audio_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("audio_sync_card"))
    composeRule.onNodeWithTag("audio_sync_card").assertIsDisplayed()
    composeRule.onNodeWithTag("audio_pick_sync_folder_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("audio_refresh_sync_btn").assertIsDisplayed()
  }
}
