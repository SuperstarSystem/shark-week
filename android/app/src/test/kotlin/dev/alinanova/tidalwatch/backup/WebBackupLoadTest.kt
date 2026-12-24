package dev.alinanova.tidalwatch.backup

import android.util.Log
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.data.settingsFile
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
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import org.robolectric.shadows.ShadowLog

/** Made up, and put together here so that it looks like no real key to a secret scanner. */
private val WEB_KEY = listOf("made", "up", "web", "key", "7c1e90").joinToString("-")

/** The file that the web app's own code made, with made-up data: see android/tools/golden. */
private fun webFile(): JSONObject {
  val resource = checkNotNull(object {}.javaClass.getResource("/golden/backup-v1.json"))
  return JSONObject(resource.readText()).getJSONObject("backup")
}

/** [webFile] with a key where the web app keeps it, in its settings. */
private fun webFileWithKey(): String {
  val file = webFile()
  val settings = file.getJSONObject("settings")
  check(settings.has("apiKey"))
  settings.put("apiKey", WEB_KEY)
  return file.toString()
}

private fun day(text: String) = LocalDate.parse(text)

private fun logged(
    date: String,
    flow: FlowLevel?,
    symptoms: List<String> = emptyList(),
    note: String = "",
) = DayLog(day(date), flow, symptoms, note)

private val WEB_HISTORY =
    History(
        sharkWeeks =
            listOf(
                SharkWeek(day("2025-02-01"), day("2025-02-06")),
                SharkWeek(day("2025-03-03"), day("2025-03-08")),
                SharkWeek(day("2025-03-30"), day("2025-04-03")),
                SharkWeek(day("2025-04-28"), null),
            ),
        logs =
            listOf(
                    logged("2025-03-28", null, listOf("cramps", "low mood")),
                    logged("2025-03-29", null, note = "said \"not today\"; stayed in 🌊"),
                    logged(
                        "2025-03-30",
                        FlowLevel.MEDIUM,
                        listOf("cramps"),
                        "first line\nsecond line",
                    ),
                    logged("2025-03-31", FlowLevel.HEAVY),
                    logged("2025-04-01", FlowLevel.LIGHT, listOf("tiredness", "headache")),
                    logged("2025-04-02", FlowLevel.SPOTTING),
                    logged("2025-04-03", FlowLevel.NONE, listOf("bloating")),
                )
                .associateBy { it.date },
        notStart = setOf(day("2025-02-14"), day("2025-02-15")),
    )

private val WEB_SETTINGS =
    Settings(
        headsUpDays = 5,
        remindersOn = true,
        lastNotified = day("2025-04-28"),
        checkin = CheckinMode.MORE,
        gear = listOf("binder", "tape"),
        customGear = listOf("heat pack"),
        customSymptoms = listOf("nausea"),
        tipsModel = "claude-haiku-5-5",
        includeNotes = true,
        tipsOnOpen = true,
        theme = ThemeName.OCEAN,
        tide = false,
    )

/** The web app's backup file, from the picked document to the stores. */
@RunWith(RobolectricTestRunner::class)
class WebBackupLoadTest {
  @get:Rule val work = TestWorkManager()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val container =
      AppContainer(
          app,
          SoftwareSecretKeys(),
          HandClient(),
          modelsClient = HandModelsClient(),
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
      )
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

  private suspend fun load(text: String): Pair<BackupLooked.Holds, BackupLoaded> {
    val looked = container.lookAtBackup(provider.put("web.json", text)) as BackupLooked.Holds
    return looked to container.loadBackup(looked)
  }

  private suspend fun assertLoaded() {
    assertEquals(WEB_HISTORY, container.logs.history.first())
    assertEquals(WEB_SETTINGS, container.settings.settings.first())
  }

  @Test
  fun `the web app's file loads`() = runBlocking {
    val (looked, result) = load(webFile().toString())

    assertEquals(BackupLoaded.EVERYTHING, result)
    assertTrue(looked.notes.isEmpty())
    assertEquals(null, looked.savedOn)
    assertLoaded()
  }

  @Test
  fun `a key in the file reaches no store, log or text`() = runBlocking {
    val logged = ByteArrayOutputStream()
    ShadowLog.stream = PrintStream(logged, true)
    Log.i("Test", "a line of the test's own")
    val file = webFileWithKey()
    assertTrue(WEB_KEY in file)

    val (looked, result) = load(file)
    // Cut short, it is no backup, and what failed to read it must not quote it.
    val broken = container.lookAtBackup(provider.put("cut.json", file.dropLast(2)))
    val saved = provider.put("saved.json")
    assertTrue(container.saveBackup(saved))

    assertEquals(BackupLoaded.EVERYTHING, result)
    assertEquals(BackupLooked.NotABackup, broken)
    assertLoaded()
    assertFalse(container.hasKey.first())
    assertFalse(WEB_KEY in provider.textOf(saved))
    for (said in listOf(looked, looked.data, looked.data.settings, looked.notes, broken, result)) {
      assertFalse(WEB_KEY in said.toString())
    }
    assertNoFileHolds(WEB_KEY)
    val lines = logged.toString()
    assertTrue("a line of the test's own" in lines)
    assertFalse(WEB_KEY in lines)
  }

  /** Every file of the app, byte for byte, in the ways a string is usually written. */
  private fun assertNoFileHolds(text: String) {
    // The picked files themselves are the user's, and outside the app.
    val files =
        app.dataDir.walk().filter { it.isFile && it.parentFile?.name != "fake-documents" }.toList()
    assertTrue(settingsFile(app) in files)
    assertTrue(files.any { it.parentFile?.name == "databases" })
    for (file in files) {
      val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
      for (form in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)) {
        assertFalse(file.path, text.toByteArray(form).toString(Charsets.ISO_8859_1) in bytes)
      }
    }
  }
}
