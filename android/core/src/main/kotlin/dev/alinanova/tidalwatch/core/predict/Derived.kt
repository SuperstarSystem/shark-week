package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.History
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A start with no end is active for this many days after it. */
private val ACTIVE_DAYS = 0L..10L

/** The heads-up window stays open this many days past the guess. */
private const val DAYS_OVERDUE_IN_WINDOW = 3

/**
 * The web app's `activeStart`: the latest start, if it has no end and is at most 10 days old. Any
 * end stops it, also one that makes no sense.
 */
fun activeStart(history: History, today: LocalDate): LocalDate? {
  val latest = history.sharkWeeks.lastOrNull() ?: return null
  val age = ChronoUnit.DAYS.between(latest.start, today)
  return latest.start.takeIf { latest.end == null && age in ACTIVE_DAYS }
}

/**
 * The web app's `sharkDays`: the days that count as shark week. A week with an end that counts runs
 * to that end and the active one runs to `today`. Any other is its start day only.
 */
fun sharkDays(history: History, today: LocalDate): Set<LocalDate> {
  val active = activeStart(history, today)
  return history.sharkWeeks.flatMapTo(mutableSetOf()) { week ->
    val last =
        week.end?.takeIf { ChronoUnit.DAYS.between(week.start, it) in COUNTED_LENGTH_DAYS }
            ?: if (week.start == active) today else week.start
    generateSequence(week.start) { it.plusDays(1) }.takeWhile { it <= last }.asIterable()
  }
}

/**
 * The web app's `inWindow`: from `headsUpDays` before the guess to 3 days after it, and never while
 * a shark week is active.
 */
fun inHeadsUpWindow(
    prediction: Prediction,
    history: History,
    headsUpDays: Int,
    today: LocalDate,
): Boolean {
  if (prediction !is Prediction.Ok || activeStart(history, today) != null) return false
  val until = ChronoUnit.DAYS.between(today, prediction.next)
  return until <= headsUpDays && until >= -DAYS_OVERDUE_IN_WINDOW
}
