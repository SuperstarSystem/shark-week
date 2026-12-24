package dev.alinanova.tidalwatch.ui.log

import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import java.time.LocalDate

/** What Log shows. */
data class LogState(
    /** The day being logged: today, or an earlier one that was picked. */
    val day: LocalDate,
    val today: LocalDate,
    val flow: FlowLevel?,
    /** The chips of "How it feels": the built-in symptoms, then the user's own. */
    val symptoms: List<String>,
    val selected: Set<String>,
    /** The note as it is stored, or as it is being typed. */
    val note: String,
    /** The "did shark week start?" sheet, when it is open. */
    val question: StartedQuestion?,
    /** True when the note as shown could not be saved. */
    val noteUnkept: Boolean = false,
)

/** Today, and the day Log is on. */
internal data class ShownDays(val today: LocalDate, val shown: LocalDate)
