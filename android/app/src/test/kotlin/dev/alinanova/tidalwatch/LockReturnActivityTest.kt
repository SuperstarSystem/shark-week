package dev.alinanova.tidalwatch

import android.os.Bundle
import dev.alinanova.tidalwatch.backup.BACKUP_PREFS_FILE_NAME
import dev.alinanova.tidalwatch.backup.FakeDocumentsProvider
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.di.DELETION_MARKER_NAME
import dev.alinanova.tidalwatch.lock.LOCK_MARK_FILE_NAME
import dev.alinanova.tidalwatch.lock.Phase
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

private const val RESTORED = "Your logs were restored. Unlock"
private const val NOT_SAVED = "The app locked before the backup was saved. Save it again."
private const val WITHOUT_LOCK = "Your logs were restored without the app lock."

/** What comes back to a locked app: the answers of file screens, and the logs from a backup. */
internal class LockReturnActivityTest : LockedAppTest() {
  /** Opens a file screen from Settings and gives the code its answer comes back with. */
  private fun openFileScreen(button: String): Int {
    tap(button)
    return shadowOf(window()).nextStartedActivityForResult.requestCode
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

    waitFor(NOT_SAVED)
    assertFalse(provider.exists(document))
    assertFalse(shown("Backup saved."))
  }

  @Test
  fun `a place to save that holds something is left, when it is not used`() {
    val provider = FakeDocumentsProvider.install()
    val document = provider.put("old.json", "kept")
    unlockedSettings()
    val code = openFileScreen("Save a backup")
    leaveFor(61)
    waitFor(LOCKED)
    answer(window().activityResultRegistry, code, document)

    unlock()

    waitFor(NOT_SAVED)
    assertEquals("kept", provider.textOf(document))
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

    waitFor(NOT_SAVED)
    assertFalse(provider.exists(document))
  }

  private val mark = File(app.filesDir, LOCK_MARK_FILE_NAME)

  /** As after the phone's own backup: the logs and the mark are back, and the lock is not. */
  private fun restored() {
    app.filesDir.mkdirs()
    mark.createNewFile()
  }

  @Test
  fun `logs that came back without the lock are behind the phone's screen lock`() {
    restored()
    gate.answer = GateAnswer.NOT_PROVEN

    launch()

    waitFor(RESTORED)
    // The sentence itself speaks of Settings.
    assertNothingBehind(BEHIND - "Settings")
    assertTrue(secure())
    assertFalse(window().recentsPicture)
    assertFalse(shown(LOCKED))
    gate.answer = GateAnswer.PROVEN
    tap("Unlock")
    waitFor("Home")
    assertFalse(mark.exists())
  }

  @Test
  fun `after a restore tips are asked for only once the app is unlocked`() {
    restored()
    gate.answer = GateAnswer.NOT_PROVEN
    runBlocking { container.settings.update { it.copy(tipsOnOpen = true) } }
    container.saveKey("not-a-real-key")
    runBlocking { container.hasKey.first { it } }
    launch()
    waitFor(RESTORED)
    settle()
    assertEquals(0, client.asked.size)

    gate.answer = GateAnswer.PROVEN
    tap("Unlock")
    waitFor("Home")
    compose.waitUntil(TIMEOUT_MILLIS) { client.asked.size == 1 }
  }

  @Test
  fun `with no screen lock Home says once that the logs came back without the lock`() {
    restored()
    gate.screenLock = false

    val launched = launch()

    waitFor(WITHOUT_LOCK)
    tap("OK")
    compose.waitUntil(TIMEOUT_MILLIS) { !shown(WITHOUT_LOCK) }
    launched.recreate()
    waitFor("Home")
    settle()
    assertFalse(shown(WITHOUT_LOCK))
  }

  @Test
  fun `deleting everything removes the mark, also a delete that was cut short`() {
    restored()
    File(app.noBackupFilesDir, DELETION_MARKER_NAME).createNewFile()

    launch()

    waitFor("Home")
    assertEquals(Phase.OPEN, container.appLock.phase.value)
    assertFalse(mark.exists())
    assertFalse(shown(WITHOUT_LOCK))
  }
}
