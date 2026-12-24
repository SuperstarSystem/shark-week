package dev.alinanova.tidalwatch.ui.home

import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.predict.Prediction
import dev.alinanova.tidalwatch.core.predict.activeStart
import dev.alinanova.tidalwatch.core.predict.inHeadsUpWindow
import dev.alinanova.tidalwatch.core.predict.mostUsedSymptoms
import dev.alinanova.tidalwatch.core.predict.predict
import dev.alinanova.tidalwatch.core.predict.recentUncovered
import dev.alinanova.tidalwatch.core.predict.symptomHints
import dev.alinanova.tidalwatch.core.predict.symptomHintsAfter
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** This long past the guess, the web app stops guessing. */
private const val LONG_AGO_DAYS = 14

/** The flow chips show when the guess is this near, either way. */
private const val NEAR_DAYS = 3

private const val QUICK_SYMPTOMS = 6

/** The web app's `renderHome`, without the drawing. [sheetKey] is the open sheet, if any. */
internal fun homeState(
    history: History,
    settings: Settings,
    today: LocalDate,
    sheetKey: String?,
): HomeState {
  val prediction = predict(history.starts)
  val active = activeStart(history, today)
  val inWindow = inHeadsUpWindow(prediction, history, settings.headsUpDays, today)
  val hintBefore = symptomHints(history.starts, history.logs).firstOrNull()
  return HomeState(
      today = today,
      status = statusOf(prediction, active, today),
      hintBefore = hintBefore.takeIf { prediction is Prediction.Ok },
      hintAfter = symptomHintsAfter(history.sharkWeeks, history.logs).firstOrNull()?.name,
      headsUp = inWindow,
      startCard = if (active == null) startCardOf(history, today) else null,
      loggedToday = today in history.logs,
      quick = quickCardOf(history, today, prediction, active != null),
      sheet = sheetOf(sheetKey, history),
  )
}

private fun statusOf(prediction: Prediction, active: LocalDate?, today: LocalDate): HomeStatus {
  if (active != null) return HomeStatus.Active(daysBetween(active, today) + 1, active)
  return when (prediction) {
    is Prediction.Ok -> guessStatus(prediction, today)
    is Prediction.NeedMore -> HomeStatus.NeedMore
    Prediction.None -> HomeStatus.NoStart
  }
}

private fun guessStatus(guess: Prediction.Ok, today: LocalDate): HomeStatus {
  val until = daysBetween(today, guess.next)
  return when {
    until < -LONG_AGO_DAYS -> HomeStatus.LongAgo
    until > 0 ->
        HomeStatus.Ahead(
            days = until,
            low = daysBetween(today, guess.low).coerceAtLeast(0),
            high = daysBetween(today, guess.high),
        )
    until == 0 -> HomeStatus.MaybeToday
    else -> HomeStatus.Late
  }
}

/**
 * Which of [count] heads-ups the banner shows: one for each day, so that it does not change each
 * time the screen is drawn.
 */
internal fun headsUpIndex(today: LocalDate, count: Int): Int =
    Math.floorMod(today.toEpochDay(), count.toLong()).toInt()

private fun startCardOf(history: History, today: LocalDate): StartCard? {
  val day = recentUncovered(history, today) ?: return null
  return history.logs[day]?.flow?.let { StartCard(day, it) }
}

private fun quickCardOf(
    history: History,
    today: LocalDate,
    prediction: Prediction,
    active: Boolean,
): QuickCard {
  val log = history.logs[today]
  val near = prediction is Prediction.Ok && abs(daysBetween(today, prediction.next)) <= NEAR_DAYS
  val selected = log?.symptoms.orEmpty()
  val used = mostUsedSymptoms(history.logs, QUICK_SYMPTOMS, DEFAULT_SYMPTOMS)
  return QuickCard(
      // "none" is a flow that was logged: the row stays.
      flows = active || log?.flow != null || near,
      flow = log?.flow,
      symptoms = used + selected.filterNot { it in used },
      selected = selected.toSet(),
  )
}

private fun daysBetween(from: LocalDate, to: LocalDate): Int =
    ChronoUnit.DAYS.between(from, to).toInt()
