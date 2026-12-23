package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate

/**
 * Everything logged. [sharkWeeks] is sorted by start and has one entry per start: when two share a
 * start, the last one given wins. Each log is kept under its own date; building one with a log
 * under another date fails.
 */
class History(
    sharkWeeks: List<SharkWeek> = emptyList(),
    logs: Map<LocalDate, DayLog> = emptyMap(),
    notStart: Set<LocalDate> = emptySet(),
) {
  val sharkWeeks: List<SharkWeek> = sharkWeeks.associateBy { it.start }.values.sortedBy { it.start }
  val logs: Map<LocalDate, DayLog> = logs.toMap()

  init {
    require(this.logs.all { (date, log) -> date == log.date }) {
      "A log's map key must be its own date"
    }
  }

  /** Days the user said were not the start of a shark week. */
  val notStart: Set<LocalDate> = notStart.toSet()

  /** The start dates, in order. */
  val starts: List<LocalDate>
    get() = sharkWeeks.map { it.start }

  override fun equals(other: Any?): Boolean =
      this === other ||
          other is History &&
              sharkWeeks == other.sharkWeeks &&
              logs == other.logs &&
              notStart == other.notStart

  override fun hashCode(): Int = listOf(sharkWeeks, logs, notStart).hashCode()
}
