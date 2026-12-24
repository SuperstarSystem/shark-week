package dev.alinanova.tidalwatch.words

import androidx.lifecycle.SavedStateHandle
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupRead
import dev.alinanova.tidalwatch.core.backup.readBackup
import dev.alinanova.tidalwatch.core.backup.writeBackup
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.predict.mostUsedSymptoms
import dev.alinanova.tidalwatch.core.predict.symptomHints
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.log.LogEvent
import dev.alinanova.tidalwatch.ui.log.LogSettings
import dev.alinanova.tidalwatch.ui.log.LogViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsEvent
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val FIRST: LocalDate = LocalDate.parse("2024-01-10")

/** What is stored does not change with the language. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class KeysAcrossLanguagesTest {
  private val app = RuntimeEnvironment.getApplication()
  private val logs = FakeLogRepository()
  private val settings = FakeSettingsRepository()

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun logModel() =
      LogViewModel(
          logs,
          LogSettings(settings) { builtInSymptom(app, it) },
          flowOf(FIRST.plusDays(90)),
          Writes(CoroutineScope(UnconfinedTestDispatcher())),
          Splashes(),
          SavedStateHandle(),
      )

  private fun settingsModel() =
      SettingsViewModel(
          settings,
          Writes(CoroutineScope(UnconfinedTestDispatcher())),
          { true },
          "1",
          SavedStateHandle(),
      ) {
        builtInGear(app, it)
      }

  @Test
  fun `a typed label stores the key, in English and in another language`() = runTest {
    val log = logModel()
    val more = settingsModel()

    log.onEvent(LogEvent.SymptomAdded(FIRST, "Back Pain"))
    more.onEvent(SettingsEvent.GearAdded(" Tape "))
    loadOtherLanguage()
    log.onEvent(LogEvent.SymptomAdded(FIRST, "ŻCramps"))
    more.onEvent(SettingsEvent.GearAdded("żbinder"))
    // The user's own, also when it is a label of the language before.
    log.onEvent(LogEvent.SymptomAdded(FIRST, "Low Mood"))

    val kept = settings.settings.first()
    assertEquals(listOf("back pain", "cramps", "Low Mood"), logs.symptomsOn(FIRST))
    assertEquals(listOf("Low Mood"), kept.customSymptoms)
    assertEquals(listOf("tape", "binder"), kept.gear)
    assertEquals(emptyList<String>(), kept.customGear)
  }

  @Test
  fun `a backup written in one language loads in another with the same counts`() = runTest {
    loadOtherLanguage()
    val log = logModel()
    val more = settingsModel()
    for (month in 0L..2L) {
      val start = FIRST.plusDays(28 * month)
      logs.addStart(start)
      log.onEvent(LogEvent.SymptomTapped(start.minusDays(2), "headache"))
      log.onEvent(LogEvent.SymptomAdded(start, "żnausea"))
    }
    log.onEvent(LogEvent.SymptomAdded(FIRST, "żsore knees"))
    more.onEvent(SettingsEvent.GearTapped("binder"))
    val history = logs.history.first()
    val chosen = settings.settings.first()
    val most = mostUsedSymptoms(history.logs, 3, DEFAULT_SYMPTOMS)
    val hints = symptomHints(history.starts, history.logs)

    val file = writeBackup(BackupData(history, chosen), FIRST)
    RuntimeEnvironment.setQualifiers("+en-rUS")
    val loaded = (readBackup(file) as BackupRead.Ok).data

    // The only "ż" in the file is in the user's own word.
    assertFalse(file.replace("żsore knees", "").contains("ż"))
    assertEquals(history, loaded.history)
    assertEquals(chosen.gear, loaded.settings.gear)
    assertEquals(chosen.customSymptoms, loaded.settings.customSymptoms)
    assertEquals(most, mostUsedSymptoms(loaded.history.logs, 3, DEFAULT_SYMPTOMS))
    assertEquals(hints, symptomHints(loaded.history.starts, loaded.history.logs))
    assertEquals(listOf("headache", "nausea", "żsore knees"), most)
    assertEquals(
        listOf("headache", "nausea", "żsore knees"),
        most.map { symptomLabel(app, it) },
    )
  }

  private suspend fun FakeLogRepository.symptomsOn(day: LocalDate) =
      history.first().logs[day]?.symptoms
}
