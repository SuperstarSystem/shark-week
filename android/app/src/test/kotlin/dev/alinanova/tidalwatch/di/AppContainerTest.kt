package dev.alinanova.tidalwatch.di

import android.os.Looper
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.backup.BACKUP_PREFS_FILE_NAME
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.core.tips.tipsRequestText
import dev.alinanova.tidalwatch.data.DATABASE_NAME
import dev.alinanova.tidalwatch.data.settingsFile
import dev.alinanova.tidalwatch.keys.KEY_FILE_NAME
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import dev.alinanova.tidalwatch.tips.MARKER_KEY
import dev.alinanova.tidalwatch.tips.TIPS_FILE_NAME
import dev.alinanova.tidalwatch.tips.TipsAnswer
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.home.TipsCardViewModel
import dev.alinanova.tidalwatch.words.loadOtherLanguage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.PrintStream
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog

private val TODAY = LocalDate.parse("2024-03-20")

/** "Delete everything" over the real files. */
@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
  // The app schedules its job when it comes to the front, and takes it away on a delete.
  @get:Rule val work = TestWorkManager()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val secretKeys = SoftwareSecretKeys()
  private val client = HandClient()

  // Not the application's own, which opens nothing here: a test has no Android Keystore.
  private val container =
      AppContainer(
          app,
          secretKeys,
          client,
          modelsClient = HandModelsClient(),
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
      )
  private val marker = File(app.noBackupFilesDir, DELETION_MARKER_NAME)
  private val tipsFile = File(app.noBackupFilesDir, TIPS_FILE_NAME)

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

  private suspend fun tips(): TipsState = container.tipsState.first()

  /** A saved key, and the switch for tips on opening. */
  private suspend fun withKey(tipsOnOpen: Boolean = false) {
    container.settings.update { it.copy(tipsOnOpen = tipsOnOpen) }
    container.saveKey(MARKER_KEY)
    until { container.hasKey.first() }
  }

  private suspend fun asked(count: Int) = until { client.asked.size == count }

  private fun answer(answer: TipsAnswer) {
    client.asked.last().answer.complete(answer)
  }

  /** Waits for everything saved so far. */
  private suspend fun landed() {
    val done = CompletableDeferred<Unit>()
    container.writes.write { done.complete(Unit) }
    done.await()
  }

  private suspend fun fill() {
    container.logs.saveDay(DayLog(TODAY, FlowLevel.LIGHT, listOf("tired"), "a note"))
    container.logs.addStart(TODAY)
    container.settings.update { it.copy(tide = false, gear = listOf("cup")) }
  }

  @Test
  fun `what waits to be said goes when the app leaves the screen`() = runBlocking {
    val toBack = MutableSharedFlow<Unit>()
    container.followTheBack(toBack)
    until { toBack.subscriptionCount.value > 0 }
    container.failures.say(Failure.SAVE)

    toBack.emit(Unit)

    until { container.failures.waiting.value == null }
    container.failures.say(Failure.SAVE)
    assertNull(container.failures.waiting.value)
    container.followTheFront(flowOf(Unit))
    until {
      container.failures.say(Failure.SAVE)
      container.failures.waiting.value == Failure.SAVE
    }
  }

  @Test
  fun `settings that cannot be read are shown as the usual ones, said once, and not written over`() =
      runBlocking {
        // A directory where the file should be: reading it fails, and it is not a damaged file.
        val file = settingsFile(app)
        file.mkdirs()

        assertEquals(Settings(), container.screenSettings.settings.first())
        assertEquals(Failure.SETTINGS_READ, container.failures.waiting.value)

        container.failures.said(Failure.SETTINGS_READ)
        container.writes.write { container.screenSettings.update { it.copy(tide = false) } }.join()
        // The change is refused, and that is said as a save that failed.
        assertEquals(Failure.SAVE, container.failures.waiting.value)
        assertTrue(file.isDirectory)
      }

  @Test
  fun `turning automatic backups off when that cannot be kept is said as a save that failed`() =
      runBlocking {
        File(app.noBackupFilesDir, BACKUP_PREFS_FILE_NAME).mkdirs()

        container.turnOffAutomaticBackups()

        assertEquals(Failure.SAVE, container.failures.waiting.value)
      }

  @Test
  fun `turning automatic backups off, when it works, says nothing`() = runBlocking {
    container.turnOffAutomaticBackups()

    assertNull(container.failures.waiting.value)
  }

  @Test
  fun `delete everything tells the screens to drop what they hold`() = runBlocking {
    val told = async(start = CoroutineStart.UNDISPATCHED) { container.replaced.first() }

    assertTrue(container.deleteEverything())

    withTimeout(10.seconds) { told.await() }
  }

  // What a screen still holds of a note must not cover the day that was loaded.
  @Test
  fun `a loaded backup tells the screens to drop what they hold`() = runBlocking {
    val told = async(start = CoroutineStart.UNDISPATCHED) { container.replaced.first() }
    val file = BackupData(History(), Settings())

    assertEquals(
        BackupLoaded.EVERYTHING,
        container.loadBackup(BackupLooked.Holds(file, emptyList(), null)),
    )

    withTimeout(10.seconds) { told.await() }
  }

  @Test
  fun `delete everything clears the logs and the settings, then runs each added step`() =
      runBlocking {
        fill()
        val seen = mutableListOf<Pair<History, Settings>>()
        container.onDeleteEverything {
          seen += container.logs.history.first() to container.settings.settings.first()
        }

        assertTrue(container.deleteEverything())

        assertEquals(listOf(History() to Settings()), seen)
      }

  @Test
  fun `a step that fails is told, and the rest is still deleted`() = runBlocking {
    fill()
    var later = 0
    container.onDeleteEverything { throw IOException("disk") }
    container.onDeleteEverything { later++ }

    assertFalse(container.deleteEverything())

    assertEquals(1, later)
    assertEquals(History(), container.logs.history.first())
    assertEquals(Settings(), container.settings.settings.first())
  }

  @Test
  fun `building the container opens no file`() {
    assertEquals(emptyList<String>(), app.noBackupFilesDir.list().orEmpty().toList())
    assertFalse(app.getDatabasePath(DATABASE_NAME).exists())
    assertFalse(settingsFile(app).exists())
  }

  @Test
  fun `the marker of a delete under way is in the no-backup folder`() = runBlocking {
    var there = false
    container.onDeleteEverything { there = marker.isFile }

    assertTrue(container.deleteEverything())

    assertTrue(there)
    assertFalse(marker.exists())
  }

  @Test
  fun `a delete cut short is finished before the app is opened`() = runBlocking {
    fill()
    withKey()
    marker.createNewFile()

    container.followTheFront(flowOf(Unit))
    until { container.opened.value }

    assertEquals(History(), container.logs.history.first())
    assertEquals(Settings(), container.settings.settings.first())
    assertFalse(container.hasKey.first())
    assertFalse(marker.exists())
  }

  @Test
  fun `delete everything takes the key, its secret key, the tips and the opening day`() =
      runBlocking {
        withKey(tipsOnOpen = true)
        container.followTheFront(flowOf(Unit))
        asked(1)
        answer(TipsAnswer.Tips("Rest a little."))
        until { tips().tips.isNotEmpty() && !tips().busy }

        assertTrue(container.deleteEverything())

        assertFalse(container.hasKey.first())
        assertNull(secretKeys.get())
        assertEquals("", tips().tips)
        assertFalse(tipsFile.readText().contains("Rest a little."))
        // The day is forgotten too, so tips on opening runs again on the same day.
        withKey(tipsOnOpen = true)
        container.followTheFront(flowOf(Unit))
        asked(2)
      }

  @Test
  fun `deleting everything during a request leaves nothing, whenever the answer comes`() =
      runBlocking {
        for ((request, answeredFirst) in listOf(true, false).withIndex()) {
          withKey()
          container.getTips()
          asked(request + 1)
          if (answeredFirst) answer(TipsAnswer.Tips("Rest a little."))

          assertTrue(container.deleteEverything())
          if (!answeredFirst) answer(TipsAnswer.Tips("Rest a little."))
          landed()

          until { !tips().busy }
          assertEquals("", tips().tips)
          assertFalse(tips().hasKey)
          assertFalse(tipsFile.readText().contains("Rest a little."))
        }
      }

  @Test
  fun `a request names the language of the app's words, as it is when the request is made`() =
      runBlocking {
        // A language the app does not ship: the words are English, and nothing is added.
        RuntimeEnvironment.setQualifiers("+ja-rJP")
        withKey()
        container.getTips()
        asked(1)
        val summary = client.asked.last().text
        assertFalse("Answer in" in summary)
        answer(TipsAnswer.Tips("Rest a little."))
        until { !tips().busy && tips().tips.isNotEmpty() }

        loadOtherLanguage()
        container.getTips()
        asked(2)

        val expected = tipsRequestText(summary, "Rest a little.", "Polish")
        assertEquals(expected, client.asked.last().text)
      }

  @Test
  fun `leaving Home does not stop a request`() = runBlocking {
    withKey()
    val screen = ViewModelStore()
    val card =
        ViewModelProvider.create(screen, container.tipsCardFactory())[TipsCardViewModel::class]
    card.onGet()
    asked(1)

    screen.clear()
    answer(TipsAnswer.Tips("Rest a little."))

    until { !tips().busy }
    assertEquals("Rest a little.", tips().tips)
  }

  @Test
  fun `the key is in no file, state or log line, after an answer and after a failure`() =
      runBlocking {
        val logged = ByteArrayOutputStream()
        ShadowLog.stream = PrintStream(logged, true)
        Log.i("Test", "a line of the test's own")
        fill()
        withKey()
        val states = mutableListOf<TipsState>()
        container.getTips()
        asked(1)
        states += tips()
        answer(TipsAnswer.Tips("Rest a little."))
        until { tips().tips.isNotEmpty() && !tips().busy }
        states += tips()
        container.getTips()
        asked(2)
        answer(TipsAnswer.WrongKey)
        until { tips().sentence != null }
        states += tips()

        // The key did go out, so the search below is for something that was used.
        assertEquals(listOf(MARKER_KEY, MARKER_KEY), client.asked.map { it.key })
        val files = app.dataDir.walk().filter { it.isFile }.toList()
        assertTrue(files.any { it.name == KEY_FILE_NAME })
        for (file in files) {
          // Byte for byte, in the ways a string is usually written.
          val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
          for (form in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)) {
            val key = MARKER_KEY.toByteArray(form).toString(Charsets.ISO_8859_1)
            assertFalse(file.path, key in bytes)
          }
        }
        assertFalse(MARKER_KEY in states.toString())
        assertTrue("a line of the test's own" in logged.toString())
        assertFalse(MARKER_KEY in logged.toString())
      }

  @Test
  fun `the version name is the installed package's`() {
    val installed = app.packageManager.getPackageInfo(app.packageName, 0).versionName

    assertEquals(installed, container.versionName)
    assertTrue(container.versionName.isNotEmpty())
  }
}
