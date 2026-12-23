package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.History
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A start covers the flow days this many days from it: 3 before to 12 after. */
private val COVERED_DAYS = -3L..12L

/** Today and the 3 days before. */
private const val RECENT_DAYS = 4

private fun History.hasFlow(day: LocalDate): Boolean = logs[day]?.hasFlow == true

/**
 * The web app's `uncoveredFlowDay`: a day with flow that no logged shark week covers and that
 * was not said to be no start.
 */
fun uncoveredFlowDay(history: History, day: LocalDate): Boolean =
    history.hasFlow(day) &&
        history.starts.none { ChronoUnit.DAYS.between(it, day) in COVERED_DAYS } &&
        day !in history.notStart

/** The web app's `runStart`: the first day of the run of flow days that ends at `day`. */
fun runStart(history: History, day: LocalDate): LocalDate {
    var first = day
    while (history.hasFlow(first.minusDays(1))) first = first.minusDays(1)
    return first
}

/** The web app's `recentUncovered`: the latest uncovered flow day of the last 4 days. */
fun recentUncovered(history: History, today: LocalDate): LocalDate? =
    (0 until RECENT_DAYS)
        .map { today.minusDays(it.toLong()) }
        .firstOrNull { uncoveredFlowDay(history, it) }
