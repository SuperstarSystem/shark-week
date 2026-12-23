package dev.alinanova.tidalwatch.core.tide

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.predict.Prediction
import dev.alinanova.tidalwatch.core.predict.predict
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A latest start with no end keeps the tide full for this many days after it. */
private val OPEN_DAYS = 0L..10L

/** This far from the guess, or further, the tide is low. */
private const val CALM_DAYS = 14L

/** Past this many days after the guess, the tide falls back. */
private const val OVERDUE_DAYS = 7L

private const val FULL = 1.0
private const val DUE = 0.9
private const val OVERDUE = 0.3
private const val LOW = 0.1
private const val RISE = 0.8

/** The 3 in the S-shaped curve u * u * (3 - 2u). */
private const val CURVE = 3

/** Without a guess: with flow today or yesterday, and without. */
private const val FLOWING = 0.6
private const val STILL = 0.15

/**
 * The web app's `tideLevel`: how strong the tide background is, from 0 to 1. Calm when shark week
 * is far off, stronger as it nears, and 1 while it is on.
 */
fun tideLevel(history: History, today: LocalDate): Double {
  if (inSharkWeek(history, today)) return FULL
  return when (val prediction = predict(history.starts)) {
    is Prediction.Ok -> approach(ChronoUnit.DAYS.between(today, prediction.next))
    else -> if (flowsAround(history, today)) FLOWING else STILL
  }
}

private fun inSharkWeek(history: History, today: LocalDate): Boolean {
  val latest = history.sharkWeeks.lastOrNull() ?: return false
  val openNow = latest.end == null && ChronoUnit.DAYS.between(latest.start, today) in OPEN_DAYS
  return openNow ||
      history.sharkWeeks.any { it.end != null && today >= it.start && today <= it.end }
}

/** The level [days] days before the guess; negative when the guess has passed. */
private fun approach(days: Long): Double =
    when {
      days >= CALM_DAYS -> LOW
      days < -OVERDUE_DAYS -> OVERDUE
      days <= 0 -> DUE
      else -> {
        // The web app's order of operations, so that the doubles come out the same.
        val u = (CALM_DAYS - days).toDouble() / CALM_DAYS
        LOW + RISE * u * u * (CURVE - 2 * u)
      }
    }

private fun flowsAround(history: History, today: LocalDate): Boolean =
    listOf(today, today.minusDays(1)).any { history.logs[it]?.hasFlow == true }
