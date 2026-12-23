package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SymptomHintsTest {
    /** Starts 30 days apart. */
    private val starts = List(7) { day("2001-01-10").plusDays(30L * it) }

    /** The same days as shark weeks that end 5 days after they start. */
    private val weeks = starts.map { SharkWeek(it, it.plusDays(5)) }

    private fun before(start: Int, offset: Int, vararg symptoms: String) =
        starts[start].minusDays(offset.toLong()) to symptoms.toList()

    private fun after(week: Int, offset: Int, vararg symptoms: String) =
        weeks[week].end!!.plusDays(offset.toLong()) to symptoms.toList()

    private fun hintsBefore(count: Int, vararg days: Pair<LocalDate, List<String>>) =
        symptomHints(starts.take(count), logsOf(*days))

    private fun hintsAfter(count: Int, vararg days: Pair<LocalDate, List<String>>) =
        symptomHintsAfter(weeks.take(count), logsOf(*days))

    @Test
    fun nothingLoggedGivesNoHints() {
        assertEquals(emptyList<SymptomHint>(), hintsBefore(3))
        assertEquals(emptyList<SymptomHint>(), hintsAfter(3))
    }

    @Test
    fun twoHitsMakeAHint() {
        val found = hintsBefore(2, before(0, 2, "cramps"), before(1, 2, "cramps"))

        assertEquals(listOf(SymptomHint("cramps", offset = 2, hits = 2, seen = 2)), found)
    }

    @Test
    fun oneHitDoesNot() {
        assertEquals(emptyList<SymptomHint>(), hintsBefore(2, before(0, 2, "cramps"), before(1, 2)))
        assertEquals(emptyList<SymptomHint>(), hintsAfter(2, after(0, 2, "cramps"), after(1, 2)))
    }

    @Test
    fun hitsOnExactlyHalfTheCountedStartsAreEnough() {
        val found = hintsBefore(4, before(0, 2, "cramps"), before(1, 2, "cramps"), before(2, 2), before(3, 2))

        assertEquals(listOf(SymptomHint("cramps", offset = 2, hits = 2, seen = 4)), found)
    }

    @Test
    fun hitsOnJustUnderHalfAreNot() {
        val twoOfFive = hintsBefore(
            5,
            before(0, 2, "cramps"),
            before(1, 2, "cramps"),
            before(2, 2),
            before(3, 2),
            before(4, 2),
        )
        val threeOfSeven = hintsBefore(
            7,
            before(0, 2, "cramps"),
            before(1, 2, "cramps"),
            before(2, 2, "cramps"),
            before(3, 2),
            before(4, 2),
            before(5, 2),
            before(6, 2),
        )

        assertEquals(emptyList<SymptomHint>(), twoOfFive)
        assertEquals(emptyList<SymptomHint>(), threeOfSeven)
    }

    @Test
    fun aStartWithNothingLoggedBeforeItIsNotCounted() {
        val found = hintsBefore(6, before(1, 1, "nausea"), before(4, 1, "nausea"))

        assertEquals(listOf(SymptomHint("nausea", offset = 1, hits = 2, seen = 2)), found)
    }

    @Test
    fun beforeAStartFourDaysCountsAndFiveDoesNot() {
        val four = hintsBefore(2, before(0, 4, "headache"), before(1, 4, "headache"))
        val five = hintsBefore(
            2,
            before(0, 5, "headache"),
            before(1, 5, "headache"),
            before(0, 1),
            before(1, 1),
        )

        assertEquals(listOf(SymptomHint("headache", offset = 4, hits = 2, seen = 2)), four)
        assertEquals(emptyList<SymptomHint>(), five)
    }

    @Test
    fun afterAnEndFiveDaysCountsAndSixDoesNot() {
        val five = hintsAfter(2, after(0, 5, "headache"), after(1, 5, "headache"))
        val six = hintsAfter(
            2,
            after(0, 6, "headache"),
            after(1, 6, "headache"),
            after(0, 1),
            after(1, 1),
        )

        assertEquals(listOf(SymptomHint("headache", offset = 5, hits = 2, seen = 2)), five)
        assertEquals(emptyList<SymptomHint>(), six)
    }

    @Test
    fun theSmallerOffsetWinsATie() {
        val found = hintsBefore(
            3,
            before(0, 3, "cramps"),
            before(1, 3, "cramps"),
            before(1, 1, "cramps"),
            before(2, 1, "cramps"),
        )
        val foundAfter = hintsAfter(
            3,
            after(0, 4, "cramps"),
            after(1, 4, "cramps"),
            after(1, 2, "cramps"),
            after(2, 2, "cramps"),
        )

        assertEquals(listOf(SymptomHint("cramps", offset = 1, hits = 2, seen = 3)), found)
        assertEquals(listOf(SymptomHint("cramps", offset = 2, hits = 2, seen = 3)), foundAfter)
    }

    @Test
    fun aLaterOffsetWithMoreHitsWins() {
        val found = hintsBefore(
            3,
            before(0, 1, "cramps"),
            before(1, 1, "cramps"),
            before(0, 3, "cramps"),
            before(1, 3, "cramps"),
            before(2, 3, "cramps"),
        )

        assertEquals(listOf(SymptomHint("cramps", offset = 3, hits = 3, seen = 3)), found)
    }

    @Test
    fun moreHitsComeFirst() {
        val found = hintsBefore(
            3,
            before(0, 4, "bloating"),
            before(1, 4, "bloating"),
            before(0, 2, "tiredness"),
            before(1, 2, "tiredness"),
            before(2, 2, "tiredness"),
        )

        assertEquals(listOf("tiredness", "bloating"), found.map { it.name })
    }

    @Test
    fun equalHitsGoByNameWhateverOrderTheLogsAreIn() {
        // Built latest day first, and with "tiredness" seen before "cramps".
        val logs = logsOf(
            before(1, 2, "tiredness", "cramps"),
            before(0, 2, "tiredness", "cramps"),
        )
        val logsAfter = logsOf(
            after(1, 2, "tiredness", "cramps"),
            after(0, 2, "tiredness", "cramps"),
        )

        assertEquals(listOf("cramps", "tiredness"), symptomHints(starts.take(2), logs).map { it.name })
        assertEquals(listOf("cramps", "tiredness"), symptomHintsAfter(weeks.take(2), logsAfter).map { it.name })
    }

    @Test
    fun repeatedAndUnsortedStartsCountOnce() {
        val logs = logsOf(before(0, 2, "cramps"), before(1, 2, "cramps"))

        assertEquals(
            listOf(SymptomHint("cramps", offset = 2, hits = 2, seen = 2)),
            symptomHints(listOf(starts[1], starts[0], starts[1], starts[0]), logs),
        )
    }

    @Test
    fun onlyEndsZeroToNineteenDaysAfterTheStartCount() {
        fun hintsWithEnds(length: Long): List<SymptomHint> {
            val ended = starts.take(2).map { SharkWeek(it, it.plusDays(length)) }
            val logs = logsOf(*ended.map { it.end!!.plusDays(1) to listOf("low mood") }.toTypedArray())
            return symptomHintsAfter(ended, logs)
        }
        val hint = listOf(SymptomHint("low mood", offset = 1, hits = 2, seen = 2))

        assertEquals(emptyList<SymptomHint>(), hintsWithEnds(-1))
        assertEquals(hint, hintsWithEnds(0))
        assertEquals(hint, hintsWithEnds(19))
        assertEquals(emptyList<SymptomHint>(), hintsWithEnds(20))
    }

    @Test
    fun aSharkWeekWithNoEndGivesNoAfterHint() {
        val open = starts.take(2).map { SharkWeek(it, null) }
        val logs = logsOf(*starts.take(2).map { it.plusDays(6) to listOf("low mood") }.toTypedArray())

        assertEquals(emptyList<SymptomHint>(), symptomHintsAfter(open, logs))
    }

    @Test
    fun whenAStartRepeatsTheLastSharkWeekGivenWins() {
        val logs = logsOf(after(0, 2, "tiredness"), after(1, 2, "tiredness"))
        val without = starts.take(2).map { SharkWeek(it, null) }
        val found = listOf(SymptomHint("tiredness", offset = 2, hits = 2, seen = 2))

        assertEquals(found, symptomHintsAfter(without + weeks.take(2), logs))
        assertEquals(emptyList<SymptomHint>(), symptomHintsAfter(weeks.take(2) + without, logs))
    }
}
