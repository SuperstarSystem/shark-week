package dev.alinanova.tidalwatch.backup

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.backup.BackupSummary
import dev.alinanova.tidalwatch.core.backup.MAX_BACKUP_BYTES
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.di.loadBackup
import dev.alinanova.tidalwatch.di.lookAtBackup
import dev.alinanova.tidalwatch.di.saveBackup
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import dev.alinanova.tidalwatch.tips.MARKER_KEY
import dev.alinanova.tidalwatch.tips.TIPS_FILE_NAME
import dev.alinanova.tidalwatch.tips.TipsAnswer
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.settings.FakePhone
import dev.alinanova.tidalwatch.ui.settings.RemindersState
import dev.alinanova.tidalwatch.ui.settings.RemindersViewModel
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private fun day(text: String) = LocalDate.parse(text)

/** One of every kind of thing that can be logged; all of it made up. */
private val EVERY_KIND =
    History(
        sharkWeeks =
            listOf(
                SharkWeek(day("2025-02-01"), day("2025-02-06")),
                SharkWeek(day("2025-03-01"), null),
            ),
        logs =
            (FlowLevel.entries.mapIndexed { index, flow ->
                  DayLog(day("2025-02-01").plusDays(index.toLong()), flow, emptyList(), "")
                } +
                    DayLog(day("2025-03-01"), null, listOf("tired", "cramps"), "") +
                    DayLog(day("2025-03-02"), null, emptyList(), "two\nlines 🌊 \"quoted\""))
                .associateBy { it.date },
        notStart = setOf(day("2025-02-14"), day("2025-02-15")),
    )

private val EVERY_SETTING =
    Settings(
        headsUpDays = 6,
        remindersOn = true,
        lastNotified = day("2025-02-26"),
        checkin = CheckinMode.MORE,
        lastCheckin = day("2025-02-20"),
        gear = listOf("cup", "heat pack"),
        customGear = listOf("heat pack"),
        customSymptoms = listOf("sleepy"),
        tipsModel = "claude-haiku-5-5",
        includeNotes = true,
        tipsOnOpen = true,
        theme = ThemeName.OCEAN,
        tide = false,
    )

/** Saving and loading over the real database and files. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupsTest {
  @get:Rule val work = TestWorkManager()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val context: Context = app
  private val client = HandClient()
  private val container =
      AppContainer(
          app,
          SoftwareSecretKeys(),
          client,
          modelsClient = HandModelsClient(),
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
      )
  private val tipsFile = File(context.noBackupFilesDir, TIPS_FILE_NAME)
  private lateinit var provider: FakeDocumentsProvider

  @Before
  fun install() {
    provider = FakeDocumentsProvider.install()
  }

  @After
  fun close() = runBlocking {
    container.close()
    app.container.close()
  }

  private suspend fun until(condition: suspend () -> Boolean) =
      withTimeout(10.seconds) {
        while (!condition()) {
          // The lock works on the main thread, which this test holds.
          shadowOf(Looper.getMainLooper()).idle()
          delay(10.milliseconds)
        }
      }

  private suspend fun fill(history: History = EVERY_KIND, settings: Settings = EVERY_SETTING) {
    container.logs.replaceAll(history)
    container.settings.replaceAll(settings)
  }

  private suspend fun history() = container.logs.history.first()

  private suspend fun settings() = container.settings.settings.first()

  private suspend fun saved(): BackupLooked.Holds {
    val document = provider.put("backup.json")
    assertTrue(container.saveBackup(document))
    return container.lookAtBackup(document) as BackupLooked.Holds
  }

  @Test
  fun `saved, deleted and loaded, everything is as it was`() = runBlocking {
    fill()
    val document = provider.put("backup.json")
    assertTrue(container.saveBackup(document))
    assertTrue(container.deleteEverything())

    val looked = container.lookAtBackup(document) as BackupLooked.Holds
    // Looking changed nothing.
    assertEquals(History(), history())
    assertEquals(BackupSummary(2, 7), looked.summary)
    assertEquals(container.today.first(), looked.savedOn)
    assertTrue(looked.notes.isEmpty())

    assertEquals(BackupLoaded.EVERYTHING, container.loadBackup(looked))

    assertEquals(EVERY_KIND, history())
    assertEquals(EVERY_SETTING, settings())
  }

  @Test
  fun `ten years with a long note every day are saved and loaded`() = runBlocking {
    val first = day("2015-01-01")
    val logs =
        (0L until 3653).map {
          DayLog(first.plusDays(it), FlowLevel.LIGHT, emptyList(), "a".repeat(1000))
        }
    val history = History(logs = logs.associateBy { it.date })
    fill(history)
    val document = provider.put("backup.json")
    assertTrue(container.saveBackup(document))
    assertTrue(provider.contentsOf(document).size < MAX_BACKUP_BYTES)
    container.logs.deleteEverything()

    val looked = container.lookAtBackup(document) as BackupLooked.Holds

    assertEquals(BackupLoaded.EVERYTHING, container.loadBackup(looked))
    assertEquals(history, history())
  }

  @Test
  fun `a file that is refused changes nothing`() = runBlocking {
    fill()
    val refused =
        mapOf(
            provider.put("other.json", """{"hello": 1}""") to BackupLooked.NotABackup,
            provider.put(
                "new.json",
                """{"format": "tidal-watch-backup", "version": 3}""",
            ) to BackupLooked.TooNew,
            provider.put("big.json", ByteArray(MAX_BACKUP_BYTES + 1)) to BackupLooked.TooBig,
        )

    for ((document, why) in refused) assertEquals(why, container.lookAtBackup(document))
    val unreadable = provider.put("locked.json", "{}")
    provider.refusesReads = true
    assertEquals(BackupLooked.Unreadable, container.lookAtBackup(unreadable))

    assertEquals(EVERY_KIND, history())
    assertEquals(EVERY_SETTING, settings())
  }

  @Test
  fun `the key and the day of the last automatic ask stay, the tips go`() = runBlocking {
    fill(settings = Settings(tipsOnOpen = true))
    val looked = saved()
    container.saveKey(MARKER_KEY)
    until { container.hasKey.first() }
    container.followTheFront(flowOf(Unit))
    until { client.asked.size == 1 }
    client.asked.single().answer.complete(TipsAnswer.Tips("Rest a little."))
    until { container.tipsState.first().run { tips.isNotEmpty() && !busy } }

    assertEquals(BackupLoaded.EVERYTHING, container.loadBackup(looked))

    assertTrue(container.hasKey.first())
    assertEquals("", container.tipsState.first().tips)
    val kept = tipsFile.readText()
    assertFalse(kept.contains("Rest a little."))
    assertTrue(kept, kept.contains(container.today.first().toString()))
  }

  @Test
  fun `the daily job follows the loaded settings`() = runBlocking {
    fill(settings = Settings(remindersOn = true))
    val on = saved()
    fill(settings = Settings())
    val off = saved()
    container.followTheFront(flowOf(Unit))
    until { container.opened.value }

    container.loadBackup(on)
    until { work.jobs().size == 1 }

    container.loadBackup(off)
    until { work.jobs().isEmpty() }
  }

  @Test
  fun `an older file does not wind back the days of the last reminders`() = runBlocking {
    fill()
    val older = saved()
    val newer =
        EVERY_SETTING.copy(lastNotified = day("2025-05-20"), lastCheckin = day("2025-05-21"))
    container.settings.replaceAll(newer)

    container.loadBackup(older)

    assertEquals(newer, settings())
  }

  @Test
  fun `with notifications not allowed, loaded reminders show off`() = runBlocking {
    fill()
    val looked = saved()
    fill(settings = Settings())
    Dispatchers.setMain(UnconfinedTestDispatcher())
    try {
      container.loadBackup(looked)
      val phone = FakePhone().apply { permission = false }
      val model =
          RemindersViewModel(
              container.settings,
              Writes(CoroutineScope(Dispatchers.Unconfined)),
              phone.allows,
              SavedStateHandle(),
          )

      val shown = withTimeout(10.seconds) { model.state.filterNotNull().first() }

      assertEquals(RemindersState(false, CheckinMode.OFF), shown)
      assertEquals(EVERY_SETTING, settings())
    } finally {
      Dispatchers.resetMain()
    }
  }
}
