package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Reading what the user has logged. */
interface LogReads {
  /** Everything logged: the current state when collection begins, then again after each change. */
  val history: Flow<History>

  /**
   * Everything logged, as it is now, read once. It fails with the error when the logs cannot be
   * read, where [history] may wait. Use it inside the queue of saves: a wait there holds up every
   * save, and "Delete everything" too, which may be what would end it.
   */
  suspend fun read(): History
}

/**
 * What the user has logged. A change is kept by the time its function returns, and [history] then
 * emits the new state. A call that changes nothing need not emit.
 *
 * A call that is cancelled may still have kept its change.
 *
 * No function checks that its dates make sense: they are kept as given.
 *
 * The symptoms of a day are kept in the order given, so that they do not move about on the screen.
 * A repeat is dropped and the first one kept. A day with nothing logged ([DayLog.isEmpty]) is not
 * kept. Both hold wherever days come in: [saveDay], [updateDay] and [replaceAll].
 */
interface LogRepository : LogReads {
  /**
   * Keeps [log] as the log of its date, in place of the one before. A log that is empty
   * ([DayLog.isEmpty]) removes the day instead: a stored empty day would count as logged for
   * check-ins and hints. Shark weeks and not-a-start answers stay as they are.
   */
  suspend fun saveDay(log: DayLog)

  /**
   * Keeps what [change] makes of the log of [date], with no other change between reading it and
   * keeping the result, so that two quick taps cannot lose one. Use it to change a part of a day;
   * [saveDay] writes a whole one. [change] is given null when the day is not logged. It must only
   * compute: it may be called more than once. A null or empty result removes the day. A result for
   * another date fails with an [IllegalArgumentException]. If [change] throws, or the call fails,
   * nothing changes.
   */
  suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?)

  /**
   * Removes the log of [date], if there is one. Shark weeks and not-a-start answers stay as they
   * are.
   */
  suspend fun clearDay(date: LocalDate)

  /**
   * Adds a shark week that starts on [date], with no end. If one already starts that day, nothing
   * changes, and it keeps its end.
   */
  suspend fun addStart(date: LocalDate)

  /**
   * Gives the shark week that starts on [start] the end [end], or takes its end away when [end] is
   * null. Nothing changes if no shark week starts that day. The end is not checked: for one typed
   * into the range sheet, the caller applies `validEnd` first.
   */
  suspend fun setEnd(start: LocalDate, end: LocalDate?)

  /**
   * Edits or adds a shark week in one step. The one that starts on [oldStart] is removed, and one
   * from [newStart] to [end] is put in its place. If another shark week already starts on
   * [newStart], its end is replaced with [end], also when [end] is null. A null [oldStart] adds an
   * earlier shark week with its end; an [oldStart] that no shark week has only adds. The end is not
   * checked, as in [setEnd]. Day logs and not-a-start answers stay as they are.
   */
  suspend fun changeSharkWeek(oldStart: LocalDate?, newStart: LocalDate, end: LocalDate?)

  /**
   * Removes the shark week that starts on [start], with its end, if there is one. Day logs and
   * not-a-start answers stay as they are.
   */
  suspend fun removeSharkWeek(start: LocalDate)

  /**
   * Remembers that [dates] were not the start of a shark week, on top of the dates remembered
   * before. Shark weeks and day logs stay as they are.
   */
  suspend fun markNotStart(dates: Collection<LocalDate>)

  /** Replaces all shark weeks, day logs and not-a-start answers with those of [history]. */
  suspend fun replaceAll(history: History)

  /**
   * Removes all shark weeks, day logs and not-a-start answers. "Delete everything" removes more
   * than that: its caller also calls [SettingsRepository.reset] and removes what else is kept on
   * the phone, such as the API key.
   */
  suspend fun deleteEverything()
}
