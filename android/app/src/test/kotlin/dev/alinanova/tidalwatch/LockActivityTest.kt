package dev.alinanova.tidalwatch

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.result.ActivityResultRegistry
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.alinanova.tidalwatch.backup.BACKUP_PREFS_FILE_NAME
import dev.alinanova.tidalwatch.backup.FakeDocumentsProvider
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.di.DELETION_MARKER_NAME
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.di.loadBackup
import dev.alinanova.tidalwatch.di.lookAtBackup
import dev.alinanova.tidalwatch.di.saveBackup
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.lock.LOCK_FILE_NAME
import dev.alinanova.tidalwatch.lock.LockRecord
import dev.alinanova.tidalwatch.lock.LockStore
import dev.alinanova.tidalwatch.lock.Phase
import dev.alinanova.tidalwatch.lock.StoredLock
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import java.io.File
import java.security.Security
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val TIMEOUT_MILLIS = 10_000L
private const val PIN = "1234"
private const val LOCKED = "Enter your PIN"

private val DAY = LocalDate.now()

/** Made-up logs, with words that nothing else in the app has. */
private val LOGGED =
    History(
        sharkWeeks = listOf(SharkWeek(DAY, null)),
        logs = mapOf(DAY to DayLog(DAY, FlowLevel.LIGHT, listOf("zanzibar"), "heliotrope")),
    )

/** Words of the screens behind the lock, and of the data. */
private val BEHIND = listOf("Home", "Log", "History", "Settings", "heliotrope", "zanzibar")

/** The store's work waits while [held]. */
private class GatedDispatcher : CoroutineDispatcher() {
  var held = false
    set(value) {
      field = value
      if (!value) while (waiting.isNotEmpty()) waiting.removeAt(0).let { (c, b) -> run(c, b) }
    }

  private val waiting = mutableListOf<Pair<CoroutineContext, Runnable>>()

  override fun dispatch(context: CoroutineContext, block: Runnable) {
    if (held) waiting += context to block else run(context, block)
  }

  private fun run(context: CoroutineContext, block: Runnable) =
      Dispatchers.IO.dispatch(context, block)
}

/** The app with a lock, as it is put together. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class LockActivityTest {
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val hasher = FakePinHasher()
  private val gate = FakeBiometricGate()
  private val client = HandClient()
  private val secretKeys = SoftwareSecretKeys()
  private val lockFiles = GatedDispatcher()
  private val front = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
  private val lockFile = File(app.noBackupFilesDir, LOCK_FILE_NAME)
  private var millis = 1_000_000L
  private var activity: ActivityController<MainActivity>? = null

  private val container
    get() = app.container

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    runBlocking {
      app.container.close()
      app.container = newContainer()
      container.logs.replaceAll(LOGGED)
    }
  }

  /** What a new process of the app would be made of, over the same phone. */
  private fun newContainer() =
      AppContainer(
          app,
          secretKeys,
          client,
          modelsClient = HandModelsClient(),
          pinHasher = hasher,
          biometricGate = gate,
          clock = { Moment(1, millis) },
          lockFiles = lockFiles,
      )

  @After
  fun close() {
    activity?.close()
    runBlocking { container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  private fun lock(pin: Boolean = true, biometric: Boolean = false, hide: Boolean = false) =
      runBlocking {
        val record = if (pin) hasher.make(PIN) else null
        LockStore(app, Dispatchers.IO).write(LockRecord(record, biometric, hide, Tries()))
      }

  private fun launch(intent: Intent? = null): ActivityController<MainActivity> {
    container.followTheFront(front.onStart { emit(Unit) })
    return Robolectric.buildActivity(MainActivity::class.java, intent).setup().also {
      activity = it
    }
  }

  private fun shown(words: String) =
      compose.onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().isNotEmpty()

  private fun waitFor(words: String) = compose.waitUntil(TIMEOUT_MILLIS) { shown(words) }

  private fun tap(words: String) = compose.onNodeWithText(words).performScrollTo().performClick()

  private fun tab(name: String) =
      compose.onNode(
          hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
      )

  private fun unlock() {
    for (key in PIN.map(Char::toString) + "OK") tap(key)
    waitFor("Home")
  }

  private fun leaveFor(seconds: Int) {
    checkNotNull(activity).pause().stop()
    millis += seconds * 1000L
    checkNotNull(activity).restart().start().resume()
    front.tryEmit(Unit)
    compose.waitForIdle()
  }

  private fun wordsOf(node: SemanticsNode): List<Any> =
      listOfNotNull(
          node.config.getOrNull(SemanticsProperties.Text),
          node.config.getOrNull(SemanticsProperties.EditableText),
          node.config.getOrNull(SemanticsProperties.ContentDescription),
          node.config.getOrNull(SemanticsProperties.StateDescription),
          node.config.getOrNull(SemanticsProperties.PaneTitle),
      ) + node.children.flatMap(::wordsOf)

  /** Every word of every window, as it is drawn and as it is read aloud. */
  private fun words(): String =
      compose
          .onAllNodes(isRoot(), useUnmergedTree = true)
          .fetchSemanticsNodes()
          .flatMap(::wordsOf)
          .joinToString(" ")

  /** The words of the activity's window at this moment, without waiting for anything. */
  private fun wordsAsTheWindowHoldsThem(): String {
    val content = window().findViewById<ViewGroup>(android.R.id.content)
    val root = (content.getChildAt(0) as ViewGroup).getChildAt(0) as RootForTest
    return wordsOf(root.semanticsOwner.unmergedRootSemanticsNode).joinToString(" ")
  }

  private fun assertNothingBehind() {
    val seen = words()
    assertEquals(seen, emptyList<String>(), BEHIND.filter { it in seen })
  }

  private fun window() = checkNotNull(activity).get()

  private fun secure() =
      window().window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

  @Test
  fun `nothing is behind the lock, at the start and after being away`() {
    lock()
    launch()
    waitFor(LOCKED)
    assertNothingBehind()
    unlock()
    tab("History").performClick()

    leaveFor(60)
    tab("History").assertIsSelected()
    leaveFor(61)

    waitFor(LOCKED)
    assertNothingBehind()
  }

  @Test
  fun `the first frame on coming back shows nothing of the app`() {
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    tab("Log").performClick()
    waitFor("heliotrope")
    checkNotNull(activity).pause().stop()
    millis += 61_000
    compose.mainClock.autoAdvance = false

    // No frame has been made and nothing has been waited for, so the window is read as it is.
    checkNotNull(activity).restart().start()

    val seen = wordsAsTheWindowHoldsThem()
    assertEquals(seen, emptyList<String>(), BEHIND.filter { it in seen })
    compose.mainClock.autoAdvance = true
    checkNotNull(activity).resume()
    waitFor(LOCKED)
  }

  @Test
  fun `a slow lock store shows nothing until it has answered`() {
    lock()
    lockFiles.held = true
    launch()
    repeat(10) {
      Thread.sleep(20)
      compose.waitForIdle()
    }
    assertEquals("", words().trim())
    assertTrue(secure())
    assertFalse(window().recentsPicture)

    lockFiles.held = false

    waitFor(LOCKED)
    assertNothingBehind()
  }

  @Test
  fun `the lock is read only after a cut-short delete has finished`() {
    lock()
    File(app.noBackupFilesDir, DELETION_MARKER_NAME).createNewFile()
    val slow = CompletableDeferred<Unit>()
    container.onDeleteEverything { slow.await() }
    launch()
    repeat(10) {
      Thread.sleep(20)
      compose.waitForIdle()
    }
    assertEquals(Phase.UNKNOWN, container.appLock.phase.value)
    assertEquals("", words().trim())

    slow.complete(Unit)

    waitFor("Home")
    assertEquals(Phase.OPEN, container.appLock.phase.value)
    assertFalse(lockFile.exists())
  }

  @Test
  fun `a sheet open when the app locks is not over the lock`() {
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    tab("History").performClick()
    tap("Add an earlier one")
    waitFor("Roughly is fine.")

    checkNotNull(activity).pause().stop()
    millis += 61_000
    compose.mainClock.autoAdvance = false
    checkNotNull(activity).restart().start()

    // The sheet's own window is gone at once too.
    assertFalse(ShadowDialog.getShownDialogs().any { it.isShowing })
    compose.mainClock.autoAdvance = true
    checkNotNull(activity).resume()
    waitFor(LOCKED)
    assertNothingBehind()
    assertFalse(shown("Roughly is fine."))
  }

  @Test
  fun `a note being typed is saved when the app locks, and not shown`() {
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    tab("Log").performClick()
    compose.onNode(hasSetTextAction() and hasText("Note")).performTextInput("quince ")

    leaveFor(61)

    waitFor(LOCKED)
    assertFalse("quince" in words())
    compose.waitUntil(TIMEOUT_MILLIS) {
      runBlocking { container.logs.history.first() }.logs.values.any { "quince" in it.note }
    }
  }

  @Test
  fun `a tapped check-in opens the lock first, then Log`() {
    lock()
    launch(MainActivity.openLogIntent(app))
    waitFor(LOCKED)
    assertNothingBehind()

    unlock()

    tab("Log").assertIsSelected()
  }

  @Test
  fun `a check-in tapped while locked survives a turned phone`() {
    lock()
    val launched = launch(MainActivity.comeForwardIntent(app))
    waitFor(LOCKED)
    launched.newIntent(MainActivity.openLogIntent(app))
    launched.recreate()
    waitFor(LOCKED)

    unlock()

    tab("Log").assertIsSelected()
  }

  private fun document(): Uri {
    val provider = FakeDocumentsProvider.install()
    val document = provider.put("backup.json")
    runBlocking {
      check(container.saveBackup(document))
      container.logs.deleteEverything()
    }
    return document
  }

  private fun answer(registry: ActivityResultRegistry, code: Int, document: Uri) {
    registry.dispatchResult(code, Activity.RESULT_OK, Intent().setData(document))
    compose.waitForIdle()
  }

  /** Opens "Load a backup" and leaves for long enough that the app locks before the answer. */
  private fun awayOnTheFileScreen(document: Uri) {
    tab("Settings").performClick()
    tap("Load a backup")
    val code = shadowOf(window()).nextStartedActivityForResult.requestCode
    leaveFor(61)
    waitFor(LOCKED)
    answer(window().activityResultRegistry, code, document)
  }

  @Test
  fun `a file picked while away is used after unlocking, not lost and not before`() {
    val document = document()
    lock()
    val launched = launch()
    waitFor(LOCKED)
    unlock()
    awayOnTheFileScreen(document)
    assertNothingBehind()
    assertFalse(shown("Load this backup?"))
    launched.recreate()
    waitFor(LOCKED)

    unlock()

    waitFor("Load this backup?")
    compose.onNodeWithText("Load it").performClick()
    waitFor("Backup loaded.")
    assertEquals(LOGGED, runBlocking { container.logs.history.first() })
    launched.recreate()
    waitFor("Settings")
    assertFalse(shown("Load this backup?"))
  }

  /** Opens a file screen from Settings and gives the code its answer comes back with. */
  private fun openFileScreen(button: String): Int {
    tap(button)
    return shadowOf(window()).nextStartedActivityForResult.requestCode
  }

  /** What a picked place or folder would start is done off the main thread, so give it time. */
  private fun settle() =
      repeat(10) {
        Thread.sleep(20)
        compose.waitForIdle()
      }

  private fun unlockedSettings() {
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    openSettings()
  }

  @Test
  fun `a place to save picked before the app locked is not written to, and stays`() {
    val provider = FakeDocumentsProvider.install()
    val document = provider.put("new.json")
    unlockedSettings()
    val code = openFileScreen("Save a backup")
    leaveFor(61)
    waitFor(LOCKED)
    answer(window().activityResultRegistry, code, document)

    unlock()

    settle()
    assertTrue(provider.exists(document))
    assertEquals("", provider.textOf(document))
    assertFalse(shown("Backup saved."))
  }

  @Test
  fun `a folder picked before the app locked is not taken, and no permission is kept`() {
    val provider = FakeDocumentsProvider.install()
    unlockedSettings()
    val code = openFileScreen("Choose folder")
    leaveFor(61)
    waitFor(LOCKED)
    answer(window().activityResultRegistry, code, provider.tree)

    unlock()

    settle()
    assertFalse(File(app.noBackupFilesDir, BACKUP_PREFS_FILE_NAME).exists())
    assertTrue(app.contentResolver.persistedUriPermissions.isEmpty())
  }

  @Test
  fun `a place to save picked within the minute is written to`() {
    val provider = FakeDocumentsProvider.install()
    val document = provider.put("new.json")
    unlockedSettings()
    // The app has locked before, which is not since this file screen was opened.
    leaveFor(61)
    waitFor(LOCKED)
    unlock()
    val code = openFileScreen("Save a backup")
    leaveFor(60)
    answer(window().activityResultRegistry, code, document)

    waitFor("Backup saved.")
    assertTrue("heliotrope" in provider.textOf(document))
  }

  @Test
  fun `a place to save picked before the process ended is dropped when a lock is on`() {
    val provider = FakeDocumentsProvider.install()
    val document = provider.put("new.json")
    unlockedSettings()
    val code = openFileScreen("Save a backup")
    val kept = Bundle()
    checkNotNull(activity).saveInstanceState(kept).pause().stop().destroy()
    runBlocking {
      app.container.close()
      app.container = newContainer()
    }
    container.followTheFront(front.onStart { emit(Unit) })
    val anew = Robolectric.buildActivity(MainActivity::class.java).create(kept).start().resume()
    activity = anew.visible()
    waitFor(LOCKED)
    answer(window().activityResultRegistry, code, document)

    unlock()

    settle()
    assertEquals("", provider.textOf(document))
  }

  @Test
  fun `starting over drops a held file and empties the app`() {
    val document = document()
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    awayOnTheFileScreen(document)

    tap("Forgot PIN?")
    tap("Delete everything and start over")
    tap("Yes, delete everything")

    waitFor("Home")
    compose.waitForIdle()
    assertFalse(shown("Load this backup?"))
    assertEquals(History(), runBlocking { container.logs.history.first() })
    assertFalse(lockFile.exists())
    assertEquals(1, hasher.deleted)
    assertEquals(1, gate.deleted)
    assertFalse(secure())
  }

  @Test
  fun `when a step of starting over fails, the lock stays and the question comes again`() {
    lock()
    container.onDeleteEverything { throw IllegalStateException("made up") }
    launch()
    waitFor(LOCKED)
    tap("Forgot PIN?")
    tap("Delete everything and start over")

    tap("Yes, delete everything")

    waitFor("Are you sure?")
    compose.waitForIdle()
    assertTrue(lockFile.exists())
    assertEquals(0, hasher.deleted)
    assertEquals(Phase.LOCKED, container.appLock.phase.value)
    assertNothingBehind()
  }

  @Test
  fun `tips are asked for after unlocking, and reminders do not wait`() {
    lock()
    runBlocking { container.settings.update { it.copy(tipsOnOpen = true, remindersOn = true) } }
    container.saveKey("not-a-real-key")
    runBlocking { container.hasKey.first { it } }
    launch()
    waitFor(LOCKED)
    compose.waitUntil(TIMEOUT_MILLIS) { work.jobs().size == 1 }
    repeat(10) {
      Thread.sleep(20)
      shadowOf(Looper.getMainLooper()).idle()
    }
    assertEquals(0, client.asked.size)

    unlock()

    compose.waitUntil(TIMEOUT_MILLIS) { client.asked.size == 1 }
  }

  @Test
  fun `with a lock the recent apps get no picture, and the lock screen no screenshots`() {
    lock()
    launch()
    waitFor(LOCKED)
    assertTrue(secure())
    assertFalse(window().recentsPicture)

    unlock()

    compose.waitForIdle()
    assertFalse(secure())
    assertFalse(window().recentsPicture)
  }

  @Test
  fun `hiding in recent apps blocks screenshots of the open app too`() {
    lock(pin = false, hide = true)
    launch()
    waitFor("Home")
    compose.waitForIdle()

    assertTrue(secure())
    assertFalse(window().recentsPicture)
  }

  @Test
  fun `with nothing set the window keeps nothing to itself`() {
    launch()
    waitFor("Home")
    compose.waitForIdle()

    assertFalse(secure())
    assertTrue(window().recentsPicture)
  }

  private fun openSettings() {
    waitFor("Home")
    tab("Settings").performClick()
    waitFor("App lock")
  }

  private fun sheetShown(title: String) = compose.waitUntil(TIMEOUT_MILLIS) { shown(title) }

  /** What the lock writes is done off the main thread, and ends on it. */
  private fun waitForWindow(secureNow: Boolean) =
      compose.waitUntil(TIMEOUT_MILLIS) {
        shadowOf(Looper.getMainLooper()).idle()
        secure() == secureNow
      }

  @Test
  fun `the card's Hide switch reaches the window at once`() {
    launch()
    openSettings()

    tap("Hide in recent apps")

    waitForWindow(true)
    assertFalse(window().recentsPicture)
    tap("Hide in recent apps")
    waitForWindow(false)
    assertTrue(window().recentsPicture)
  }

  @Test
  fun `while a PIN is asked for the window is as on the lock screen, through a turn`() {
    launch()
    openSettings()
    tap("Ask for a PIN when the app opens")
    sheetShown("Choose a PIN")
    assertTrue(secure())
    assertFalse(window().recentsPicture)

    checkNotNull(activity).recreate()

    sheetShown("Choose a PIN")
    assertTrue(secure())
    compose.onNodeWithText("Cancel").performScrollTo().performClick()
    compose.waitUntil(TIMEOUT_MILLIS) { !secure() }
    assertTrue(window().recentsPicture)
  }

  @Test
  fun `a tapped check-in closes the sheet with its card`() {
    val launched = launch(MainActivity.comeForwardIntent(app))
    openSettings()
    tap("Ask for a PIN when the app opens")
    sheetShown("Choose a PIN")

    launched.newIntent(MainActivity.openLogIntent(app))

    compose.waitUntil(TIMEOUT_MILLIS) { !secure() }
    assertEquals(null, container.appLock.card.state.value.sheet)
    tab("Log").assertIsSelected()
  }

  @Test
  fun `a PIN sheet is gone when the app locks, and not back after unlocking`() {
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    openSettings()
    tap("Change PIN")
    sheetShown("Enter your current PIN")

    leaveFor(61)

    waitFor(LOCKED)
    assertFalse(shown("Enter your current PIN"))
    unlock()
    assertFalse(shown("Enter your current PIN"))
  }

  @Test
  fun `after deleting everything the card shows no lock`() {
    lock(hide = true)
    launch()
    waitFor(LOCKED)
    unlock()
    openSettings()
    compose.onNodeWithText("Ask for a PIN when the app opens").assertIsOn()

    tap("Delete everything")
    compose.onAllNodes(hasText("Delete everything")).onLast().performClick()

    compose.waitUntil(TIMEOUT_MILLIS) { !secure() }
    compose.onNodeWithText("Ask for a PIN when the app opens").assertIsOff()
    compose.onNodeWithText("Hide in recent apps").assertIsOff()
  }

  @Test
  fun `fingerprint or face that fails leaves the app locked`() {
    lock(pin = false, biometric = true)
    gate.answer = GateAnswer.NOT_PROVEN
    launch()

    waitFor("That did not work. Tap the button to try again.")
    assertNothingBehind()
    gate.answer = GateAnswer.PROVEN
    tap("Use fingerprint or face")
    waitFor("Home")
  }

  @Test
  fun `a loaded backup keeps the lock, and deleting everything removes it`() {
    val document = document()
    lock(hide = true)
    val store = LockStore(app, Dispatchers.IO)
    val before = runBlocking { store.read() }

    runBlocking {
      val looked = container.lookAtBackup(document) as BackupLooked.Holds
      container.loadBackup(looked)
    }

    assertEquals(before, runBlocking { store.read() })
    assertTrue(runBlocking { container.deleteEverything() })
    assertEquals(StoredLock.Absent, runBlocking { store.read() })
    assertEquals(1, hasher.deleted)
    assertEquals(1, gate.deleted)
  }

  private fun startOver() {
    tap("Forgot PIN?")
    tap("Delete everything and start over")
    tap("Yes, delete everything")
  }

  @Test
  fun `after starting over, a question about a backup stays through a turned phone`() {
    val document = document()
    lock()
    val launched = launch()
    waitFor(LOCKED)
    startOver()
    waitFor("Home")
    tab("Settings").performClick()
    tap("Load a backup")
    val code = shadowOf(window()).nextStartedActivityForResult.requestCode
    answer(window().activityResultRegistry, code, document)
    waitFor("Load this backup?")

    launched.recreate()

    waitFor("App lock")
    compose.waitForIdle()
    assertTrue(shown("Load this backup?"))
  }

  @Test
  fun `Delete everything left open when the app locked is gone after starting over`() {
    lock()
    launch()
    waitFor(LOCKED)
    unlock()
    openSettings()
    tap("Delete everything")
    waitFor("Delete everything?")
    leaveFor(61)
    waitFor(LOCKED)

    startOver()

    waitFor("App lock")
    compose.waitForIdle()
    assertFalse(shown("Delete everything?"))
  }

  @Test
  fun `a second activity left unlocked shows nothing of the app when it starts again`() {
    lock()
    val first = launch(MainActivity.comeForwardIntent(app))
    waitFor(LOCKED)
    unlock()
    tab("Log").performClick()
    waitFor("heliotrope")
    first.pause().stop()
    millis += 61_000
    val second = launch(MainActivity.openLogIntent(app))
    waitFor(LOCKED)
    second.pause().stop()
    compose.mainClock.autoAdvance = false

    activity = first
    first.restart().start()

    val seen = wordsAsTheWindowHoldsThem()
    assertEquals(seen, emptyList<String>(), BEHIND.filter { it in seen })
    compose.mainClock.autoAdvance = true
    first.resume()
    waitFor(LOCKED)
    second.close()
  }

  @Test
  fun `a cut-short delete that fails again leaves the app locked`() {
    lock()
    File(app.noBackupFilesDir, DELETION_MARKER_NAME).createNewFile()
    container.onDeleteEverything { throw IllegalStateException("made up") }
    launch()

    waitFor("Are you sure?")
    compose.waitForIdle()
    assertEquals(Phase.LOCKED, container.appLock.phase.value)
    assertTrue(lockFile.exists())
    assertNothingBehind()
  }
}
