package dev.alinanova.tidalwatch.core.predict

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** An end typed for a shark week counts from the start day to 20 days after it. */
private val TYPED_END_DAYS = 0L..20L

/**
 * The web app's rule for an end typed into the range sheet (`askRange`): [end] if it fits [start],
 * and no end otherwise.
 */
fun validEnd(start: LocalDate, end: LocalDate?): LocalDate? = end?.takeIf {
  ChronoUnit.DAYS.between(start, it) in TYPED_END_DAYS
}
