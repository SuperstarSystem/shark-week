package dev.alinanova.tidalwatch.core.predict

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PredictTest {
    private val first = day("2001-01-01")

    /** Starts that are the given numbers of days apart. */
    private fun startsWith(vararg gaps: Int): List<LocalDate> =
        gaps.runningFold(first) { start, gap -> start.plusDays(gap.toLong()) }

    private fun ok(vararg gaps: Int): Prediction.Ok = predict(startsWith(*gaps)) as Prediction.Ok

    private fun assertRange(prediction: Prediction.Ok, median: Int, low: Int, high: Int) {
        assertEquals(median, prediction.median)
        assertEquals(prediction.last.plusDays(median.toLong()), prediction.next)
        assertEquals(prediction.last.plusDays(low.toLong()), prediction.low)
        assertEquals(prediction.last.plusDays(high.toLong()), prediction.high)
    }

    @Test
    fun noStartsGivesNone() {
        assertEquals(Prediction.None, predict(emptyList()))
    }

    @Test
    fun oneStartNeedsMore() {
        assertEquals(Prediction.NeedMore(first), predict(listOf(first)))
    }

    @Test
    fun aRepeatedStartIsOneStart() {
        assertEquals(Prediction.NeedMore(first), predict(listOf(first, first, first)))
    }

    @Test
    fun aGapOf14DoesNotCount() {
        assertEquals(Prediction.NeedMore(first.plusDays(14)), predict(startsWith(14)))
    }

    @Test
    fun aGapOf15Counts() {
        assertEquals(listOf(15), ok(15).gaps)
        assertRange(ok(15), median = 15, low = 13, high = 17)
    }

    @Test
    fun aGapOf90Counts() {
        assertEquals(listOf(90), ok(90).gaps)
        assertRange(ok(90), median = 90, low = 88, high = 92)
    }

    @Test
    fun aGapOf91DoesNotCount() {
        assertEquals(Prediction.NeedMore(first.plusDays(91)), predict(startsWith(91)))
    }

    @Test
    fun anOddGapIsSkippedButItsStartCanStillBeTheLast() {
        val prediction = ok(28, 200)

        assertEquals(listOf(28), prediction.gaps)
        assertEquals(first.plusDays(228), prediction.last)
        assertEquals(first.plusDays(256), prediction.next)
    }

    @Test
    fun aMedianEndingInAHalfRoundsUp() {
        assertRange(ok(28, 29), median = 29, low = 27, high = 31)
    }

    @Test
    fun theRangeIsNeverNarrowerThanTwoDaysEitherSide() {
        assertRange(ok(28, 28, 28), median = 28, low = 26, high = 30)
    }

    @Test
    fun theRangeFollowsTheShortestAndLongestRecentGap() {
        assertRange(ok(20, 30, 40), median = 30, low = 20, high = 40)
    }

    @Test
    fun sixGapsAreAllInTheRange() {
        assertRange(ok(45, 28, 28, 28, 28, 28), median = 28, low = 26, high = 45)
    }

    @Test
    fun aSeventhGapPushesTheFirstOutOfTheRange() {
        assertRange(ok(45, 28, 28, 28, 28, 28, 28), median = 28, low = 26, high = 30)
    }

    @Test
    fun theMedianUsesEveryCountedGap() {
        assertRange(ok(20, 20, 20, 20, 20, 20, 20, 40, 40, 40, 40, 40, 40), median = 20, low = 18, high = 40)
    }

    @Test
    fun startsAreSortedAndRepeatsDropped() {
        val starts = startsWith(28, 30, 26)

        assertEquals(predict(starts), predict(starts.reversed() + starts))
        assertEquals(predict(starts), predict(starts.toSet()))
    }

    @Test
    fun theRangeCanCrossAYearEnd() {
        val prediction = predict(listOf(day("2001-11-07"), day("2001-12-05"))) as Prediction.Ok

        assertEquals(day("2002-01-02"), prediction.next)
        assertEquals(day("2001-12-31"), prediction.low)
        assertEquals(day("2002-01-04"), prediction.high)
    }

    @Test
    fun theGuessCanFallOnALeapDay() {
        val prediction = predict(listOf(day("2004-01-04"), day("2004-02-01"))) as Prediction.Ok

        assertEquals(day("2004-02-29"), prediction.next)
        assertEquals(day("2004-02-27"), prediction.low)
        assertEquals(day("2004-03-02"), prediction.high)
    }
}
