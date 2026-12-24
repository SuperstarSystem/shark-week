package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate

/**
 * One shark week. [end] is null when no end was logged. It is kept as given, even if it makes no
 * sense.
 */
data class SharkWeek(
    val start: LocalDate,
    val end: LocalDate?,
)
