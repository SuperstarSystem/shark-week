package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate

// Made-up days that the log cases start from.

internal val MARCH_1: LocalDate = LocalDate.parse("2026-03-01")
internal val MARCH_5: LocalDate = LocalDate.parse("2026-03-05")
internal val MARCH_6: LocalDate = LocalDate.parse("2026-03-06")
internal val APRIL_2: LocalDate = LocalDate.parse("2026-04-02")

/** Its symptoms are not in alphabetical order, so that sorting them shows. */
internal val LOGGED =
    DayLog(MARCH_1, FlowLevel.LIGHT, listOf("tired", "cramps"), "a \"note\"\nof two lines 🌊")

internal val ENDED = SharkWeek(MARCH_1, MARCH_5)
internal val OPEN = SharkWeek(APRIL_2, null)

/** Two shark weeks, one with an end, a logged day and a not-a-start answer. */
internal val SOME = some()

/** [SOME] with the parts that are named changed. */
internal fun some(
    sharkWeeks: List<SharkWeek> = listOf(ENDED, OPEN),
    logs: List<DayLog> = listOf(LOGGED),
    notStart: Set<LocalDate> = setOf(MARCH_6),
): History = History(sharkWeeks, logs.associateBy { it.date }, notStart)
