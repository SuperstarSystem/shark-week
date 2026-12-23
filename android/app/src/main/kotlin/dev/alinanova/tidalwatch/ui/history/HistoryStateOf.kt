package dev.alinanova.tidalwatch.ui.history

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.predict.Prediction
import dev.alinanova.tidalwatch.core.predict.predict
import dev.alinanova.tidalwatch.core.predict.sharkDays
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The web app's `renderHistory`, without the drawing. [sheetKey] is the open sheet, if any. */
internal fun historyState(history: History, shown: ShownMonth, sheetKey: String?): HistoryState =
    HistoryState(
        today = shown.today,
        month = shown.month,
        // Monday is the first day of the week, and its number is 1.
        blankDays = shown.month.atDay(1).dayOfWeek.value - 1,
        days = monthDays(history, shown),
        past = pastSharkWeeks(history.sharkWeeks),
        sheet = sheetOf(sheetKey, history),
    )

private fun monthDays(history: History, shown: ShownMonth): List<MonthDay> {
  val today = shown.today
  val sharkDays = sharkDays(history, today)
  val guess = (predict(history.starts) as? Prediction.Ok)?.next?.takeIf { it >= today }
  return (1..shown.month.lengthOfMonth()).map {
    val date = shown.month.atDay(it)
    val log = history.logs[date]
    MonthDay(
        date = date,
        sharkWeek = date in sharkDays,
        flow = log?.takeIf { day -> day.hasFlow }?.flow,
        logged = log != null,
        today = date == today,
        guess = date == guess,
        tappable = date <= today,
    )
  }
}

/** Newest first. [weeks] are sorted by start. */
private fun pastSharkWeeks(weeks: List<SharkWeek>): List<PastSharkWeek> =
    weeks
        .mapIndexed { index, week ->
          PastSharkWeek(
              start = week.start,
              end = week.end,
              length = week.end?.let { daysBetween(week.start, it) + 1 },
              daysAfterPrevious =
                  weeks.getOrNull(index - 1)?.let { daysBetween(it.start, week.start) },
          )
        }
        .asReversed()

private fun daysBetween(from: LocalDate, to: LocalDate): Int =
    ChronoUnit.DAYS.between(from, to).toInt()
