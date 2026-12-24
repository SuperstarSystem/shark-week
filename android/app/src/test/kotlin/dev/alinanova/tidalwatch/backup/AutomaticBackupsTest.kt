package dev.alinanova.tidalwatch.backup

import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupRead
import dev.alinanova.tidalwatch.core.backup.MAX_BACKUP_BYTES
import dev.alinanova.tidalwatch.core.backup.readBackup
import dev.alinanova.tidalwatch.core.backup.writeBackup
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.tips.await
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val CUT_SHORT = """{"format": "tidal-watch-backup", "version": 2, "shar"""

/** When a backup is written by itself, what is kept, and what a troubled provider leaves. */
@RunWith(RobolectricTestRunner::class)
class AutomaticBackupsTest {
  // Long, so that a slow machine is not taken for a provider that never answers.
  private var cleanUpWait = 30.seconds
  private val bench by lazy { AutomaticBench(cleanUpWait) }
  private val provider
    get() = bench.provider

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

  /** The process died in the write of day 1: a half file, and the day marked as begun. */
  private suspend fun AutomaticBench.cutShort(contents: String = CUT_SHORT) {
    choose()
    leave()
    prefs.begin(provider.tree.toString(), FIRST_DAY.plusDays(1))
    provider.put(auto(1), contents)
  }

  @Test
  fun `Delete everything takes a half file along, and no other file`() = test {
    provider.put("notes.json", CUT_SHORT)
    cutShort()

    automatic.forget()

    assertEquals(listOf("notes.json", auto(0)).sorted(), documents())
    assertEquals(emptyList<Any>(), holdsPermission())
    assertEquals(BackupCardState.Off, card())
  }

  @Test
  fun `Turn off takes a half file along`() = test {
    cutShort()

    automatic.turnOff()

    assertEquals(listOf(auto(0)), documents())
    assertEquals(BackupCardState.Off, card())
  }

  @Test
  fun `another folder takes the half file of the one before along`() = test {
    cutShort()

    assertTrue(automatic.choose(provider.otherTree))

    assertEquals(listOf(auto(0)), documents())
  }

  @Test
  fun `a whole backup of the day that was begun is never taken along`() = test {
    cutShort(writeBackup(BackupData(logs.history.value(), Settings()), FIRST_DAY))

    automatic.forget()

    assertEquals(listOf(auto(0), auto(1)), documents())
  }

  @Test
  fun `a half file that cannot be removed stops nothing`() = test {
    cutShort()
    provider.refusesDeletes = true

    automatic.forget()

    assertEquals(listOf(auto(0), auto(1)), documents())
    assertEquals(emptyList<Any>(), holdsPermission())
    assertEquals(BackupCardState.Off, card())
  }

  @Test
  fun `looking for a half file does not wait for ever for a hanging provider`() {
    // About the wait itself.
    cleanUpWait = 200.milliseconds
    test {
      cutShort()
      val latch = Latch()
      provider.onList = latch::hold

      withTimeout(5.seconds) { automatic.forget() }

      assertEquals(emptyList<Any>(), holdsPermission())
      assertEquals(BackupCardState.Off, card())
      latch.release()
    }
  }

  /** What an install before this one left: five older days and today's, each a whole backup. */
  private fun AutomaticBench.olderInstall(): List<String> {
    val names = (-5L..0L).map(::auto)
    names.forEach { provider.put(it, olderBackup(it)) }
    return names
  }

  private fun olderBackup(name: String) =
      """{"format": "tidal-watch-backup", "version": 2, "sharkWeeks": [], "days": [], "of": "$name"}"""

  private suspend fun AutomaticBench.assertLeftAlone(contents: String) {
    choose()

    leave()

    assertEquals(listOf(auto(0)), documents())
    assertEquals(contents, provider.textOf(document(auto(0))))
    assertEquals(null, kept().lastOn)
    assertEquals("", kept().mark)
    assertEquals(null, kept().begun)
  }

  @Test
  fun `another install's backup of today is left, and the next day writes`() = test {
    provider.put(auto(0), olderBackup("today"))
    assertLeftAlone(olderBackup("today"))

    day.value = FIRST_DAY.plusDays(1)
    leave()

    assertEquals(listOf(auto(0), auto(1)), documents())
    assertEquals(olderBackup("today"), provider.textOf(document(auto(0))))
  }

  @Test
  fun `a backup of today from a newer app is left`() = test {
    val newer = """{"format": "tidal-watch-backup", "version": 99}"""
    assertTrue(readBackup(newer) is BackupRead.TooNew)
    provider.put(auto(0), newer)

    assertLeftAlone(newer)
  }

  @Test
  fun `a file of today that cannot be read is left`() = test {
    provider.put(auto(0), "what was there")
    provider.refusesReads = true

    assertLeftAlone("what was there")
  }

  @Test
  fun `a file of today too big to read is left`() = test {
    val big = "a".repeat(MAX_BACKUP_BYTES + 1)
    provider.put(auto(0), big)

    assertLeftAlone(big)
  }

  @Test
  fun `a file of today that this install began is written over`() = test {
    provider.put(auto(0), olderBackup("begun"))
    choose()
    prefs.begin(provider.tree.toString(), FIRST_DAY)

    leave()

    assertEquals(logs.history.value(), newest().data.history)
  }

  @Test
  fun `six days after a new choice leave the older install's files plus five`() = test {
    val older = olderInstall()
    choose()

    leave()
    repeat(6) { nextDay() }

    assertEquals((older + (2L..6L).map(::auto)).sorted(), documents())
  }

  @Test
  fun `the same folder chosen again still removes what this install wrote`() = test {
    choose()
    leave()
    repeat(4) { nextDay() }
    provider.gone = true
    nextDay()
    provider.gone = false

    choose()
    nextDay()

    assertEquals(listOf(1L, 2L, 3L, 4L, 6L).map(::auto), documents())
  }

  @Test
  fun `Turn off forgets which files may be removed`() = test {
    choose()
    leave()
    repeat(4) { nextDay() }
    automatic.turnOff()
    day.value = FIRST_DAY.plusDays(5)

    choose()
    leave()
    repeat(5) { nextDay() }

    assertEquals((0L..4L).map(::auto) + (6L..10L).map(::auto), documents().sortedBy { it })
  }

  @Test
  fun `another folder forgets which files may be removed`() = test {
    choose()
    leave()
    assertTrue(automatic.choose(provider.otherTree))
    day.value = FIRST_DAY.plusDays(3)

    choose()
    nextDay()

    assertEquals(FIRST_DAY.plusDays(4), kept().since)
  }

  @Test
  fun `files dated in the future go first`() = test {
    choose()
    leave()
    // The clock ran ahead, and was then put right.
    day.value = FIRST_DAY.plusDays(100)
    repeat(4) { nextDay() }
    day.value = FIRST_DAY

    repeat(4) { nextDay() }

    assertEquals((0L..4L).map(::auto), documents().filter { it <= auto(4) })
    assertEquals(5, documents().size)
  }

  @Test
  fun `a store without the first day reads well`() = test {
    prefsFile.parentFile!!.mkdirs()
    prefsFile.writeText(
        """{"folder": "content://made.up/tree", "name": "Old", "lastOn": "2025-06-09", "mark": "m"}"""
    )

    assertEquals(
        KeptFolder("content://made.up/tree", "Old", FIRST_DAY.minusDays(1), "m"),
        kept(),
    )
  }

  @Test
  fun `a store that cannot be read stops nothing, and is looked at again`() = test {
    prefsFile.mkdirs()

    val job = automatic.run()
    job.join()
    assertFalse(job.isCancelled)
    val seen = MutableStateFlow<BackupCardState?>(null)
    val watching = scope.launch { automatic.card.collect { seen.value = it } }
    withTimeout(5.seconds) { seen.first { it == BackupCardState.Off } }

    prefsFile.delete()
    prefsFile.writeText("""{"folder": "content://made.up/tree", "name": "Old"}""")

    withTimeout(10.seconds) { seen.first { it == BackupCardState.On("Old", null) } }
    watching.cancel()
  }

  @Test
  fun `a store that cannot be read is said once, however often it is looked at`() = test {
    prefsFile.mkdirs()
    val seen = MutableStateFlow<BackupCardState?>(null)
    val watching = scope.launch { automatic.card.collect { seen.value = it } }
    withTimeout(5.seconds) { seen.first { it == BackupCardState.Off } }

    delay(2.5.seconds)
    assertEquals(1, unreadSaid)
    watching.cancel()
  }

  @Test
  fun `turning off says whether the folder was forgotten`() = test {
    choose()
    assertTrue(automatic.turnOff())
    assertEquals(BackupCardState.Off, card())

    prefsFile.delete()
    prefsFile.mkdirs()
    assertFalse(automatic.turnOff())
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
  fun `a write that never ends is given up, and the next one runs and is left alone later`() =
      test {
        choose()
        val latch = Latch()
        provider.onWrite = latch::hold
        val before = scope.coroutineContext.job.children.toSet()
        val stuck = automatic.run()
        latch.awaitReached()
        // The old write itself, which goes on in the provider's call after the run is given up.
        val oldWrite = scope.coroutineContext.job.children.toSet() - before - stuck

        assertTrue(oldWrite.isNotEmpty())
        withTimeout(10.seconds) { stuck.join() }
        val next = automatic.run()
        assertNotSame(stuck, next)
        withTimeout(10.seconds) { next.join() }
        assertEquals(listOf(auto(0)), documents())
        assertEquals(FIRST_DAY, kept().lastOn)

        // The provider answers at last: the old write, now cancelled, takes nothing away, and does
        // not put back what it saw before over the new run's file.
        latch.release()
        withTimeout(10.seconds) { oldWrite.forEach { it.join() } }
        assertEquals(listOf(auto(0)), documents())
        assertEquals(FIRST_DAY, kept().lastOn)
        assertTrue(readBackup(provider.textOf(document(auto(0)))) is BackupRead.Ok)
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
  fun `Delete everything does not wait for ever for a hanging provider`() {
    // About the wait itself.
    cleanUpWait = 200.milliseconds
    test {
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
