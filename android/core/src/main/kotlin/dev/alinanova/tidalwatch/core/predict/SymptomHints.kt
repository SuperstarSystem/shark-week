package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A symptom often logged [offset] days from a shark week: on [hits] of the [seen] times that
 * had anything logged nearby.
 */
data class SymptomHint(
    val name: String,
    val offset: Int,
    val hits: Int,
    val seen: Int,
)

private const val DAYS_BEFORE_START = 4
private const val DAYS_AFTER_END = 5
private const val MIN_HITS = 2

/** An end counts only this many days after its start. */
internal val COUNTED_LENGTH_DAYS = 0L..19L

/** The web app's `symptomHints`: symptoms often logged 1 to 4 days before past starts. */
fun symptomHints(starts: Collection<LocalDate>, logs: Map<LocalDate, DayLog>): List<SymptomHint> =
    hints(starts.distinct(), logs, DAYS_BEFORE_START) { start, offset -> start.minusDays(offset) }

/** The web app's `symptomHintsAfter`: symptoms often logged 1 to 5 days after a shark week ends. */
fun symptomHintsAfter(sharkWeeks: List<SharkWeek>, logs: Map<LocalDate, DayLog>): List<SymptomHint> {
    val ends = sharkWeeks.associateBy { it.start }.values.mapNotNull { week ->
        week.end?.takeIf { ChronoUnit.DAYS.between(week.start, it) in COUNTED_LENGTH_DAYS }
    }
    return hints(ends, logs, DAYS_AFTER_END) { end, offset -> end.plusDays(offset) }
}

/**
 * For each symptom, the offset from 1 to [reach] on which it was logged most often, if that
 * is often enough. [dayAt] gives the day that is so many days from an anchor. Most hits come
 * first, and equal hits go by name (DESIGN.md section 5).
 */
private fun hints(
    anchors: List<LocalDate>,
    logs: Map<LocalDate, DayLog>,
    reach: Int,
    dayAt: (anchor: LocalDate, offset: Long) -> LocalDate,
): List<SymptomHint> {
    // Only anchors with something logged nearby are counted, so that an unlogged month does not
    // count against a symptom. A day with a log but no symptom counts.
    val counted = anchors.filter { anchor -> (1..reach).any { dayAt(anchor, it.toLong()) in logs } }
    val seen = counted.size
    val names = logs.values.flatMapTo(mutableSetOf()) { it.symptoms }
    return names.mapNotNull { name ->
        var best: SymptomHint? = null
        for (offset in 1..reach) {
            val hits = counted.count { logs[dayAt(it, offset.toLong())]?.symptoms?.contains(name) == true }
            val often = hits >= MIN_HITS && hits * 2 >= seen
            // Strictly more, so that the smaller offset wins a tie.
            if (often && hits > (best?.hits ?: 0)) best = SymptomHint(name, offset, hits, seen)
        }
        best
    }.sortedWith(compareByDescending<SymptomHint> { it.hits }.thenBy { it.name })
}
