package dev.alinanova.tidalwatch.backup

import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupRead
import dev.alinanova.tidalwatch.core.backup.readBackup
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.tips.await
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val CUT_SHORT = """{"format": "tidal-watch-backup", "version": 2, "shar"""

/** When a backup is written by itself, what is kept, and what a troubled provider leaves. */
@RunWith(RobolectricTestRunner::class)
class AutomaticBackupsTest {
  private val bench = AutomaticBench()
  private val provider = bench.provider

  @After fun close() = runBlocking { bench.close() }

  private fun test(block: suspend AutomaticBench.() -> Unit) = runBlocking {
    bench.log("first")
    bench.block()
  }

  private fun documents() = provider.names.sorted()

  private suspend fun AutomaticBench.newest(): BackupRead.Ok {
    val name = auto(day.value.toEpochDay() - FIRST_DAY.toEpochDay())
    val file = BackupFiles(context, scope.coroutineContext).list(provider.tree)!!
    return readBackup(provider.textOf(file.single { it.name == name }.document)) as BackupRead.Ok
  }

  @Test
  fun `with no folder nothing is written`() = test {
    leave()

    assertEquals(emptyList<String>(), documents())
    assertEquals(BackupCardState.Off, card())
  }

  @Test
  fun `leaving writes a whole backup under the day's name, and records it`() = test {
    choose()
    assertEquals(BackupCardState.On("Backups", null), card())

    leave()

    assertEquals(listOf("tidal-watch-auto-2025-06-10.json"), documents())
    assertEquals(logs.history.value(), newest().data.history)
    assertEquals(BackupCardState.On("Backups", FIRST_DAY), card())
    assertEquals(null, kept().begun)
  }

  @Test
  fun `a change later the same day is written the next day`() = test {
    choose()
    leave()
    val before = newest()

    log("later that day")
    leave()
    assertEquals(before, newest())

    day.value = FIRST_DAY.plusDays(1)
    leave()
    assertEquals(listOf(auto(0), auto(1)), documents())
    assertEquals(logs.history.value(), newest().data.history)
  }

  @Test
  fun `with nothing changed, another day writes nothing, also after a reminder`() = test {
    choose()
    leave()

    day.value = FIRST_DAY.plusDays(1)
    leave()
    settings.update { it.copy(lastNotified = day.value, lastCheckin = day.value) }
    leave()
    assertEquals(listOf(auto(0)), documents())

    settings.update { it.copy(headsUpDays = 5) }
    leave()
    assertEquals(listOf(auto(0), auto(1)), documents())
  }

  @Test
  fun `six days give five files, and no other file is touched`() = test {
    val others =
        listOf(
            "tidal-watch-backup-2025-06-01.json",
            "tidal-watch-auto-2026-01-02 (1).json",
            "tidal-watch-auto-2020-01-01.json.bak",
            "shark week notes.txt",
        )
    others.forEach { provider.put(it, "made up: $it") }
    provider.putFolder("tidal-watch-auto-2019-01-01.json")
    choose()

    leave()
    repeat(5) { nextDay() }

    val expected = others + "tidal-watch-auto-2019-01-01.json" + (1L..5L).map(::auto)
    assertEquals(expected.sorted(), documents())
  }

  @Test
  fun `an empty history is written but removes nothing`() = test {
    choose()
    leave()
    repeat(4) { nextDay() }

    logs.deleteEverything()
    day.value = day.value.plusDays(1)
    leave()

    assertEquals((0L..5L).map(::auto), documents())
    assertEquals(day.value, kept().lastOn)
  }

  @Test
  fun `an empty history is never written over today's file`() = test {
    choose()
    leave()
    val before = newest()

    // As after "Turn off" or "Delete everything": the same folder is chosen again that day.
    automatic.turnOff()
    logs.deleteEverything()
    choose()
    leave()

    assertEquals(before, newest())
    assertEquals(null, kept().lastOn)
    assertEquals("", kept().mark)
    assertEquals(null, kept().begun)
  }

  @Test
  fun `nothing is written or removed while it may not run`() = test {
    choose()
    leave()
    repeat(4) { nextDay() }
    allowed = false

    nextDay()

    assertEquals((0L..4L).map(::auto), documents())
    assertEquals(FIRST_DAY.plusDays(4), kept().lastOn)
  }

  @Test
  fun `a hold that the read itself brings on writes nothing`() = test {
    choose()
    // Allowed when asked before the read, not when asked after it.
    holdsAfter = 1

    leave()

    assertEquals(emptyList<String>(), documents())
    assertEquals(null, kept().lastOn)
  }

  @Test
  fun `a hold that comes on during the write removes nothing`() = test {
    choose()
    leave()
    repeat(4) { nextDay() }
    // Each leave that writes asks three times, and the last is before old files are removed.
    holdsAfter = 5 * 3 + 2

    nextDay()

    assertEquals((0L..5L).map(::auto), documents())
  }

  @Test
  fun `a file cut short by the end of the process is removed and not counted`() = test {
    choose()
    leave()
    repeat(3) { nextDay() }
    // The process died in the write of day 4: a half file, and the day marked as begun.
    prefs.begin(provider.tree.toString(), FIRST_DAY.plusDays(4))
    provider.put(auto(4), CUT_SHORT)
    day.value = FIRST_DAY.plusDays(4)

    nextDay()

    assertEquals(listOf(0L, 1L, 2L, 3L, 5L).map(::auto), documents())
    assertEquals(null, kept().begun)
  }

  @Test
  fun `a whole file of a day that was not recorded stays`() = test {
    choose()
    leave()
    prefs.begin(provider.tree.toString(), FIRST_DAY)

    nextDay()

    assertEquals(listOf(auto(0), auto(1)), documents())
  }

  @Test
  fun `today's file is used again, never doubled`() = test {
    provider.put(auto(0), CUT_SHORT)
    choose()

    leave()

    assertEquals(listOf(auto(0)), documents())
    assertEquals(logs.history.value(), newest().data.history)
  }

  @Test
  fun `a file given another name is removed, and the next time tries again`() = test {
    choose()
    provider.rename = { "$it.txt" }

    leave()
    assertEquals(emptyList<String>(), documents())
    assertEquals(null, kept().lastOn)
    assertEquals("", kept().mark)

    provider.rename = { it }
    leave()
    assertEquals(listOf(auto(0)), documents())
    assertEquals(FIRST_DAY, kept().lastOn)
  }

  @Test
  fun `a write that fails leaves no half file and records nothing`() = test {
    choose()
    provider.refusesWrites = true

    leave()
    assertEquals(emptyList<String>(), documents())
    assertEquals(null, kept().lastOn)
    assertEquals(FIRST_DAY, kept().begun)

    provider.refusesWrites = false
    leave()
    assertEquals(listOf(auto(0)), documents())
    assertEquals(FIRST_DAY, kept().lastOn)
  }

  @Test
  fun `an old file that cannot be removed does not undo the backup`() = test {
    choose()
    leave()
    repeat(4) { nextDay() }
    provider.refusesDeletes = true

    nextDay()

    assertEquals((0L..5L).map(::auto), documents())
    assertEquals(FIRST_DAY.plusDays(5), kept().lastOn)
  }

  @Test
  fun `a hanging provider holds up no save, and only one write runs`() = test {
    choose()
    val latch = Latch()
    provider.onWrite = latch::hold
    val job = automatic.run()
    latch.awaitReached()

    assertSame(job, automatic.run())
    withTimeout(5.seconds) { writes.await { log("saved meanwhile") } }

    latch.release()
    job.join()
    assertEquals(listOf(auto(0)), documents())
  }

  @Test
  fun `a write cancelled in its middle leaves nothing and records nothing`() = test {
    choose()
    val latch = Latch()
    provider.onWrite = latch::hold
    val job = automatic.run()
    latch.awaitReached()

    automatic.cancel()
    latch.release()
    job.join()

    assertEquals(emptyList<String>(), documents())
    assertEquals(null, kept().lastOn)
    assertEquals("", kept().mark)
  }

  @Test
  fun `a cancelled write into today's file leaves it as it was`() = test {
    provider.put(auto(0), "what was there")
    choose()
    val latch = Latch()
    provider.onWrite = latch::hold
    val job = automatic.run()
    latch.awaitReached()

    automatic.cancel()
    latch.release()
    job.join()

    assertEquals(listOf(auto(0)), documents())
    assertEquals("what was there", provider.textOf(document(auto(0))))
  }

  private suspend fun AutomaticBench.document(name: String) =
      BackupFiles(context, scope.coroutineContext)
          .list(provider.tree)!!
          .single { it.name == name }
          .document

  @Test
  fun `Delete everything does not wait for ever for a hanging provider`() = test {
    choose()
    val latch = Latch()
    provider.onList = latch::hold
    val job = automatic.run()
    latch.awaitReached()

    withTimeout(5.seconds) { automatic.forget() }

    assertEquals(emptyList<Any>(), holdsPermission())
    latch.release()
    job.join()
    assertEquals(emptyList<String>(), documents())
    assertEquals(BackupCardState.Off, card())
  }

  @Test
  fun `a folder that is gone is said, kept, and heals`() = test {
    choose()
    provider.gone = true

    leave()
    assertEquals(BackupCardState.FolderGone, card())
    assertEquals(provider.tree.toString(), kept().folder)

    provider.gone = false
    automatic.lookAtFolder()
    assertEquals(BackupCardState.On("Backups", null), card())
    leave()
    assertEquals(listOf(auto(0)), documents())
  }

  @Test
  fun `a folder that cannot be listed, or with no permission, is gone`() = test {
    choose()
    provider.listError = "made up: offline"
    automatic.lookAtFolder()
    assertEquals(BackupCardState.FolderGone, card())

    provider.listError = null
    BackupFiles(context, scope.coroutineContext).releaseAll()
    leave()
    assertEquals(BackupCardState.FolderGone, card())
    assertEquals(emptyList<String>(), documents())

    // Choosing it again recovers.
    choose()
    leave()
    assertEquals(listOf(auto(0)), documents())
  }

  @Test
  fun `a provider that crashes does not crash the app`() = test {
    choose()
    provider.crash = IllegalStateException("made up")

    leave()

    assertEquals(BackupCardState.FolderGone, card())
  }

  @Test
  fun `another folder starts anew and gives the old permission back`() = test {
    choose()
    leave()

    assertTrue(automatic.choose(provider.otherTree))

    assertEquals(listOf(provider.otherTree), holdsPermission())
    assertEquals(BackupCardState.On("Backups", null), card())
    assertEquals("", kept().mark)
  }

  @Test
  fun `the same folder chosen again keeps its permission`() = test {
    choose()
    leave()
    val mark = kept().mark

    choose()

    assertEquals(listOf(provider.tree), holdsPermission())
    assertEquals(null, kept().lastOn)
    assertNotEquals(mark, kept().mark)
  }

  @Test
  fun `a folder that cannot be used leaves the choice as it was`() = test {
    choose()
    leave()
    val before = kept()
    provider.reportsNames = false

    assertEquals(false, automatic.choose(provider.otherTree))

    assertEquals(before, kept())
    assertEquals(listOf(provider.tree), holdsPermission())
  }

  @Test
  fun `Turn off forgets the folder and leaves the files`() = test {
    choose()
    leave()

    automatic.turnOff()

    assertEquals(BackupCardState.Off, card())
    assertEquals(emptyList<Any>(), holdsPermission())
    assertEquals(listOf(auto(0)), documents())
  }

  @Test
  fun `nothing is recorded for a folder that is no longer the chosen one`() = test {
    choose()

    assertEquals(false, prefs.begin(provider.otherTree.toString(), FIRST_DAY))
    assertEquals(false, prefs.record(provider.otherTree.toString(), FIRST_DAY, "mark"))

    assertEquals(null, kept().begun)
    assertEquals(null, kept().lastOn)
  }

  @Test
  fun `a damaged store reads as off, and clearing writes over its bytes`() = test {
    prefsFile.parentFile!!.mkdirs()
    prefsFile.writeText("""{"folder": "content://made.up/secret""")

    assertEquals(KeptFolder(), kept())
    prefs.clear()

    assertTrue(!prefsFile.readText().contains("secret"))
    assertEquals(Settings(), settings.settings.value())
  }
}

private suspend fun <T> Flow<T>.value(): T = first()
