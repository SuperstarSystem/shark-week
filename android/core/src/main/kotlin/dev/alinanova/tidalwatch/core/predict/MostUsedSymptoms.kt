package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.DayLog
import java.time.LocalDate

/**
 * The web app's `mostUsedSymptoms`: the [n] symptoms logged most often, equal counts by name,
 * topped up from [defaults] in their order.
 */
fun mostUsedSymptoms(logs: Map<LocalDate, DayLog>, n: Int, defaults: List<String>): List<String> {
  val counts = logs.values.flatMap { it.symptoms }.groupingBy { it }.eachCount()
  val used =
      counts.entries
          .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
          .map { it.key }
          .take(n)
  val spare = defaults.distinct().filterNot { it in used }
  return used + spare.take(n - used.size)
}
