package dev.alinanova.tidalwatch.data

import android.database.sqlite.SQLiteDatabase
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val DAY = LocalDate.parse("2024-03-20")
private val ONE_START = History(sharkWeeks = listOf(SharkWeek(DAY, null)))

/** A database that SQLite cannot read is set aside and a fresh one takes its place. */
@RunWith(RobolectricTestRunner::class)
class SetAsideTest {
  private val context = RuntimeEnvironment.getApplication()
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val aside = SetAside(context)
  private val databases by lazy { LogDatabase(context, aside, scope) }
  private val logs by lazy { RoomLogRepository(databases) }

  @After
  fun close() = runBlocking {
    scope.coroutineContext.job.cancelAndJoin()
    databases.close()
  }

  private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(60.seconds) { block() } }

  private suspend fun history() = logs.history.first()

  private fun assertNothingSetAside() {
    assertFalse(aside.standsNow())
    assertEquals(emptyList<String>(), setAsideFiles())
  }

  /** SQLite may have written its header again; the damaged half is as it was. */
  private fun assertHoldsTheDamage(file: File, damaged: ByteArray) {
    val bytes = file.readBytes()
    val half = damaged.size / 2
    assertTrue("${bytes.size}", bytes.size >= damaged.size)
    assertArrayEquals(
        damaged.copyOfRange(half, damaged.size),
        bytes.copyOfRange(half, damaged.size),
    )
  }

  @Test
  fun `rubbish where the database should be is set aside, and a fresh one opens`() = test {
    writeRubbishDatabase()
    val first = databases.current.value

    assertEquals(History(), history())

    assertTrue(aside.standsNow())
    assertEquals(listOf(DATABASE_NAME), setAsideFiles())
    assertArrayEquals(RUBBISH, File(inNoBackup(SET_ASIDE_FOLDER), DATABASE_NAME).readBytes())
    assertFalse(inNoBackup(SET_ASIDE_UNDER_WAY).exists())
    // Found while opening: the database that was built goes on.
    assertSame(first, databases.current.value)
    logs.addStart(DAY)
    assertEquals(ONE_START, history())
  }

  @Test
  fun `the log and the journal are moved with the database, and its index is deleted`() {
    writeRubbishDatabase()
    databaseFile("-wal").writeText("made up log")
    databaseFile("-journal").writeText("made up journal")
    databaseFile("-shm").writeText("made up index")

    aside.now()

    assertEquals(listOf("", "-journal", "-wal").map { DATABASE_NAME + it }, setAsideFiles())
    assertEquals("made up log", File(inNoBackup(SET_ASIDE_FOLDER), "$DATABASE_NAME-wal").readText())
    listOf("", "-wal", "-journal", "-shm").forEach { assertFalse(it, databaseFile(it).exists()) }
    assertFalse(inNoBackup(SET_ASIDE_UNDER_WAY).exists())
  }

  @Test
  fun `an old log does not come back beside the fresh database`() = test {
    // A real log with a change in it, beside a database that is then spoiled.
    var log = ByteArray(0)
    withDatabase {
      RoomLogRepository(it).addStart(DAY)
      log = databaseFile("-wal").readBytes()
    }
    assertTrue(log.isNotEmpty())
    writeRubbishDatabase()
    databaseFile("-wal").writeBytes(log)

    assertEquals(History(), history())
    databases.close()

    assertEquals(History(), withDatabase { RoomLogRepository(it).history.first() })
  }

  @Test
  fun `a damaged later page is found by a query, not by opening`() = test {
    val damaged = writeDatabaseWithADamagedPage()
    val first = databases.current.value
    // It opens: the damage is not there.
    first.raw("SELECT 1")
    assertNothingSetAside()

    assertEquals(History(), history())

    assertTrue(aside.standsNow())
    assertHoldsTheDamage(File(inNoBackup(SET_ASIDE_FOLDER), DATABASE_NAME), damaged)
    assertTrue(first !== databases.current.value)
    logs.addStart(DAY)
    assertEquals(ONE_START, history())
  }

  @Test
  fun `a history that is being watched goes on with the fresh database`() = test {
    writeDatabaseWithADamagedPage()
    databases.current.value.raw("SELECT 1")
    var seen: History? = null
    val watching = scope.launch { logs.history.collect { seen = it } }

    withTimeout(20.seconds) { while (seen != History()) delay(10.milliseconds) }
    logs.addStart(DAY)
    withTimeout(20.seconds) { while (seen != ONE_START) delay(10.milliseconds) }

    assertTrue(watching.isActive)
    assertTrue(aside.standsNow())
  }

  @Test
  fun `a change that meets the damage fails and is not made again`() = test {
    writeDatabaseWithADamagedPage()
    val day = LONG_HISTORY.logs.keys.last()

    val failure = runCatching { logs.clearDay(day) }.exceptionOrNull()

    assertNotNull(failure)
    assertEquals(History(), history())
    assertTrue(aside.standsNow())
  }

  @Test
  fun `replacing everything works on a damaged database, and so does deleting it`() = test {
    writeDatabaseWithADamagedPage()

    logs.replaceAll(ONE_START)

    assertEquals(ONE_START, history())
    assertTrue("${setAsideFiles()}", DATABASE_NAME in setAsideFiles())
    logs.deleteEverything()
    assertEquals(History(), history())
  }

  @Test
  fun `callers that meet the damage at once set aside once`() = test {
    val damaged = writeDatabaseWithADamagedPage()

    coroutineScope { List(8) { async(Dispatchers.IO) { history() } }.awaitAll() }
        .forEach { assertEquals(History(), it) }

    assertHoldsTheDamage(File(inNoBackup(SET_ASIDE_FOLDER), DATABASE_NAME), damaged)
  }

  @Test
  fun `a second damaged database replaces the first one whole`() = test {
    writeRubbishDatabase()
    databaseFile("-wal").writeText("made up, of the first")
    databaseFile("-journal").writeText("made up, of the first")
    aside.now()
    aside.dismiss()
    writeRubbishDatabase()

    assertEquals(History(), history())

    assertEquals(listOf(DATABASE_NAME), setAsideFiles())
    assertTrue(aside.standsNow())
  }

  @Test
  fun `the dismissed note stays away`() = test {
    writeRubbishDatabase()
    history()

    aside.dismiss()

    assertFalse(SetAside(context).standsNow())
    assertEquals(listOf(DATABASE_NAME), setAsideFiles())
  }

  @Test
  fun `a busy database is not a damaged one`() = test {
    logs.addStart(DAY)
    val other =
        SQLiteDatabase.openDatabase(databaseFile().path, null, SQLiteDatabase.OPEN_READWRITE)
    other.beginTransaction()
    try {
      val saved = withTimeoutOrNull(30.seconds) { runCatching { logs.addStart(DAY.plusDays(28)) } }

      assertTrue("$saved", saved?.isFailure == true)
      assertNothingSetAside()
    } finally {
      other.endTransaction()
      other.close()
    }
    assertEquals(ONE_START, history())
  }

  @Test
  fun `a database that cannot be opened is not a damaged one`() = test {
    databaseFile().mkdirs()

    assertTrue(runCatching { logs.addStart(DAY) }.isFailure)

    assertNothingSetAside()
    assertTrue(databaseFile().isDirectory)
  }

  @Test
  fun `a move that was cut short is finished before the database is opened`() = test {
    inNoBackup(SET_ASIDE_FOLDER).mkdirs()
    File(inNoBackup(SET_ASIDE_FOLDER), "$DATABASE_NAME-journal").writeText("made up, older")
    inNoBackup(SET_ASIDE_COMING).mkdirs()
    File(inNoBackup(SET_ASIDE_COMING), "$DATABASE_NAME-wal").writeText("made up log")
    writeRubbishDatabase()
    inNoBackup(SET_ASIDE_UNDER_WAY).createNewFile()

    logs.addStart(DAY)

    assertEquals(listOf("", "-wal").map { DATABASE_NAME + it }, setAsideFiles())
    assertFalse(inNoBackup(SET_ASIDE_UNDER_WAY).exists())
    assertFalse(inNoBackup(SET_ASIDE_COMING).exists())
    assertEquals(ONE_START, history())
  }

  @Test
  fun `a move that had only its mark left does not lose the set`() = test {
    inNoBackup(SET_ASIDE_FOLDER).mkdirs()
    File(inNoBackup(SET_ASIDE_FOLDER), DATABASE_NAME).writeText("made up, set aside")
    inNoBackup(SET_ASIDE_UNDER_WAY).createNewFile()

    logs.addStart(DAY)

    assertEquals(listOf(DATABASE_NAME), setAsideFiles())
    assertFalse(inNoBackup(SET_ASIDE_UNDER_WAY).exists())
  }

  @Test
  fun `files that cannot be moved are kept, and no fresh database takes their place`() = test {
    writeRubbishDatabase()
    // A file where the folder of the coming set has to be.
    inNoBackup(SET_ASIDE_UNDER_WAY).createNewFile()
    inNoBackup(SET_ASIDE_COMING).writeText("in the way")

    repeat(2) {
      val failure = runCatching { logs.addStart(DAY) }.exceptionOrNull()
      assertTrue("$failure", failure is SetAsideFailed)
    }
    assertNull(withTimeoutOrNull(1.seconds) { history() })
    assertArrayEquals(RUBBISH, databaseFile().readBytes())

    inNoBackup(SET_ASIDE_COMING).delete()
    logs.addStart(DAY)
    assertArrayEquals(RUBBISH, File(inNoBackup(SET_ASIDE_FOLDER), DATABASE_NAME).readBytes())
  }

  @Test
  fun `the same when the damage is met by a query`() = test {
    val damaged = writeDatabaseWithADamagedPage()
    // The mark keeps what is in the way from being cleared away.
    databases.current.value.raw("SELECT 1")
    inNoBackup(SET_ASIDE_UNDER_WAY).createNewFile()
    inNoBackup(SET_ASIDE_COMING).writeText("in the way")

    assertNull(withTimeoutOrNull(3.seconds) { history() })
    assertTrue(runCatching { logs.addStart(DAY) }.isFailure)

    assertHoldsTheDamage(databaseFile(), damaged)
    assertTrue(aside.standsNow())
    inNoBackup(SET_ASIDE_COMING).delete()
    assertEquals(History(), history())
  }

  @Test
  fun `a note or a mark that cannot be made waits between tries`() = test {
    val damaged = writeDatabaseWithADamagedPage()
    // A file where the no-backup folder should be: nothing can be created in it.
    val folder = File(context.cacheDir, "no-backup").apply { writeText("in the way") }
    var looks = 0
    val blocked = SetAside({ databaseFile() }, { folder.also { looks++ } })
    val own = LogDatabase(context, blocked, scope)
    val ownLogs = RoomLogRepository(own)
    var built = 1
    var last = own.current.value
    val counting = scope.launch {
      own.current.collect {
        if (it !== last) built++
        last = it
      }
    }

    assertNull(withTimeoutOrNull(3.seconds) { ownLogs.history.first() })

    assertTrue("$built databases, $looks looks", built <= 2 && looks <= 8)
    assertHoldsTheDamage(databaseFile(), damaged)
    // Room for them again.
    folder.delete()
    folder.mkdirs()
    assertEquals(History(), ownLogs.history.first())
    assertTrue(blocked.standsNow())
    assertHoldsTheDamage(File(folder, "$SET_ASIDE_FOLDER/$DATABASE_NAME"), damaged)
    counting.cancel()
    own.close()
  }

  @Test
  fun `removing everything takes a database whose move could not begin`() {
    writeRubbishDatabase()
    val folder = File(context.cacheDir, "no-backup").apply { writeText("in the way") }
    val blocked = SetAside({ databaseFile() }, { folder })
    assertTrue(runCatching { blocked.now() }.exceptionOrNull() is SetAsideFailed)
    folder.delete()
    folder.mkdirs()

    blocked.removeAll()

    assertFalse(databaseFile().exists())
  }

  @Test
  fun `removing everything takes the set, the note and what was still to be moved`() = test {
    writeRubbishDatabase()
    history()
    databases.close()
    writeRubbishDatabase()
    inNoBackup(SET_ASIDE_UNDER_WAY).createNewFile()

    aside.removeAll()

    assertNothingSetAside()
    assertFalse(inNoBackup(SET_ASIDE_FOLDER).exists())
    assertFalse(inNoBackup(SET_ASIDE_UNDER_WAY).exists())
    assertFalse(databaseFile().exists())
  }
}
