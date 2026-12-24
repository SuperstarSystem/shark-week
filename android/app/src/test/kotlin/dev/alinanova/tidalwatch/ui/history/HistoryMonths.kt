package dev.alinanova.tidalwatch.ui.history

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.ui.common.firstDayOfWeek
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** The made-up day every History test and picture is drawn on, a Wednesday. */
internal val HISTORY_TODAY: LocalDate = LocalDate.of(2024, 3, 20)

private fun date(text: String) = LocalDate.parse(text)

private fun week(start: String, end: String? = null) = SharkWeek(date(start), end?.let(::date))

private fun log(
    day: String,
    flow: FlowLevel? = null,
    symptoms: List<String> = emptyList(),
    note: String = "",
) = date(day) to DayLog(date(day), flow, symptoms, note)

internal fun historyStateOf(
    history: History,
    month: YearMonth = YearMonth.from(HISTORY_TODAY),
    today: LocalDate = HISTORY_TODAY,
    sheetKey: String? = null,
    // The tests and pictures are drawn in US English.
    firstDay: DayOfWeek = firstDayOfWeek(Locale.US),
): HistoryState = historyState(history, ShownMonth(today, month), sheetKey, firstDay)

/** Made-up histories. */
internal object HistoryMonths {
  val none = History()

  /** Every mark in March: each shade, the dot, today, the fill and the guess on the 29th. */
  val typical =
      History(
          sharkWeeks =
              listOf(
                  week("2024-01-05", "2024-01-09"),
                  week("2024-02-02", "2024-02-06"),
                  week("2024-03-01", "2024-03-06"),
              ),
          logs =
              mapOf(
                  log("2024-03-01", FlowLevel.MEDIUM, listOf("cramps")),
                  log("2024-03-02", FlowLevel.HEAVY),
                  log("2024-03-03", FlowLevel.LIGHT),
                  log("2024-03-04", FlowLevel.SPOTTING),
                  log("2024-03-05", FlowLevel.NONE),
                  log("2024-03-10", symptoms = listOf("headache")),
                  log("2024-03-12", FlowLevel.NONE),
                  log("2024-03-15", FlowLevel.SPOTTING),
                  log("2024-03-20", note = "made up"),
              ),
      )

  /** One day, today, with every mark there is: the starts are 15 days apart, the shortest. */
  val everyMark =
      History(
          sharkWeeks =
              listOf(
                  week("2024-02-19"),
                  week("2024-03-05", "2024-03-20"),
              ),
          logs = mapOf(log("2024-03-20", FlowLevel.HEAVY)),
      )

  val one = History(sharkWeeks = listOf(week("2024-03-02")))

  /** Every wording of a row. */
  val many =
      History(
          sharkWeeks =
              listOf(
                  week("2023-09-20", "2023-09-24"),
                  week("2023-10-18", "2023-10-22"),
                  week("2023-10-19"),
                  week("2023-11-15", "2023-11-15"),
                  week("2023-12-14", "2023-12-19"),
                  week("2024-01-11", "2024-01-15"),
                  week("2024-02-08", "2024-02-13"),
                  week("2024-03-07", "2024-03-11"),
              )
      )
}
