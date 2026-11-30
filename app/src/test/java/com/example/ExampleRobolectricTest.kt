package com.example

import android.content.Context
import androidx.activity.compose.setContent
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

  @Test
  fun `square bracket visual notes are excluded from all spoken and downloaded scripts`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ttsHelper = com.example.tts.TtsHelper(context)
    val q =
      McqQuestion(
        id = 201L,
        path = listOf("Bangla"),
        subject = "Bangla",
        topic = "General",
        question = "বাংলাদেশের রাজধানী কোনটি? [৩৮তম বিসিএস]",
        options = listOf("চট্টগ্রাম [বন্দর]", "ঢাকা [সঠিক নোট]", "সিলেট", "রাজশাহী"),
        answerIndex = 1,
        explanation = "ঢাকা রাজধানী। [তথ্য: সাধারণ জ্ঞান]",
      )

    val mcqQ = ttsHelper.buildQuestionAiScript(q)
    val mcqFeedback = ttsHelper.buildFeedbackSpeechText(true, q.options[1], q.explanation)
    val fcQ = ttsHelper.buildFlashcardQuestionScript(q)
    val fcA = ttsHelper.buildFlashcardAnswerScript(q)

    listOf(mcqQ, mcqFeedback, fcQ, fcA).forEach { script ->
      assertTrue(script.isNotBlank())
      org.junit.Assert.assertFalse("Bracket note leaked into script: $script", script.contains("["))
      org.junit.Assert.assertFalse("Bracket note leaked into script: $script", script.contains("বিসিএস"))
      org.junit.Assert.assertFalse("Bracket note leaked into script: $script", script.contains("বন্দর"))
      org.junit.Assert.assertFalse("Bracket note leaked into script: $script", script.contains("সঠিক নোট"))
      org.junit.Assert.assertFalse("Bracket note leaked into script: $script", script.contains("সাধারণ জ্ঞান"))
    }
    assertTrue(fcQ.contains("বাংলাদেশের রাজধানী কোনটি?"))
    org.junit.Assert.assertFalse(fcQ.contains("চট্টগ্রাম"))
    assertTrue(fcA.contains("ঢাকা"))
    assertTrue(fcA.contains("ঢাকা রাজধানী"))

    ttsHelper.shutdown()
  }

  @Test
  fun `batch downloader and audio sync support flashcard clips and all 5 clips scope`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()

      val q =
        McqQuestion(
          id = 202L,
          path = listOf("History"),
          subject = "History",
          topic = "War",
          question = "বাংলাদেশ স্বাধীন হয় কবে? [নোট: ১৯৭১]",
          options = listOf("১৯৫২", "১৯৭১ [বিজয়]", "১৯৬৯", "১৯৭০"),
          answerIndex = 1,
          explanation = "১৬ ডিসেম্বর ১৯৭১। [বই]",
        )

      val extBase =
        context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
          ?: java.io.File(context.filesDir, "Downloads")
      val oldFolder = java.io.File(extBase, "MCQ_Trainer_Audio/History").apply { mkdirs() }
      oldFolder.listFiles()?.forEach { it.delete() }

      val fcQName =
        com.example.audio.DownloadsAudioExporter.buildClipFileName(
          0,
          q.question,
          "mp3",
          "4_ফ্ল্যাশ_প্রশ্ন",
        )
      val fcAName =
        com.example.audio.DownloadsAudioExporter.buildClipFileName(
          0,
          q.question,
          "mp3",
          "5_ফ্ল্যাশ_উত্তর",
        )
      listOf(fcQName, fcAName).forEach { name ->
        java.io.File(oldFolder, name).writeBytes(ByteArray(128) { 7 })
      }

      val syncManager = com.example.audio.AudioFolderSyncManager(context, engine, ttsHelper)
      val syncResult =
        syncManager.syncAudioFolders(
          questions = listOf(q),
          externalTarget = null,
          persistedAudioFolderUri = "",
        )
      assertEquals(2, syncResult.matchedCount)
      assertEquals(2, syncResult.newlyImportedCount)

      val fcCounts =
        syncManager.computeFlashcardSyncedCounts(listOf(q), engine.cachedTextHashes.value)
      assertEquals(2, fcCounts[q.id])

      val cm =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
      val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
      org.robolectric.Shadows.shadowOf(caps)
        .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
      org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

      val downloader = com.example.audio.BatchAudioDownloader(context, ttsHelper)
      val target =
        com.example.audio.BatchAudioTarget(
          title = "History",
          pathSegments = listOf("History"),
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
        contentScope = com.example.audio.BatchAudioScope.FLASHCARD_ONLY,
      )

      val state = downloader.state.value
      assertTrue(state.isFinished)
      assertEquals(2, state.totalCount)
      assertEquals(2, state.cachedReusedCount)
      assertEquals(0, state.failedCount)

      oldFolder.deleteRecursively()
      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `audio screen exposes mcq and flashcard content scope selector`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_audio").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("audio_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("batch_scope_flashcard_only"))
    composeRule.onNodeWithTag("batch_scope_all_mcq_and_flashcard").assertIsDisplayed()
    composeRule.onNodeWithTag("batch_scope_flashcard_only").assertIsDisplayed().performClick()
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("batch_scope_mcq_only"))
    composeRule.onNodeWithTag("batch_scope_mcq_only").assertIsDisplayed()
  }

  @Test
  fun `memorize deck displays square brackets visually and shows auto read controls`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_import").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("paste_folder_input").performScrollTo().performTextReplacement("MemorizeTest")
    composeRule
      .onNodeWithTag("paste_json_input")
      .performScrollTo()
      .performTextReplacement(
        "[{\"question\":\"পদ্মা সেতুর দৈর্ঘ্য কত? [বিসিএস ৪৪তম]\",\"options\":[\"৬.১৫ কিমি [সঠিক]\",\"৫.৫ কিমি\",\"৭.০ কিমি\",\"৪.৮ কিমি\"],\"answer\":0,\"explanation\":\"মূল সেতু ৬.১৫ কিমি [তথ্যসূত্র]\"}]"
      )
    composeRule.onNodeWithTag("save_pasted_json_btn").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("paste_feedback_text").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("nav_library").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("library_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("library_lazy_column").performScrollToNode(hasTestTag("tile_memorize"))
    composeRule.onNodeWithTag("tile_memorize").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("deck_all_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("deck_all_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("memorize_autoread_btn").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithText("পদ্মা সেতুর দৈর্ঘ্য কত? [বিসিএস ৪৪তম]").assertIsDisplayed()
    composeRule.onNodeWithTag("memorize_tts_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("memorize_autoread_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("memorize_wait_chip_5").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("memorize_autoread_btn").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("memorize_autoread_status").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("memorize_autoread_status").assertIsDisplayed()
    composeRule.onNodeWithTag("memorize_autoread_btn").performClick()
    composeRule.waitForIdle()

    // Cleanly exit and discard the test memorize session so AppDatabase does not auto-restore it in later tests
    composeRule.onNodeWithTag("deck_back_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("discard_session_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("discard_session_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("library_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun `public google drive folder imports nested json and syncs audio without api key`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = com.example.data.local.AppDatabase.getInstance(context)
      val prefs = com.example.data.local.PreferencesManager(context)
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()

      val driveRootHtml =
        """
        <html><head><title>Drive_Root - Google Drive</title></head><body>
          <div class="flip-entry">
            <a href="https://drive.google.com/drive/folders/1DriveSubFolder987654321">
              <div class="flip-entry-title">Geography</div>
            </a>
          </div>
        </body></html>
        """.trimIndent()
      val driveSubHtml =
        """
        <html><head><title>Geography - Google Drive</title></head><body>
          <div class="flip-entry">
            <a href="https://drive.google.com/file/d/1DriveJsonFile987654321/view">
              <div class="flip-entry-title">Rivers.json</div>
            </a>
          </div>
          <div class="flip-entry">
            <a href="https://drive.google.com/file/d/1DriveAudioMp3987654321/view">
              <div class="flip-entry-title">001_4_ফ্ল্যাশ_প্রশ্ন_পদ্মা_নদীর_দৈর্ঘ্য.mp3</div>
            </a>
          </div>
        </body></html>
        """.trimIndent()

      val jsonPayload =
        """[{"question":"পদ্মা নদীর দৈর্ঘ্য কত?","options":["১২০ কিমি","২২০ কিমি","৩১০ কিমি","৪০০ কিমি"],"answer":0}]"""

      val fakeTransport =
        object : com.example.drive.DriveHttpTransport {
          override fun fetchText(url: String): com.example.drive.DriveTextResponse =
            when {
              url.contains("1DriveRootFolder987654321") ->
                com.example.drive.DriveTextResponse(200, "text/html", url, driveRootHtml)
              url.contains("1DriveSubFolder987654321") ->
                com.example.drive.DriveTextResponse(200, "text/html", url, driveSubHtml)
              url.contains("1DriveJsonFile987654321") ->
                com.example.drive.DriveTextResponse(200, "application/json", url, jsonPayload)
              else ->
                com.example.drive.DriveTextResponse(404, "text/html", url, "Not Found")
            }

          override fun openStream(url: String): com.example.drive.DriveStreamResponse =
            if (url.contains("1DriveAudioMp3987654321")) {
              com.example.drive.DriveStreamResponse(
                statusCode = 200,
                contentType = "audio/mpeg",
                finalUrl = url,
                stream = java.io.ByteArrayInputStream(ByteArray(256) { 5 }),
              )
            } else {
              com.example.drive.DriveStreamResponse(
                statusCode = 404,
                contentType = "text/html",
                finalUrl = url,
                stream = java.io.ByteArrayInputStream(ByteArray(0)),
              )
            }
        }

      val driveClient = com.example.drive.PublicDriveFolderClient(fakeTransport)
      val repo = com.example.data.repository.McqRepository(context, db.mcqDao(), prefs, driveClient)
      val (label, importRes) =
        repo.importFromPublicDriveFolder("https://drive.google.com/drive/folders/1DriveRootFolder987654321?usp=drive_link")
      assertEquals("Drive_Root", label)
      assertEquals(1, importRes.filesImported)
      assertEquals(1, importRes.questionsAddedOrUpdated)

      val imported = db.mcqDao().getQuestionsByExactPath("Drive_Root/Geography/Rivers")
      assertEquals(1, imported.size)
      val importedQuestion = com.example.data.local.RoomJsonMapper.toDomain(imported.first())

      val syncManager =
        com.example.audio.AudioFolderSyncManager(context, engine, ttsHelper, driveClient)
      val syncRes =
        syncManager.syncAudioFolders(
          questions = listOf(importedQuestion),
          externalTarget = null,
          persistedAudioFolderUri = "",
          persistedDriveAudioUrl = "https://drive.google.com/drive/folders/1DriveRootFolder987654321?usp=drive_link",
        )
      assertTrue(syncRes.driveLinked)
      assertEquals("Drive_Root", syncRes.driveFolderLabel)
      assertEquals(1, syncRes.matchedCount)
      assertEquals(1, syncRes.newlyImportedCount)

      db.mcqDao().deleteByPathPrefix("Drive_Root", "Drive_Root/%")
      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `import and audio screens show online library and drive options while library tab stays clean`() {
    composeRule.waitForIdle()
    assertTrue(composeRule.onAllNodesWithTag("online_library_card").fetchSemanticsNodes().isEmpty())
    assertTrue(composeRule.onAllNodesWithTag("online_download_btn").fetchSemanticsNodes().isEmpty())
    assertTrue(composeRule.onAllNodesWithTag("online_sync_btn").fetchSemanticsNodes().isEmpty())

    composeRule.onNodeWithTag("nav_import").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("import_folder_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("import_drive_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("import_online_download_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("import_online_sync_btn").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("nav_audio").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("audio_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("audio_pick_sync_folder_btn"))
    composeRule.onNodeWithTag("audio_pick_sync_folder_btn").assertIsDisplayed()

    composeRule
      .onNodeWithTag("audio_lazy_column")
      .performScrollToNode(hasTestTag("audio_drive_sync_card"))
    composeRule.onNodeWithTag("audio_drive_sync_card").assertIsDisplayed()
    composeRule.onNodeWithTag("audio_drive_download_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("audio_drive_sync_btn").assertIsDisplayed()
  }

  @Test
  fun `connected drive library downloads initially and incrementally syncs only newly added files`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = com.example.data.local.AppDatabase.getInstance(context)
      val prefs = com.example.data.local.PreferencesManager(context)
      prefs.setSyncedDriveJsonFileIds(emptySet())
      prefs.setOnlineLibraryEnabled(false)
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()

      var includeSecondBatch = false
      val requestedJsonIds = mutableListOf<String>()
      val requestedAudioIds = mutableListOf<String>()

      val fakeTransport =
        object : com.example.drive.DriveHttpTransport {
          override fun fetchText(url: String): com.example.drive.DriveTextResponse =
            when {
              url.contains(com.example.drive.PublicDriveFolderClient.DEFAULT_PUBLIC_DRIVE_FOLDER_ID) ->
                com.example.drive.DriveTextResponse(
                  200,
                  "text/html",
                  url,
                  """
                  <html><head><title>Online_Library - Google Drive</title></head><body>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/drive/folders/1SubHistoryFolder12345">
                        <div class="flip-entry-title">History</div>
                      </a>
                    </div>
                  </body></html>
                  """.trimIndent(),
                )
              url.contains("1SubHistoryFolder12345") -> {
                val extraEntries =
                  if (includeSecondBatch) {
                    """
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1JsonMedievalFile12345/view">
                        <div class="flip-entry-title">Medieval.json</div>
                      </a>
                    </div>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1AudioMedievalMp312345/view">
                        <div class="flip-entry-title">001_1_প্রশ্ন_সুলতানি_আমল_কবে_শুরু.mp3</div>
                      </a>
                    </div>
                    """.trimIndent()
                  } else ""
                com.example.drive.DriveTextResponse(
                  200,
                  "text/html",
                  url,
                  """
                  <html><head><title>History - Google Drive</title></head><body>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1JsonAncientFile12345/view">
                        <div class="flip-entry-title">Ancient.json</div>
                      </a>
                    </div>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1AudioAncientMp312345/view">
                        <div class="flip-entry-title">001_1_প্রশ্ন_প্রাচীন_বাংলার_জনপদ_কোনটি.mp3</div>
                      </a>
                    </div>
                    $extraEntries
                  </body></html>
                  """.trimIndent(),
                )
              }
              url.contains("1JsonAncientFile12345") -> {
                requestedJsonIds += "1JsonAncientFile12345"
                com.example.drive.DriveTextResponse(
                  200,
                  "application/json",
                  url,
                  """[{"question":"প্রাচীন বাংলার জনপদ কোনটি?","options":["পুণ্ড্র","ঢাকা","খুলনা","সিলেট"],"answer":0}]""",
                )
              }
              url.contains("1JsonMedievalFile12345") -> {
                requestedJsonIds += "1JsonMedievalFile12345"
                com.example.drive.DriveTextResponse(
                  200,
                  "application/json",
                  url,
                  """[{"question":"সুলতানি আমল কবে শুরু হয়?","options":["১২০৪","১৩৩৮","১৫২৬","১৭৫৭"],"answer":1}]""",
                )
              }
              else -> com.example.drive.DriveTextResponse(404, "text/html", url, "Not Found")
            }

          override fun openStream(url: String): com.example.drive.DriveStreamResponse =
            when {
              url.contains("1AudioAncientMp312345") -> {
                requestedAudioIds += "1AudioAncientMp312345"
                com.example.drive.DriveStreamResponse(
                  200,
                  "audio/mpeg",
                  url,
                  java.io.ByteArrayInputStream(ByteArray(256) { 2 }),
                )
              }
              url.contains("1AudioMedievalMp312345") -> {
                requestedAudioIds += "1AudioMedievalMp312345"
                com.example.drive.DriveStreamResponse(
                  200,
                  "audio/mpeg",
                  url,
                  java.io.ByteArrayInputStream(ByteArray(256) { 7 }),
                )
              }
              else ->
                com.example.drive.DriveStreamResponse(
                  404,
                  "text/html",
                  url,
                  java.io.ByteArrayInputStream(ByteArray(0)),
                )
            }
        }

      val driveClient = com.example.drive.PublicDriveFolderClient(fakeTransport)
      val repo = com.example.data.repository.McqRepository(context, db.mcqDao(), prefs, driveClient)
      val syncManager =
        com.example.audio.AudioFolderSyncManager(context, engine, ttsHelper, driveClient)

      // Phase 1: Initial one-tap download
      val outcome1 =
        repo.syncPublicDriveLibrary(
          urlOrId = com.example.drive.PublicDriveFolderClient.DEFAULT_PUBLIC_DRIVE_URL,
          onlyNewFiles = false,
        )
      assertEquals(1, outcome1.newJsonFilesDownloaded)
      assertEquals(1, outcome1.importResult.questionsAddedOrUpdated)

      val qs1 = db.mcqDao().getQuestionsByExactPath("Online_Library/History/Ancient").map {
        com.example.data.local.RoomJsonMapper.toDomain(it)
      }
      val audio1 =
        syncManager.syncAudioFolders(
          questions = qs1,
          externalTarget = null,
          persistedAudioFolderUri = "",
          preWalkedDriveResult = outcome1.walkResult,
        )
      assertEquals(1, audio1.newlyImportedCount)
      assertEquals(listOf("1JsonAncientFile12345"), requestedJsonIds)
      assertEquals(listOf("1AudioAncientMp312345"), requestedAudioIds)

      // Phase 2: New JSON + Audio added on Drive; Synchronize downloads ONLY the new files
      includeSecondBatch = true
      requestedJsonIds.clear()
      requestedAudioIds.clear()

      val outcome2 =
        repo.syncPublicDriveLibrary(
          urlOrId = com.example.drive.PublicDriveFolderClient.DEFAULT_PUBLIC_DRIVE_URL,
          onlyNewFiles = true,
        )
      assertEquals(2, outcome2.totalJsonFilesInDrive)
      assertEquals(1, outcome2.newJsonFilesDownloaded)
      assertEquals(1, outcome2.importResult.questionsAddedOrUpdated)
      assertEquals(listOf("1JsonMedievalFile12345"), requestedJsonIds)

      val allQs2 =
        (db.mcqDao().getQuestionsByExactPath("Online_Library/History/Ancient") +
          db.mcqDao().getQuestionsByExactPath("Online_Library/History/Medieval")).map {
          com.example.data.local.RoomJsonMapper.toDomain(it)
        }
      val audio2 =
        syncManager.syncAudioFolders(
          questions = allQs2,
          externalTarget = null,
          persistedAudioFolderUri = "",
          preWalkedDriveResult = outcome2.walkResult,
        )
      assertEquals(1, audio2.newlyImportedCount)
      assertEquals(listOf("1AudioMedievalMp312345"), requestedAudioIds)

      // Phase 3: Synchronize again when nothing new was added -> 0 downloads
      requestedJsonIds.clear()
      requestedAudioIds.clear()
      val outcome3 =
        repo.syncPublicDriveLibrary(
          urlOrId = com.example.drive.PublicDriveFolderClient.DEFAULT_PUBLIC_DRIVE_URL,
          onlyNewFiles = true,
        )
      val audio3 =
        syncManager.syncAudioFolders(
          questions = allQs2,
          externalTarget = null,
          persistedAudioFolderUri = "",
          preWalkedDriveResult = outcome3.walkResult,
        )
      assertEquals(0, outcome3.newJsonFilesDownloaded)
      assertEquals(0, audio3.newlyImportedCount)
      assertTrue(requestedJsonIds.isEmpty())
      assertTrue(requestedAudioIds.isEmpty())

      db.mcqDao().deleteByPathPrefix("Online_Library", "Online_Library/%")
      prefs.setSyncedDriveJsonFileIds(emptySet())
      prefs.setOnlineLibraryEnabled(false)
      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `shared phrases and repeated answers download only once across all questions and sync cleanly`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()

      val q1 =
        McqQuestion(
          id = 501L,
          path = listOf("SharedTest"),
          subject = "GK",
          topic = "Bangladesh",
          question = "বাংলাদেশের রাজধানী কোনটি? [প্রশ্ন ১]",
          options = listOf("চট্টগ্রাম", "ঢাকা", "খুলনা", "সিলেট"),
          answerIndex = 1,
          explanation = "ঐতিহাসিক শহর।",
        )
      val q2 =
        McqQuestion(
          id = 502L,
          path = listOf("SharedTest"),
          subject = "GK",
          topic = "Bangladesh",
          question = "বুড়িগঙ্গা নদীর তীরে কোন শহর অবস্থিত? [প্রশ্ন ২]",
          options = listOf("রাজশাহী", "ঢাকা", "বরিশাল", "রংপুর"),
          answerIndex = 1,
          explanation = "ঐতিহাসিক শহর।",
        )
      val q3 =
        McqQuestion(
          id = 503L,
          path = listOf("SharedTest"),
          subject = "GK",
          topic = "Bangladesh",
          question = "বাংলাদেশের জাতীয় ফুল কোনটি?",
          options = listOf("গোলাপ", "শাপলা", "বেলি", "জবা"),
          answerIndex = 1,
          explanation = "",
        )

      // Verify modular decomposition excludes bracket notes and extracts canonical shared phrases
      assertEquals(
        listOf(com.example.tts.TtsHelper.SHARED_CORRECT_PHRASE, "ঐতিহাসিক শহর।"),
        ttsHelper.buildFeedbackClipSegments(true, q1.options[1], q1.explanation),
      )
      assertEquals(
        listOf(com.example.tts.TtsHelper.SHARED_WRONG_PREFIX_PHRASE, "ঢাকা", "ঐতিহাসিক শহর।"),
        ttsHelper.buildFeedbackClipSegments(false, q1.options[1], q1.explanation),
      )
      assertEquals(
        listOf("ঢাকা", "ঐতিহাসিক শহর।"),
        ttsHelper.buildFlashcardAnswerClipSegments(q1),
      )
      assertEquals(
        listOf("শাপলা"),
        ttsHelper.buildFlashcardAnswerClipSegments(q3),
      )

      // Pre-populate unique modular + shared clips ONLY ONCE:
      // 1 x shared_correct + 1 x shared_wrong_prefix + 3 x 1_প্রশ্ন + 3 x 4_ফ্ল্যাশ_প্রশ্ন
      // + 2 x unique answers ("ঢাকা", "শাপলা") + 1 x unique explanation ("ঐতিহাসিক শহর।") = 11 total
      // (vs 15 un-deduplicated legacy clips across 3 questions * 5!)
      val uniqueScripts =
        listOf(
          com.example.tts.TtsHelper.SHARED_CORRECT_PHRASE,
          com.example.tts.TtsHelper.SHARED_WRONG_PREFIX_PHRASE,
          ttsHelper.buildQuestionAiScript(q1),
          ttsHelper.buildQuestionAiScript(q2),
          ttsHelper.buildQuestionAiScript(q3),
          ttsHelper.buildFlashcardQuestionScript(q1),
          ttsHelper.buildFlashcardQuestionScript(q2),
          ttsHelper.buildFlashcardQuestionScript(q3),
          ttsHelper.buildCleanOptionScript("ঢাকা"),
          ttsHelper.buildCleanOptionScript("শাপলা"),
          ttsHelper.buildCleanExplanationScript("ঐতিহাসিক শহর।"),
        )
      val voiceDir = java.io.File(context.filesDir, "voice_audio").apply { mkdirs() }
      uniqueScripts.forEach { script ->
        val hash = engine.computeTextHash(script)
        java.io.File(voiceDir, "${hash}_el_exavitqu4v_elevenv3.mp3").writeBytes(ByteArray(128) { 3 })
      }
      engine.refreshCacheStats()

      val cm =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
      val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
      org.robolectric.Shadows.shadowOf(caps)
        .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
      org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

      val downloader = com.example.audio.BatchAudioDownloader(context, ttsHelper)
      downloader.downloadBatch(
        target =
          com.example.audio.BatchAudioTarget(
            title = "SharedTest",
            pathSegments = listOf("SharedTest"),
            questions = listOf(q1, q2, q3),
          ),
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
        contentScope = com.example.audio.BatchAudioScope.ALL_MCQ_AND_FLASHCARD,
      )

      val state = downloader.state.value
      assertTrue(state.isFinished)
      assertEquals(11, state.totalCount)
      assertEquals(11, state.cachedReusedCount)
      assertEquals(0, state.elevenLabsGeneratedCount)
      assertEquals(0, state.failedCount)

      assertEquals(
        "_Shared_Phrases",
        com.example.audio.DownloadsAudioExporter.sanitizeName(
          com.example.audio.DownloadsAudioExporter.SHARED_PHRASES_FOLDER
        ),
      )

      // Clear app cache and test sync from external Downloads/_Shared_Phrases + SharedTest (filename fallback)
      engine.clearPersistentCache()
      assertEquals(0, engine.cachedStats.value.clipCount)

      val syncManager = com.example.audio.AudioFolderSyncManager(context, engine, ttsHelper)
      val extBase =
        context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
          ?: java.io.File(context.filesDir, "Downloads")
      val sharedDir = java.io.File(extBase, "MCQ_Trainer_Audio/_Shared_Phrases").apply { mkdirs() }
      val topicDir = java.io.File(extBase, "MCQ_Trainer_Audio/SharedTest").apply { mkdirs() }
      sharedDir.listFiles()?.forEach { it.delete() }
      topicDir.listFiles()?.forEach { it.delete() }

      java.io.File(
        sharedDir,
        com.example.audio.DownloadsAudioExporter.buildSharedClipFileName("shared_correct", "mp3"),
      ).writeBytes(ByteArray(128) { 4 })
      java.io.File(
        sharedDir,
        com.example.audio.DownloadsAudioExporter.buildSharedClipFileName("shared_wrong_prefix", "mp3"),
      ).writeBytes(ByteArray(128) { 4 })
      listOf(q1, q2, q3).forEachIndexed { idx, q ->
        java.io.File(
          topicDir,
          com.example.audio.DownloadsAudioExporter.buildClipFileName(idx, q.question, "mp3", "1_প্রশ্ন"),
        ).writeBytes(ByteArray(128) { 4 })
        java.io.File(
          topicDir,
          com.example.audio.DownloadsAudioExporter.buildClipFileName(idx, q.question, "mp3", "4_ফ্ল্যাশ_প্রশ্ন"),
        ).writeBytes(ByteArray(128) { 4 })
        java.io.File(
          topicDir,
          com.example.audio.DownloadsAudioExporter.buildClipFileName(idx, q.question, "mp3", "5_উত্তর"),
        ).writeBytes(ByteArray(128) { 4 })
        if (q.explanation.isNotBlank()) {
          java.io.File(
            topicDir,
            com.example.audio.DownloadsAudioExporter.buildClipFileName(idx, q.question, "mp3", "6_ব্যাখ্যা"),
          ).writeBytes(ByteArray(128) { 4 })
        }
      }
      val fallbackSyncRes =
        syncManager.syncAudioFolders(
          questions = listOf(q1, q2, q3),
          externalTarget = null,
          persistedAudioFolderUri = "",
        )
      assertEquals(13, fallbackSyncRes.matchedCount) // 2 shared + 3 q + 3 fcQ + 3 opt + 2 exp files in folder
      assertEquals(11, fallbackSyncRes.newlyImportedCount) // deduplicated into 11 unique voice_audio hashes!

      val mcqCounts =
        syncManager.computeQuestionSyncedCounts(listOf(q1, q2, q3), engine.cachedTextHashes.value)
      val fcCounts =
        syncManager.computeFlashcardSyncedCounts(listOf(q1, q2, q3), engine.cachedTextHashes.value)
      assertEquals(3, mcqCounts[q1.id])
      assertEquals(3, mcqCounts[q2.id])
      assertEquals(3, mcqCounts[q3.id])
      assertEquals(2, fcCounts[q1.id])
      assertEquals(2, fcCounts[q2.id])
      assertEquals(2, fcCounts[q3.id])

      sharedDir.deleteRecursively()
      topicDir.deleteRecursively()
      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `startup preloader displays developer credit whatsapp number and progress bar`() {
    composeRule.activityRule.scenario.onActivity { activity ->
      activity.setContent {
        com.example.ui.theme.McqTrainerTheme {
          StartupPreloaderOverlay()
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("startup_preloader").assertIsDisplayed()
    composeRule.onNodeWithTag("preloader_progress").assertIsDisplayed()
    composeRule.onNodeWithText("Developed by Mehedi Hasan").assertIsDisplayed()
    composeRule.onNodeWithText("WhatsApp: 01987338962").assertIsDisplayed()
  }

  @Test
  fun `folders screen shows full long json file name without ellipsis`() {
    val longSubjectName =
      "বাংলাদেশ_বিষয়াবলি_মুক্তিযুদ্ধ_সংবিধান_ও_প্রশাসন_অধ্যায়_১_বিস্তারিত"
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_import").performClick()
    composeRule.waitForIdle()

    composeRule
      .onNodeWithTag("paste_folder_input")
      .performScrollTo()
      .performTextReplacement(longSubjectName)
    composeRule
      .onNodeWithTag("paste_json_input")
      .performScrollTo()
      .performTextReplacement(
        """[{"question":"প্রশ্ন ১?","options":["ক","খ","গ","ঘ"],"answer":0}]"""
      )
    composeRule.onNodeWithTag("save_pasted_json_btn").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("paste_feedback_text").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("nav_folders").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("folders_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule
      .onNodeWithTag("folders_lazy_column")
      .performScrollToNode(hasTestTag("folder_row_$longSubjectName"))
    composeRule.onNodeWithTag("folder_row_$longSubjectName").assertIsDisplayed()
    composeRule.onNodeWithText(longSubjectName).assertIsDisplayed()
  }

  @Test
  fun `import and audio online download cards display progress indicator while active`() {
    composeRule.activityRule.scenario.onActivity { activity ->
      activity.setContent {
        com.example.ui.theme.McqTrainerTheme {
          com.example.ui.screens.ImportScreen(
            isImporting = false,
            persistedSourceFolderUri = "",
            isSyncingSourceFolder = false,
            statusBanner = null,
            onBack = {},
            onPickFolder = {},
            onRefreshSourceFolder = {},
            onPickZip = {},
            onPickJsonFiles = {},
            onImportRawJson = { _, _, _ -> },
            onOpenAiHelper = {},
            onlineLibraryEnabled = true,
            isOnlineDownloading = true,
            isOnlineSyncing = false,
            onlineProgressCompleted = 2,
            onlineProgressTotal = 5,
            onlineProgressLabel = "প্রশ্ন ফাইল (2/5): History.json",
            onlineStatusMessage = "অনলাইন থেকে ডাউনলোড শুরু হয়েছে…",
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("import_online_progress").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("import_online_progress_text").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("প্রশ্ন ফাইল (2/5): History.json").assertIsDisplayed()
  }

  @Test
  fun `drive json and audio sync emit incremental progress updates`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = com.example.data.local.AppDatabase.getInstance(context)
      val prefs = com.example.data.local.PreferencesManager(context)
      prefs.setSyncedDriveJsonFileIds(emptySet())
      val ttsHelper = com.example.tts.TtsHelper(context)
      val engine = ttsHelper.aiVoiceEngine
      engine.clearPersistentCache()

      val transport =
        object : com.example.drive.DriveHttpTransport {
          override fun fetchText(url: String): com.example.drive.DriveTextResponse =
            when {
              url.contains("1ProgressDriveFolder999") ->
                com.example.drive.DriveTextResponse(
                  200,
                  "text/html",
                  url,
                  """
                  <html><head><title>ProgressTest - Google Drive</title></head><body>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1ProgJsonA/view">
                        <div class="flip-entry-title">PartA.json</div>
                      </a>
                    </div>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1ProgJsonB/view">
                        <div class="flip-entry-title">PartB.json</div>
                      </a>
                    </div>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1ProgAudioA/view">
                        <div class="flip-entry-title">001_1_প্রশ্ন_ক.mp3</div>
                      </a>
                    </div>
                  </body></html>
                  """.trimIndent(),
                )
              url.contains("1ProgJsonA") ->
                com.example.drive.DriveTextResponse(
                  200,
                  "application/json",
                  url,
                  """[{"question":"ক?","options":["১","২","৩","৪"],"answer":0}]""",
                )
              url.contains("1ProgJsonB") ->
                com.example.drive.DriveTextResponse(
                  200,
                  "application/json",
                  url,
                  """[{"question":"খ?","options":["১","২","৩","৪"],"answer":1}]""",
                )
              else -> com.example.drive.DriveTextResponse(404, "text/html", url, "Not Found")
            }

          override fun openStream(url: String): com.example.drive.DriveStreamResponse =
            if (url.contains("1ProgAudioA")) {
              com.example.drive.DriveStreamResponse(
                200,
                "audio/mpeg",
                url,
                java.io.ByteArrayInputStream(ByteArray(128) { 3 }),
              )
            } else {
              com.example.drive.DriveStreamResponse(
                404,
                "text/html",
                url,
                java.io.ByteArrayInputStream(ByteArray(0)),
              )
            }
        }

      val driveClient = com.example.drive.PublicDriveFolderClient(transport)
      val repo = com.example.data.repository.McqRepository(context, db.mcqDao(), prefs, driveClient)
      val syncManager =
        com.example.audio.AudioFolderSyncManager(context, engine, ttsHelper, driveClient)

      val jsonProgress = mutableListOf<Triple<Int, Int, String>>()
      val outcome =
        repo.syncPublicDriveLibrary(
          urlOrId = "https://drive.google.com/drive/folders/1ProgressDriveFolder999",
          onlyNewFiles = false,
          onProgress = { c, t, name -> jsonProgress += Triple(c, t, name) },
        )
      assertTrue(jsonProgress.any { it.first == 1 && it.second == 2 && it.third == "PartA.json" })
      assertTrue(jsonProgress.any { it.first == 2 && it.second == 2 && it.third == "PartB.json" })

      val qs = db.mcqDao().getQuestionsByExactPath("ProgressTest/PartA").map {
        com.example.data.local.RoomJsonMapper.toDomain(it)
      }
      val audioProgress = mutableListOf<Triple<Int, Int, String>>()
      val audioRes =
        syncManager.syncAudioFolders(
          questions = qs,
          externalTarget = null,
          persistedAudioFolderUri = "",
          preWalkedDriveResult = outcome.walkResult,
          onProgress = { c, t, name -> audioProgress += Triple(c, t, name) },
        )
      assertEquals(1, audioRes.newlyImportedCount)
      assertTrue(audioProgress.any { it.first == 1 && it.second == 1 })

      db.mcqDao().deleteByPathPrefix("ProgressTest", "ProgressTest/%")
      prefs.setSyncedDriveJsonFileIds(emptySet())
      prefs.setOnlineLibraryEnabled(false)
      engine.clearPersistentCache()
      ttsHelper.shutdown()
    }

  @Test
  fun `home library mcq trainer header displays developer credit and whatsapp number`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("header_developer_credit").assertIsDisplayed()
    composeRule.onNodeWithText("Developed by Mehedi Hasan · WhatsApp: 01987338962").assertIsDisplayed()
  }

  @Test
  fun `tapping online download without folder permission opens folder permission prompt`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_import").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("import_online_download_btn").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("download_folder_permission_dialog").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("download_folder_permission_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("ডাউনলোড ফোল্ডার পারমিশন").assertIsDisplayed()
    composeRule.onNodeWithTag("confirm_folder_permission_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("cancel_folder_permission_btn").performClick()
    composeRule.waitForIdle()
    assertTrue(
      composeRule.onAllNodesWithTag("download_folder_permission_dialog").fetchSemanticsNodes().isEmpty()
    )
  }

  @Test
  fun `drive scan progress reports subfolder visits and import card shows percentage progress`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = com.example.data.local.AppDatabase.getInstance(context)
      val prefs = com.example.data.local.PreferencesManager(context)
      prefs.setSyncedDriveJsonFileIds(emptySet())

      val transport =
        object : com.example.drive.DriveHttpTransport {
          override fun fetchText(url: String): com.example.drive.DriveTextResponse =
            when {
              url.contains("1ScanRootFolder123") ->
                com.example.drive.DriveTextResponse(
                  200,
                  "text/html",
                  url,
                  """
                  <html><head><title>ScanRoot - Google Drive</title></head><body>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/drive/folders/1ScanSubFolder456">
                        <div class="flip-entry-title">Science</div>
                      </a>
                    </div>
                  </body></html>
                  """.trimIndent(),
                )
              url.contains("1ScanSubFolder456") ->
                com.example.drive.DriveTextResponse(
                  200,
                  "text/html",
                  url,
                  """
                  <html><head><title>Science - Google Drive</title></head><body>
                    <div class="flip-entry">
                      <a href="https://drive.google.com/file/d/1ScanJson789/view">
                        <div class="flip-entry-title">Physics.json</div>
                      </a>
                    </div>
                  </body></html>
                  """.trimIndent(),
                )
              url.contains("1ScanJson789") ->
                com.example.drive.DriveTextResponse(
                  200,
                  "application/json",
                  url,
                  """[{"question":"বলের একক কী?","options":["নিউটন","জুল","ওয়াট","প্যাসকেল"],"answer":0}]""",
                )
              else -> com.example.drive.DriveTextResponse(404, "text/html", url, "Not Found")
            }

          override fun openStream(url: String): com.example.drive.DriveStreamResponse =
            com.example.drive.DriveStreamResponse(
              404,
              "text/html",
              url,
              java.io.ByteArrayInputStream(ByteArray(0)),
            )
        }

      val driveClient = com.example.drive.PublicDriveFolderClient(transport)
      val repo = com.example.data.repository.McqRepository(context, db.mcqDao(), prefs, driveClient)
      val scanEvents = mutableListOf<Triple<Int, Int, String>>()

      try {
        val outcome =
          repo.syncPublicDriveLibrary(
            urlOrId = "https://drive.google.com/drive/folders/1ScanRootFolder123",
            onlyNewFiles = false,
            onScanProgress = { visited, files, name -> scanEvents += Triple(visited, files, name) },
          )

        assertEquals(1, outcome.newJsonFilesDownloaded)
        assertTrue(scanEvents.any { it.third == "ScanRoot" })
        assertTrue(scanEvents.any { it.third == "Science" && it.second >= 1 })

        composeRule.activityRule.scenario.onActivity { activity ->
          activity.setContent {
            com.example.ui.theme.McqTrainerTheme {
              com.example.ui.screens.ImportScreen(
                isImporting = false,
                persistedSourceFolderUri = "",
                isSyncingSourceFolder = false,
                statusBanner = null,
                onBack = {},
                onPickFolder = {},
                onRefreshSourceFolder = {},
                onPickZip = {},
                onPickJsonFiles = {},
                onImportRawJson = { _, _, _ -> },
                onOpenAiHelper = {},
                onlineLibraryEnabled = true,
                isOnlineDownloading = true,
                isOnlineSyncing = false,
                onlineProgressCompleted = 2,
                onlineProgressTotal = 5,
                onlineProgressLabel = "প্রশ্ন ফাইল (2/5): Physics.json",
                onlineStatusMessage = "ডাউনলোড হচ্ছে…",
              )
            }
          }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("import_online_progress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("40% (2/5)").assertIsDisplayed()
      } finally {
        db.mcqDao().deleteByPathPrefix("ScanRoot", "ScanRoot/%")
        prefs.setSyncedDriveJsonFileIds(emptySet())
        prefs.setOnlineLibraryEnabled(false)
      }
    }
}
