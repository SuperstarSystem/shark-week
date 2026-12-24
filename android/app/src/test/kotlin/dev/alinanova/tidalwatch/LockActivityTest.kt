package dev.alinanova.tidalwatch

import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.alinanova.tidalwatch.backup.FakeDocumentsProvider
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.di.DELETION_MARKER_NAME
import dev.alinanova.tidalwatch.di.loadBackup
import dev.alinanova.tidalwatch.di.lookAtBackup
import dev.alinanova.tidalwatch.di.saveBackup
import dev.alinanova.tidalwatch.lock.LockStore
import dev.alinanova.tidalwatch.lock.Phase
import dev.alinanova.tidalwatch.lock.StoredLock
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/** The app with a lock, as it is put together. */
internal class LockActivityTest : LockedAppTest() {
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
