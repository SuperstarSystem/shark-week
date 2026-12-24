package dev.alinanova.tidalwatch.data

import android.os.Looper
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val LEAP_DAY = LocalDate.of(2024, 2, 29)
private val OLD_YEAR = LocalDate.of(2025, 12, 31)
private val NEW_YEAR = LocalDate.of(2026, 1, 1)

private const val AWKWARD = "she said \"no\" and 'maybe'\nsecond line 🦈"

/** Every column of every table both filled and empty; symptoms not in alphabetical order. */
private val EVERYTHING =
    History(
        sharkWeeks =
            listOf(SharkWeek(LEAP_DAY, LocalDate.of(2024, 3, 4)), SharkWeek(OLD_YEAR, null)),
        logs =
            listOf(
                    DayLog(LEAP_DAY, FlowLevel.HEAVY, listOf("tired", AWKWARD, "cramps"), AWKWARD),
                    DayLog(OLD_YEAR, null, listOf("bloated"), ""),
                    DayLog(NEW_YEAR, FlowLevel.NONE, emptyList(), ""),
                )
                .associateBy { it.date },
        notStart = setOf(NEW_YEAR, LEAP_DAY),
    )

/** What the contract cannot ask of the fake: the file, the tables and the threads. */
@RunWith(RobolectricTestRunner::class)
class RoomLogRepositoryTest {
  private fun test(block: suspend (AppDatabase, RoomLogRepository) -> Unit) = runBlocking {
    withDatabase { block(it, RoomLogRepository(it)) }
  }

  @Test
  fun `no way of saving a day stores a note longer than the longest`() = test { _, repository ->
    val long = "a".repeat(10_001)
    val log = DayLog(LEAP_DAY, null, emptyList(), long)

    repository.saveDay(log)
    assertEquals(10_000, repository.read().logs.getValue(LEAP_DAY).note.length)

    repository.replaceAll(History(logs = mapOf(LEAP_DAY to log)))
    assertEquals(10_000, repository.read().logs.getValue(LEAP_DAY).note.length)
  }

  @Test
  fun `everything is back after a restart, symptoms in their order`() = runBlocking {
    withDatabase { RoomLogRepository(it).replaceAll(EVERYTHING) }

    val back = withDatabase { RoomLogRepository(it).history.first() }

    assertEquals(EVERYTHING, back)
    assertEquals(listOf("tired", AWKWARD, "cramps"), back.logs.getValue(LEAP_DAY).symptoms)
  }

  @Test
  fun `every table stores dates as year, month and day, and flow as its key`() = test { db, repo ->
    repo.replaceAll(EVERYTHING)

    assertEquals(
        listOf(listOf("2024-02-29", "2024-03-04"), listOf("2025-12-31", null)),
        db.raw("SELECT start, `end` FROM shark_week ORDER BY start"),
    )
    assertEquals(
        listOf(
            listOf("2024-02-29", "heavy", AWKWARD),
            listOf("2025-12-31", null, ""),
            listOf("2026-01-01", "none", ""),
        ),
        db.raw("SELECT date, flow, note FROM day_log ORDER BY date"),
    )
    assertEquals(
        listOf(
            listOf("2024-02-29", "0", "tired"),
            listOf("2024-02-29", "1", AWKWARD),
            listOf("2024-02-29", "2", "cramps"),
            listOf("2025-12-31", "0", "bloated"),
        ),
        db.raw("SELECT date, position, symptom FROM day_symptom ORDER BY date, position"),
    )
    assertEquals(
        listOf(listOf("2024-02-29"), listOf("2026-01-01")),
        db.raw("SELECT date FROM not_a_start ORDER BY date"),
    )
  }

  @Test
  fun `every flow level comes back as it was`() = test { _, repo ->
    val logs =
        FlowLevel.entries.map {
          DayLog(LEAP_DAY.plusDays(it.ordinal.toLong()), it, emptyList(), "")
        }

    logs.forEach { repo.saveDay(it) }

    assertEquals(logs.associateBy { it.date }, repo.history.first().logs)
  }

  @Test
  fun `deleting a day row deletes its symptom rows`() = test { db, repo ->
    repo.replaceAll(EVERYTHING)

    // Past the repository, so that only the foreign key can remove the symptoms.
    db.dayLogDao().delete(LEAP_DAY)

    assertEquals(listOf(listOf("bloated")), db.raw("SELECT symptom FROM day_symptom"))
    repo.clearDay(OLD_YEAR)
    assertEquals(emptyList<List<String?>>(), db.raw("SELECT symptom FROM day_symptom"))
  }

  @Test
  fun `a flow key that is not known fails without showing it`() = test { db, repo ->
    db.execute("INSERT INTO day_log VALUES ('2026-03-01', 'a secret', '')")

    val failure =
        assertThrows(IllegalStateException::class.java) { runBlocking { repo.history.first() } }

    assertEquals("A stored flow level is not known", failure.message)
  }

  @Test
  fun `a change that throws leaves the day as it was`() = test { _, repo ->
    repo.replaceAll(EVERYTHING)

    val failure =
        assertThrows(UnsupportedOperationException::class.java) {
          runBlocking { repo.updateDay(LEAP_DAY) { throw UnsupportedOperationException("stop") } }
        }

    assertEquals("stop", failure.message)
    assertEquals(EVERYTHING, repo.history.first())
  }

  @Test
  fun `a change to another date fails without showing a date`() = test { _, repo ->
    repo.replaceAll(EVERYTHING)

    // An empty result too: the date is checked before an empty day is dropped.
    for (other in
        listOf(
            DayLog(NEW_YEAR, null, listOf("tired"), ""),
            DayLog(NEW_YEAR, null, emptyList(), ""),
        )) {
      val failure =
          assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.updateDay(LEAP_DAY) { other } }
          }
      assertFalse(failure.message.orEmpty().any { it.isDigit() })
    }
    assertEquals(EVERYTHING, repo.history.first())
  }

  @Test
  fun `a replacement that fails half way leaves the old data`() = test { db, repo ->
    repo.replaceAll(EVERYTHING)
    // The not-a-start answers are written last, after everything old is gone.
    db.execute(
        "CREATE TRIGGER stop_here BEFORE INSERT ON not_a_start BEGIN SELECT RAISE(ABORT, 'stop'); END"
    )

    val failure = runCatching {
      repo.replaceAll(History(listOf(SharkWeek(NEW_YEAR, null)), notStart = setOf(OLD_YEAR)))
    }

    assertTrue(failure.isFailure)
    assertEquals(EVERYTHING, repo.history.first())
  }

  @Test
  fun `years of days and thousands of dates fit`() = test { _, repo ->
    val days = (0L until 2000).map { LEAP_DAY.plusDays(it) }
    val symptoms = listOf("tired", "cramps", "bloated", "headache")
    val logs = days.map { DayLog(it, FlowLevel.LIGHT, symptoms, "note") }.associateBy { it.date }

    repo.replaceAll(History(days.map { SharkWeek(it, null) }, logs, days.toSet()))
    repo.markNotStart((0L until 40_000).map { LEAP_DAY.plusDays(it) })

    val back = repo.history.first()
    assertEquals(logs, back.logs)
    assertEquals(days, back.starts)
    assertEquals(40_000, back.notStart.size)
  }

  @Test
  fun `a kept write is synced to the disk`() = test { db, repo ->
    repo.addStart(LEAP_DAY)

    // The setting belongs to the connection that writes.
    val synchronous = db.useWriterConnection { connection ->
      connection.usePrepared("PRAGMA synchronous") {
        it.step()
        it.getText(0)
      }
    }

    // 2 is FULL; Room on its own sets 1, NORMAL.
    assertEquals("2", synchronous)
  }

  @Test
  fun `a change kept just as its caller is cancelled still reaches the history`() =
      runBlocking<Unit> {
        val driver = CancelAfterCommitDriver(AndroidSQLiteDriver())
        val database = appDatabase(RuntimeEnvironment.getApplication(), driver)
        try {
          val repo = RoomLogRepository(database)
          val seen = MutableStateFlow<History?>(null)
          val collector = launch(Dispatchers.Default) { repo.history.collect { seen.value = it } }
          try {
            withTimeout(30_000) { seen.first { it == History() } }

            val writer =
                launch(Dispatchers.Default, CoroutineStart.LAZY) { repo.addStart(LEAP_DAY) }
            driver.doomed = writer
            writer.join()

            assertTrue(writer.isCancelled)
            withTimeout(30_000) { seen.first { it?.starts == listOf(LEAP_DAY) } }
          } finally {
            collector.cancelAndJoin()
          }
        } finally {
          database.close()
        }
      }

  // Room commits transactions of its own, to see which tables changed, on its own threads and when
  // it gets to them. One of those must not stand for the write that a test means to cancel.
  @Test
  fun `the test driver cancels at the commit of a change, not at one of Room's own`() =
      runBlocking<Unit> {
        val driver = CancelAfterCommitDriver(AndroidSQLiteDriver())
        val database = appDatabase(RuntimeEnvironment.getApplication(), driver)
        try {
          RoomLogRepository(database).history.first()
          val caller = Job()
          driver.doomed = caller

          database.useWriterConnection { connection ->
            connection.immediateTransaction {
              usePrepared("SELECT * FROM day_log") { it.step() }
            }
          }
          assertFalse(caller.isCancelled)

          RoomLogRepository(database).addStart(LEAP_DAY)
          assertTrue(caller.isCancelled)
        } finally {
          database.close()
        }
      }

  @Test
  fun `a deletion still empties the log when its caller is cancelled`() =
      runBlocking<Unit> {
        val driver = CancelAfterCommitDriver(AndroidSQLiteDriver())
        val context = RuntimeEnvironment.getApplication()
        val database = appDatabase(context, driver)
        val log = context.getDatabasePath("$DATABASE_NAME-wal")
        try {
          val repo = RoomLogRepository(database)
          repo.replaceAll(EVERYTHING)
          repo.addStart(NEW_YEAR)
          assertTrue(log.length() > 0)

          val writer = launch(Dispatchers.Default, CoroutineStart.LAZY) { repo.deleteEverything() }
          driver.doomed = writer
          writer.join()

          assertTrue(writer.isCancelled)
          assertEquals(0L, log.length())
          assertEquals(History(), repo.history.first())
        } finally {
          database.close()
        }
      }

  @Test
  fun `a deletion that cannot empty the log is kept and does not fail`() = test { _, repo ->
    repo.replaceAll(EVERYTHING)
    val path = RuntimeEnvironment.getApplication().getDatabasePath(DATABASE_NAME).path

    // A reader of its own, in the middle of reading, is in the way of every try.
    val reader = AndroidSQLiteDriver().open(path)
    try {
      reader.execSQL("BEGIN DEFERRED")
      reader.prepare("SELECT * FROM day_log").use { it.step() }

      repo.deleteEverything()

      assertEquals(History(), repo.history.first())
    } finally {
      reader.close()
    }
  }

  @Test
  fun `no statement runs on the main thread, even when the caller is on it`() = runBlocking {
    assertTrue(Looper.getMainLooper().isCurrentThread)
    val driver = ThreadWatchingDriver(AndroidSQLiteDriver())
    val database = appDatabase(RuntimeEnvironment.getApplication(), driver)
    try {
      val repo = RoomLogRepository(database)
      repo.replaceAll(EVERYTHING)
      repo.updateDay(NEW_YEAR) { it?.copy(note = "n") }
      repo.addStart(NEW_YEAR)
      repo.history.first()
      repo.deleteEverything()
    } finally {
      database.close()
    }

    assertTrue(driver.statements.size > 10)
    assertEquals(emptyList<String>(), driver.statements.filter { it.onMain }.map { it.sql })
  }
}

private class Ran(val sql: String, val onMain: Boolean)

/** Notes the thread of every statement that is made. */
private class ThreadWatchingDriver(private val driver: SQLiteDriver) : SQLiteDriver by driver {
  val statements = CopyOnWriteArrayList<Ran>()

  override fun open(fileName: String): SQLiteConnection {
    val connection = driver.open(fileName)
    return object : SQLiteConnection by connection {
      override fun prepare(sql: String): SQLiteStatement {
        statements += Ran(sql, Looper.getMainLooper().isCurrentThread)
        return connection.prepare(sql)
      }
    }
  }
}
