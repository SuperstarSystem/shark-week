package dev.alinanova.tidalwatch.data

import androidx.room3.useWriterConnection
import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import androidx.sqlite.SQLiteException
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.asKept
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext

private const val CHECKPOINT_TRIES = 3
private val CHECKPOINT_PAUSE = 50.milliseconds
private val SET_ASIDE_PAUSE = 30.seconds

private fun fixed(database: AppDatabase): CurrentDatabase =
    object : CurrentDatabase {
      override val current = MutableStateFlow(database)
    }

/**
 * The logs, kept in the database that [databases] holds. Every change is one transaction, so it
 * happens whole or not at all. Room does the work on its own threads, never on the caller's.
 *
 * The database is replaced when it is found damaged (see [LogDatabase]). Each call uses one
 * database from start to end. A change that meets the damage fails and is not made again by itself,
 * except a replacement of everything, which is as right for the fresh database.
 */
internal class RoomLogRepository(private val databases: CurrentDatabase) : LogRepository {
  /** For a database that is never replaced. */
  constructor(database: AppDatabase) : this(fixed(database))

  /**
   * Room only says that a table changed. All four are then read together: a flow for each table,
   * combined, could show a day of one state beside the shark weeks of another.
   *
   * It goes on with the fresh database after a damaged one. While a damaged one cannot be moved it
   * gives nothing, so the screens wait, and it tries again after [SET_ASIDE_PAUSE].
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  override val history: Flow<History> =
      databases.current.flatMapLatest { database ->
        database.invalidationTracker
            .createFlow("shark_week", "day_log", "day_symptom", "not_a_start")
            .map { database.readHistory() }
            .retryWhen { cause, _ ->
              val stuck = cause is SetAsideFailed
              if (stuck) delay(SET_ASIDE_PAUSE)
              stuck
            }
            // The failure of a database that has been replaced: the next one's history follows.
            .catch { if (!databases.isReplaced(database)) throw it }
      }

  // Whatever it fails with, as in [replaceAll].
  override suspend fun read(): History {
    val database = databases.current.value
    return try {
      database.readHistory()
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      if (!databases.isReplaced(database)) throw expected
      // It was damaged and is set aside: the fresh one is what there is now.
      databases.current.value.readHistory()
    }
  }

  override suspend fun saveDay(log: DayLog) = updateDay(log.date) { log }

  override suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?) = write {
    val next = change(readDay(date))
    require(next == null || next.date == date) { "A changed day must keep its date" }
    val kept = next?.asKept()
    if (kept == null) {
      dayLogDao().delete(date)
    } else {
      dayLogDao().upsert(kept.toEntity())
      daySymptomDao().delete(date)
      daySymptomDao().insert(kept.toSymptomEntities())
    }
  }

  override suspend fun clearDay(date: LocalDate) = write { dayLogDao().delete(date) }

  override suspend fun addStart(date: LocalDate) = write {
    sharkWeekDao().insertIfNew(SharkWeekEntity(date, null))
  }

  override suspend fun setEnd(start: LocalDate, end: LocalDate?) = write {
    sharkWeekDao().setEnd(start, end)
  }

  override suspend fun changeSharkWeek(
      oldStart: LocalDate?,
      newStart: LocalDate,
      end: LocalDate?,
  ) = write {
    if (oldStart != null) sharkWeekDao().delete(oldStart)
    sharkWeekDao().upsert(SharkWeekEntity(newStart, end))
  }

  override suspend fun removeSharkWeek(start: LocalDate) = write {
    sharkWeekDao().delete(start)
  }

  override suspend fun markNotStart(dates: Collection<LocalDate>) = write {
    notStartDao().insert(dates.map(::NotStartEntity))
  }

  // Whatever it fails with: Room's own rollback on a closed database can hide the first failure.
  override suspend fun replaceAll(history: History) {
    val kept = history.asKept()
    val database = databases.current.value
    try {
      replaceIn(database, kept)
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      if (!databases.isReplaced(database)) throw expected
      // It was damaged and is set aside. Deleting everything, or loading a backup, must work.
      replaceIn(databases.current.value, kept)
    }
  }

  private suspend fun replaceIn(database: AppDatabase, kept: History) {
    val logs = kept.logs.values
    try {
      write(database) {
        sharkWeekDao().deleteAll()
        daySymptomDao().deleteAll()
        dayLogDao().deleteAll()
        notStartDao().deleteAll()
        sharkWeekDao().insert(kept.sharkWeeks.map { SharkWeekEntity(it.start, it.end) })
        dayLogDao().insert(logs.map { it.toEntity() })
        daySymptomDao().insert(logs.flatMap { it.toSymptomEntities() })
        notStartDao().insert(kept.notStart.map(::NotStartEntity))
      }
    } finally {
      // Also for a caller that is cancelled just after the change was kept.
      withContext(NonCancellable + Dispatchers.IO) {
        if (!databases.isReplaced(database)) database.emptyWriteAheadLog()
      }
    }
  }

  override suspend fun deleteEverything() = replaceAll(History())

  /**
   * One transaction that holds the write lock from its start, so that what it reads cannot change
   * before it writes. The observers of [history] are told even when the caller is cancelled just
   * after the change was kept; Room on its own would then leave them behind.
   */
  private suspend fun write(
      database: AppDatabase = databases.current.value,
      change: suspend AppDatabase.() -> Unit,
  ) {
    var began = false
    try {
      database.withWriteTransaction {
        began = true
        database.change()
      }
    } finally {
      // With no transaction nothing changed. The database may not even open, and Room's refresh
      // would fail on that in a scope of its own, which would stop the app.
      if (began && !databases.isReplaced(database)) database.invalidationTracker.refreshAsync()
    }
  }
}

/**
 * Takes what replaced and deleted rows held out of the files. The phone's SQLite wipes it from the
 * pages it writes (see `appDatabase`), but with a write-ahead log the old pages stay readable in
 * the database file and in the log until a checkpoint. This one brings the file up to date and
 * empties the log. Without a write-ahead log it does nothing.
 *
 * A read that is under way can stand in the way, so it is tried a few times. If it still cannot be
 * done, the change is kept all the same and the call does not fail: the old pages stay until a
 * later checkpoint writes the wiped ones over them, and in the log until later changes reuse it,
 * the database is closed, or the next replacement empties it.
 */
private suspend fun AppDatabase.emptyWriteAheadLog() {
  repeat(CHECKPOINT_TRIES) {
    if (checkpointed()) return
    delay(CHECKPOINT_PAUSE)
  }
}

/** False when the checkpoint could not be done now. It must run outside a transaction. */
// There is no log to write the failure to, and the change before it is already kept.
private suspend fun AppDatabase.checkpointed(): Boolean =
    try {
      useWriterConnection { connection ->
        connection.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") {
          // The first column is 1 when something was in the way; that is not an error to SQLite.
          it.step() && it.getLong(0) == 0L
        }
      }
    } catch (expected: SQLiteException) {
      false
    }

/** Everything, as it is at one moment: a read transaction sees no write made after it began. */
private suspend fun AppDatabase.readHistory(): History = withReadTransaction {
  val symptoms = daySymptomDao().all().groupBy({ it.date }, { it.symptom })
  History(
      sharkWeeks = sharkWeekDao().all().map { SharkWeek(it.start, it.end) },
      logs = dayLogDao().all().associate { it.date to it.toDayLog(symptoms[it.date].orEmpty()) },
      notStart = notStartDao().all().mapTo(mutableSetOf()) { it.date },
  )
}

/** The log of [date], null when the day is not logged. Call it inside a transaction. */
private suspend fun AppDatabase.readDay(date: LocalDate): DayLog? =
    dayLogDao().find(date)?.toDayLog(daySymptomDao().of(date).map { it.symptom })

private fun DayLogEntity.toDayLog(symptoms: List<String>) = DayLog(date, flow, symptoms, note)

private fun DayLog.toEntity() = DayLogEntity(date, flow, note)

private fun DayLog.toSymptomEntities() = symptoms.mapIndexed { position, symptom ->
  DaySymptomEntity(date, position, symptom)
}
