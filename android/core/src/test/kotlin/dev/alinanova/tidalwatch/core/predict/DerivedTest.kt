package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DerivedTest {
    private val start = day("2001-03-01")

    private fun week(start: LocalDate, end: LocalDate? = null) = SharkWeek(start, end)

    private fun history(vararg weeks: SharkWeek) = History(sharkWeeks = weeks.toList())

    /** Every day from the first to the last, both included. */
    private fun days(first: String, last: String): Set<LocalDate> =
        generateSequence(day(first)) { it.plusDays(1) }.takeWhile { it <= day(last) }.toSet()

    @Test
    fun nothingLoggedIsNotActive() {
        assertNull(activeStart(History(), start))
    }

    @Test
    fun aStartWithNoEndIsActiveOnItsOwnDay() {
        assertEquals(start, activeStart(history(week(start)), start))
    }

    @Test
    fun aStartWithNoEndIsStillActiveTenDaysOn() {
        assertEquals(start, activeStart(history(week(start)), start.plusDays(10)))
    }

    @Test
    fun aStartWithNoEndIsNotActiveElevenDaysOn() {
        assertNull(activeStart(history(week(start)), start.plusDays(11)))
    }

    @Test
    fun aStartAfterTodayIsNotActive() {
        assertNull(activeStart(history(week(start)), start.minusDays(1)))
    }

    @Test
    fun aStartWithAnEndIsNotActive() {
        assertNull(activeStart(history(week(start, start.plusDays(4))), start.plusDays(2)))
    }

    @Test
    fun anEndThatDoesNotCountStillStopsItBeingActive() {
        val today = start.plusDays(2)

        assertNull(activeStart(history(week(start, start.minusDays(1))), today))
        assertNull(activeStart(history(week(start, start.plusDays(20))), today))
    }

    @Test
    fun onlyTheLatestStartCanBeActive() {
        val later = week(start.plusDays(3), start.plusDays(5))

        assertNull(activeStart(history(week(start), later), start.plusDays(6)))
        assertEquals(start.plusDays(3), activeStart(history(week(start), week(start.plusDays(3))), start.plusDays(6)))
    }

    @Test
    fun aLaterStartAfterTodayHidesAnEarlierOne() {
        assertNull(activeStart(history(week(start), week(start.plusDays(28))), start.plusDays(2)))
    }

    @Test
    fun nothingLoggedHasNoSharkDays() {
        assertEquals(emptySet<LocalDate>(), sharkDays(History(), start))
    }

    @Test
    fun aClosedWeekCountsFromStartToEnd() {
        val closed = history(week(start, day("2001-03-05")))

        assertEquals(days("2001-03-01", "2001-03-05"), sharkDays(closed, day("2001-06-01")))
    }

    @Test
    fun anEndOnTheStartDayGivesOneDay() {
        assertEquals(setOf(start), sharkDays(history(week(start, start)), start.plusDays(3)))
    }

    @Test
    fun anEndNineteenDaysOnCounts() {
        val long = history(week(start, start.plusDays(19)))

        assertEquals(days("2001-03-01", "2001-03-20"), sharkDays(long, day("2001-06-01")))
    }

    @Test
    fun anActiveWeekCountsUpToToday() {
        assertEquals(days("2001-03-01", "2001-03-04"), sharkDays(history(week(start)), day("2001-03-04")))
    }

    @Test
    fun anEndThatDoesNotCountGivesOnlyTheStartDay() {
        val today = start.plusDays(4)

        for (end in listOf(start.minusDays(1), start.plusDays(20))) {
            assertEquals(setOf(start), sharkDays(history(week(start, end)), today))
        }
    }

    @Test
    fun aStartWithNoEndThatIsNoLongerActiveGivesOnlyItsDay() {
        assertEquals(setOf(start), sharkDays(history(week(start)), start.plusDays(11)))
    }

    @Test
    fun aStartAfterTodayGivesOnlyItsDay() {
        assertEquals(setOf(start), sharkDays(history(week(start)), start.minusDays(5)))
    }

    @Test
    fun sharkDaysTakesEveryWeek() {
        val three = history(
            week(day("2001-12-30"), day("2002-01-02")),
            week(day("2002-01-28")),
            week(day("2002-02-26")),
        )

        assertEquals(
            days("2001-12-30", "2002-01-02") + day("2002-01-28") + days("2002-02-26", "2002-03-02"),
            sharkDays(three, day("2002-03-02")),
        )
    }

    @Test
    fun aClosedWeekCanCrossALeapDay() {
        val leap = history(week(day("2004-02-27"), day("2004-03-01")))

        assertEquals(days("2004-02-27", "2004-03-01"), sharkDays(leap, day("2004-04-01")))
    }

    /** Two closed weeks 28 days apart, so the guess is 28 days after the second. */
    private val regular = history(
        week(start, start.plusDays(4)),
        week(start.plusDays(28), start.plusDays(32)),
    )
    private val guess = start.plusDays(56)

    private fun inWindow(daysBeforeGuess: Long, headsUpDays: Int = 3): Boolean =
        inHeadsUpWindow(predict(regular.starts), regular, headsUpDays, guess.minusDays(daysBeforeGuess))

    @Test
    fun theWindowOpensTheHeadsUpDaysBeforeTheGuess() {
        assertTrue(inWindow(daysBeforeGuess = 3))
        assertFalse(inWindow(daysBeforeGuess = 4))
    }

    @Test
    fun theWindowClosesThreeDaysAfterTheGuess() {
        assertTrue(inWindow(daysBeforeGuess = 0))
        assertTrue(inWindow(daysBeforeGuess = -3))
        assertFalse(inWindow(daysBeforeGuess = -4))
    }

    @Test
    fun theWindowFollowsTheHeadsUpSetting() {
        assertTrue(inWindow(daysBeforeGuess = 7, headsUpDays = 7))
        assertFalse(inWindow(daysBeforeGuess = 8, headsUpDays = 7))
    }

    @Test
    fun thereIsNoWindowWhileAWeekIsActive() {
        val open = history(week(start), week(start.plusDays(28)))
        val prediction = predict(open.starts)
        val today = start.plusDays(36)

        assertFalse(inHeadsUpWindow(prediction, open, headsUpDays = 30, today = today))
        assertTrue(inHeadsUpWindow(prediction, open, headsUpDays = 30, today = start.plusDays(39)))
    }

    @Test
    fun thereIsNoWindowWithoutAGuess() {
        val one = history(week(start))
        val later = start.plusDays(28)

        assertFalse(inHeadsUpWindow(Prediction.None, History(), headsUpDays = 3, today = later))
        assertFalse(inHeadsUpWindow(predict(one.starts), one, headsUpDays = 3, today = later))
    }
}
