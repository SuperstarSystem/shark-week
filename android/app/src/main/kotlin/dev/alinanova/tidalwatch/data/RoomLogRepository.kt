package dev.alinanova.tidalwatch.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.asKept
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The logs, kept in [database]. Every change is one transaction, so it happens whole or not at all.
 * Room does the work on its own threads, never on the caller's.
 */
internal class RoomLogRepository(private val database: AppDatabase) : LogRepository {
  /**
   * Room only says that a table changed. All four are then read together: a flow for each table,
   * combined, could show a day of one state beside the shark weeks of another.
   */
  override val history: Flow<History> =
      database.invalidationTracker
          .createFlow("shark_week", "day_log", "day_symptom", "not_a_start")
          .map { database.readHistory() }

  override suspend fun saveDay(log: DayLog) = updateDay(log.date) { log }

  override suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?) = write {
    val next = change(database.readDay(date))
    require(next == null || next.date == date) { "A changed day must keep its date" }
    val kept = next?.asKept()
    if (kept == null) {
      database.dayLogDao().delete(date)
    } else {
      database.dayLogDao().upsert(kept.toEntity())
      database.daySymptomDao().delete(date)
      database.daySymptomDao().insert(kept.toSymptomEntities())
    }
  }

  override suspend fun clearDay(date: LocalDate) = write { database.dayLogDao().delete(date) }

  override suspend fun addStart(date: LocalDate) = write {
    database.sharkWeekDao().insertIfNew(SharkWeekEntity(date, null))
  }

  override suspend fun setEnd(start: LocalDate, end: LocalDate?) = write {
    database.sharkWeekDao().setEnd(start, end)
  }

  override suspend fun changeSharkWeek(
      oldStart: LocalDate?,
      newStart: LocalDate,
      end: LocalDate?,
  ) = write {
    if (oldStart != null) database.sharkWeekDao().delete(oldStart)
    database.sharkWeekDao().upsert(SharkWeekEntity(newStart, end))
  }

  override suspend fun removeSharkWeek(start: LocalDate) = write {
    database.sharkWeekDao().delete(start)
  }

  override suspend fun markNotStart(dates: Collection<LocalDate>) = write {
    database.notStartDao().insert(dates.map(::NotStartEntity))
  }

  override suspend fun replaceAll(history: History) {
    val kept = history.asKept()
    val logs = kept.logs.values
    write {
      database.sharkWeekDao().deleteAll()
      database.daySymptomDao().deleteAll()
      database.dayLogDao().deleteAll()
      database.notStartDao().deleteAll()
      database.sharkWeekDao().insert(kept.sharkWeeks.map { SharkWeekEntity(it.start, it.end) })
      database.dayLogDao().insert(logs.map { it.toEntity() })
      database.daySymptomDao().insert(logs.flatMap { it.toSymptomEntities() })
      database.notStartDao().insert(kept.notStart.map(::NotStartEntity))
    }
  }

  override suspend fun deleteEverything() = replaceAll(History())

  /**
   * One transaction that holds the write lock from its start, so that what it reads cannot change
   * before it writes. The observers of [history] are told even when the caller is cancelled just
   * after the change was kept; Room on its own would then leave them behind.
   */
  private suspend fun write(change: suspend () -> Unit) {
    try {
      database.withWriteTransaction { change() }
    } finally {
      database.invalidationTracker.refreshAsync()
    }
  }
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
