package dev.alinanova.tidalwatch.core.predict

import java.time.LocalDate

/**
 * The web app's `factOfDay`, as a place in a list of [count] facts: the same all day for a given
 * date. [count] must be above 0.
 */
fun factOfDay(date: LocalDate, count: Int): Int {
  // The hash is of the date written as YYYY-MM-DD, kept to 32 bits without a sign.
  val hash = date.toString().fold(0u) { hash, char -> hash * 31u + char.code.toUInt() }
  return (hash % count.toUInt()).toInt()
}
