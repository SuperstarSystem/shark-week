package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.DayLog
import java.time.LocalDate

/** A made-up date, written as YYYY-MM-DD. */
fun day(text: String): LocalDate = LocalDate.parse(text)

/** A logs map with one entry per pair. A day with no symptom still counts as logged. */
fun logsOf(vararg days: Pair<LocalDate, List<String>>): Map<LocalDate, DayLog> =
    days.associate { (date, symptoms) ->
      date to DayLog(date, flow = null, symptoms = symptoms, note = "")
    }
