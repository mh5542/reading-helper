package com.example

import com.example.ai.AiVoicePersonas
import com.example.ai.ElevenLabsModels
import com.example.ai.ElevenLabsVoicePresets
import com.example.audio.BatchAudioTarget
import com.example.audio.DownloadsAudioExporter
import com.example.data.local.HumanVoiceProvider
import com.example.data.local.VoiceSettings
import com.example.data.model.McqQuestion
import com.example.data.model.QuestionJsonDto
import com.example.data.model.QuestionJsonNormalizer
import com.example.ui.theme.AppThemes
import com.example.ui.viewmodel.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun tenDistinctThemesConfigured() {
    assertEquals(10, AppThemes.all.size)
    assertEquals(10, AppThemes.all.map { it.id }.toSet().size)
    assertEquals(10, AppThemes.all.map { it.name }.toSet().size)
  }

  @Test
  fun jsonNormalizerHandlesBengaliEnglishAndNumericAnswers() {
    val bnDto =
      QuestionJsonDto(
        question = "বাংলাদেশের রাজধানী?",
        options = listOf("চট্টগ্রাম", "ঢাকা", "সিলেট", "রাজশাহী"),
        answer = "খ",
        explanation = "ঢাকা বাংলাদেশের রাজধানী",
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

    val invalidDto =
      QuestionJsonDto(
        question = "Invalid",
        options = listOf("Only one"),
        answer = 0,
      )
    assertNull(QuestionJsonNormalizer.toMcqQuestion(invalidDto))
  }

  @Test
  fun voiceSettingsDefaultsAndPersonasAreValid() {
    val defaults = VoiceSettings()
    assertTrue(defaults.useHumanAiVoice)
    assertEquals(HumanVoiceProvider.GEMINI, defaults.humanVoiceProvider)
    assertFalse(defaults.autoDownloadAudioInPractice)
    assertEquals("Kore", defaults.aiVoiceName)
    assertTrue(defaults.speechRate in 0.70f..1.30f)
    assertTrue(defaults.speechPitch in 0.85f..1.20f)
    assertEquals(21, defaults.geminiIntervalSeconds)
    assertTrue(defaults.autoRotateApiKey)
    assertTrue(defaults.apiKeys.isEmpty())
    assertTrue(defaults.elevenLabsApiKeys.isEmpty())
    assertTrue(defaults.autoRotateElevenLabsKey)
    assertEquals("EXAVITQu4vr4xnSDxMaL", defaults.elevenLabsVoiceId)
    assertEquals("eleven_v3", defaults.elevenLabsModelId)
    assertEquals(3, defaults.elevenLabsIntervalSeconds)
    assertEquals(5, AiVoicePersonas.all.size)
    assertTrue(AiVoicePersonas.all.any { it.id == defaults.aiVoiceName })
    assertEquals(6, ElevenLabsVoicePresets.all.size)
    assertEquals(6, ElevenLabsVoicePresets.all.map { it.id }.toSet().size)
    assertTrue(ElevenLabsVoicePresets.all.any { it.id == defaults.elevenLabsVoiceId })
    assertEquals(3, ElevenLabsModels.all.size)
    assertEquals(3, ElevenLabsModels.all.map { it.id }.toSet().size)
    assertTrue(ElevenLabsModels.all.any { it.id == defaults.elevenLabsModelId })
  }

  @Test
  fun batchModesAreStrictlyThreeAndApiKeyMaskingWorks() {
    val modes = com.example.audio.BatchVoiceMode.entries
    assertEquals(3, modes.size)
    assertEquals(
      listOf(
        com.example.audio.BatchVoiceMode.NATURAL_HD,
        com.example.audio.BatchVoiceMode.GEMINI_HUMAN_AI,
        com.example.audio.BatchVoiceMode.ELEVEN_LABS_AI,
      ),
      modes,
    )

    val entry =
      com.example.data.local.GeminiApiKeyEntry(
        id = "k1",
        label = "Key 1",
        key = "AIzaSyAbcdefgh1234567890WXYZ",
      )
    assertEquals("AIzaSy••••WXYZ", entry.maskedKey)
    val elEntry =
      com.example.data.local.GeminiApiKeyEntry(
        id = "el1",
        label = "EL Key 1",
        key = "sk_1234567890abcdefWXYZ",
      )
    assertEquals("sk_123••••WXYZ", elEntry.maskedKey)
    val settings =
      VoiceSettings(
        apiKeys = listOf(entry),
        activeApiKeyId = "k1",
        elevenLabsApiKeys = listOf(elEntry),
        activeElevenLabsKeyId = "el1",
      )
    assertEquals("k1", settings.activeApiKey?.id)
    assertEquals("el1", settings.activeElevenLabsKey?.id)
  }

  @Test
  fun audioFolderBrowserIsStrictlyHierarchicalNotFlattened() {
    val q1 =
      McqQuestion(
        id = 1L,
        path = listOf("BCS", "Bangla", "Grammar", "Sandhi"),
        subject = "Bangla",
        topic = "Sandhi",
        question = "Q1",
        options = listOf("A", "B", "C", "D"),
        answerIndex = 0,
      )
    val q2 =
      McqQuestion(
        id = 2L,
        path = listOf("BCS", "English", "Tense"),
        subject = "English",
        topic = "Tense",
        question = "Q2",
        options = listOf("A", "B", "C", "D"),
        answerIndex = 1,
      )
    val q3 =
      McqQuestion(
        id = 3L,
        path = listOf("Bank", "Math"),
        subject = "Math",
        topic = "Math",
        question = "Q3",
        options = listOf("A", "B", "C", "D"),
        answerIndex = 2,
      )

    val rootState = MainUiState(allQuestions = listOf(q1, q2, q3))
    // Root must show ONLY immediate depth-1 folders ("BCS", "Bank"), NOT nested children
    assertEquals(listOf("BCS", "Bank"), rootState.audioFolderChildren.map { it.name })
    assertEquals(3, rootState.effectiveAudioTarget?.questions?.size)

    val drilledState = rootState.copy(audioBrowserPath = listOf("BCS"))
    assertEquals(listOf("Bangla", "English"), drilledState.audioFolderChildren.map { it.name })
    assertEquals(2, drilledState.effectiveAudioTarget?.questions?.size)
    assertEquals("BCS", drilledState.effectiveAudioTarget?.title)

    val external =
      BatchAudioTarget(
        title = "CustomFile",
        pathSegments = listOf("CustomFile"),
        questions = listOf(q3),
        isExternalJsonFile = true,
      )
    val externalState = drilledState.copy(externalAudioTarget = external)
    assertEquals("CustomFile", externalState.effectiveAudioTarget?.title)
    assertEquals(1, externalState.effectiveAudioTarget?.questions?.size)
  }

  @Test
  fun downloadsAudioExporterBuildsCleanSubfolderAndClipNames() {
    assertEquals(
      "Downloads/MCQ_Trainer_Audio/Bangla_Grammar_Test/",
      DownloadsAudioExporter.displayLocation("Bangla: Grammar / Test"),
    )
    val clipName =
      DownloadsAudioExporter.buildClipFileName(
        indexZeroBased = 0,
        questionText = "বাংলাদেশের রাজধানী কোনটি?",
        extension = "wav",
      )
    assertTrue(clipName.startsWith("001_"))
    assertTrue(clipName.endsWith(".wav"))

    val correctClip =
      DownloadsAudioExporter.buildClipFileName(
        indexZeroBased = 0,
        questionText = "বাংলাদেশের রাজধানী কোনটি?",
        extension = "mp3",
        partLabel = "2_সঠিক",
      )
    assertTrue(correctClip.startsWith("001_2_সঠিক_"))
    assertTrue(correctClip.endsWith(".mp3"))
  }

  @Test
  fun audioManifestParserAndSyncedProgressHelpersWork() {
    val json =
      """
      {
        "version": 1,
        "clips": [
          {
            "fileName": "001_1_প্রশ্ন_বাংলাদেশের_রাজধানী.mp3",
            "textHash": "0123456789abcdef01234567",
            "cacheTag": "el_exavitqu4v_elevenv3",
            "ext": "mp3"
          }
        ]
      }
      """.trimIndent()
    val parsed = DownloadsAudioExporter.parseManifestJson(json)
    assertEquals(1, parsed.size)
    assertEquals("001_1_প্রশ্ন_বাংলাদেশের_রাজধানী.mp3", parsed[0].fileName)
    assertEquals("0123456789abcdef01234567", parsed[0].textHash)
    assertEquals("el_exavitqu4v_elevenv3", parsed[0].cacheTag)

    val q1 =
      McqQuestion(
        id = 11L,
        path = listOf("Bangla"),
        subject = "Bangla",
        topic = "General",
        question = "Q1",
        options = listOf("A", "B", "C", "D"),
        answerIndex = 0,
      )
    val q2 =
      McqQuestion(
        id = 12L,
        path = listOf("English"),
        subject = "English",
        topic = "Grammar",
        question = "Q2",
        options = listOf("A", "B", "C", "D"),
        answerIndex = 1,
      )
    val state =
      MainUiState(
        allQuestions = listOf(q1, q2),
        syncedClipsByQuestionId = mapOf(11L to 3, 12L to 1),
      )
    assertEquals(4 to 6, state.syncedClipProgressFor(listOf(q1, q2)))
    assertEquals(3 to 3, state.syncedClipProgressForChildFolder("Bangla"))
    assertEquals(1 to 3, state.syncedClipProgressForChildFolder("English"))
  }
}
