package dev.alinanova.tidalwatch.core.predict

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** The guess for the next shark week. */
sealed interface Prediction {
    /** No start has been logged. */
    data object None : Prediction

    /** No gap between starts counts yet. */
    data class NeedMore(val last: LocalDate) : Prediction

    /**
     * [next] is [median] days after [last], and [low] to [high] is the range around it.
     * [gaps] are the counted gaps in days, oldest first.
     */
    data class Ok(
        val last: LocalDate,
        val median: Int,
        val gaps: List<Int>,
        val next: LocalDate,
        val low: LocalDate,
        val high: LocalDate,
    ) : Prediction
}

/** Gaps outside this are probably missed or mistaken entries. */
private val COUNTED_GAP_DAYS = 15..90
private const val RANGE_GAPS = 6
private const val MIN_SPREAD_DAYS = 2

/** The web app's `predict`. Takes the starts in any order, with repeats. */
fun predict(starts: Collection<LocalDate>): Prediction {
    val sorted = starts.distinct().sorted()
    val last = sorted.lastOrNull() ?: return Prediction.None
    val gaps = sorted.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }
        .filter { it in COUNTED_GAP_DAYS }
    return if (gaps.isEmpty()) Prediction.NeedMore(last) else guess(last, gaps)
}

/** The guess that follows from the counted [gaps], which are not empty. */
private fun guess(last: LocalDate, gaps: List<Int>): Prediction.Ok {
    val median = median(gaps).roundToInt() // a half goes up, as Math.round does
    val recent = gaps.takeLast(RANGE_GAPS)
    val low = minOf(recent.min(), median - MIN_SPREAD_DAYS)
    val high = maxOf(recent.max(), median + MIN_SPREAD_DAYS)
    return Prediction.Ok(
        last = last,
        median = median,
        gaps = gaps,
        next = last.plusDays(median.toLong()),
        low = last.plusDays(low.toLong()),
        high = last.plusDays(high.toLong()),
    )
}

private fun median(values: List<Int>): Double {
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle].toDouble() else (sorted[middle - 1] + sorted[middle]) / 2.0
}
