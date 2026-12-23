package dev.alinanova.tidalwatch.core.predict

import java.time.LocalDate

/** The web app's `factOfDay`: the same pick all day for a given date. [facts] must not be empty. */
fun <T> factOfDay(date: LocalDate, facts: List<T>): T {
    // The hash is of the date written as YYYY-MM-DD, kept to 32 bits without a sign.
    val hash = date.toString().fold(0u) { hash, char -> hash * 31u + char.code.toUInt() }
    return facts[(hash % facts.size.toUInt()).toInt()]
}
