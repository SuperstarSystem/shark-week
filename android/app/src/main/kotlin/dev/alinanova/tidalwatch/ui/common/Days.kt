package dev.alinanova.tidalwatch.ui.common

import java.time.LocalDate

/** The days a date may be picked from: none after [last], and none before [first] if given. */
internal data class Days(val last: LocalDate, val first: LocalDate? = null) {
  operator fun contains(day: LocalDate) = day <= last && (first == null || day >= first)

  /** The day of [days] nearest to [day]. */
  fun nearest(day: LocalDate): LocalDate = minOf(maxOf(day, first ?: day), last)
}
