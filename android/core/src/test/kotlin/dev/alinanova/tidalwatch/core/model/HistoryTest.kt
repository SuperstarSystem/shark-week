package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class HistoryTest {
  private val jan = LocalDate.of(2001, 1, 3)
  private val feb = LocalDate.of(2001, 2, 1)
  private val mar = LocalDate.of(2001, 3, 2)

  @Test
  fun isEmptyByDefault() {
    val history = History()

    assertEquals(emptyList<SharkWeek>(), history.sharkWeeks)
    assertEquals(emptyMap<LocalDate, DayLog>(), history.logs)
    assertEquals(emptySet<LocalDate>(), history.notStart)
    assertEquals(emptyList<LocalDate>(), history.starts)
  }

  @Test
  fun sortsSharkWeeksByStart() {
    val history = History(listOf(SharkWeek(mar, null), SharkWeek(jan, null), SharkWeek(feb, null)))

    assertEquals(
        listOf(SharkWeek(jan, null), SharkWeek(feb, null), SharkWeek(mar, null)),
        history.sharkWeeks,
    )
    assertEquals(listOf(jan, feb, mar), history.starts)
  }

  @Test
  fun keepsOneSharkWeekPerStart() {
    val history = History(listOf(SharkWeek(feb, null), SharkWeek(jan, null), SharkWeek(feb, null)))

    assertEquals(listOf(jan, feb), history.starts)
  }

  @Test
  fun lastGivenWinsWhenStartsRepeat() {
    val history =
        History(
            listOf(
                SharkWeek(feb, feb.plusDays(3)),
                SharkWeek(jan, null),
                SharkWeek(feb, feb.plusDays(5)),
                SharkWeek(jan, jan.plusDays(4)),
                SharkWeek(mar, mar.plusDays(2)),
                SharkWeek(mar, null),
            ),
        )

    assertEquals(
        listOf(
            SharkWeek(jan, jan.plusDays(4)),
            SharkWeek(feb, feb.plusDays(5)),
            SharkWeek(mar, null),
        ),
        history.sharkWeeks,
    )
  }

  @Test
  fun keepsLogsAndNotStartDays() {
    val log = DayLog(date = jan, flow = FlowLevel.LIGHT, symptoms = listOf("cramps"), note = "")

    val history = History(logs = mapOf(jan to log), notStart = setOf(feb))

    assertEquals(mapOf(jan to log), history.logs)
    assertEquals(setOf(feb), history.notStart)
  }

  @Test
  fun refusesALogKeptUnderAnotherDate() {
    val log = DayLog(date = jan, flow = FlowLevel.LIGHT, symptoms = emptyList(), note = "")

    val error =
        assertThrows(IllegalArgumentException::class.java) { History(logs = mapOf(feb to log)) }

    assertEquals("A log's map key must be its own date", error.message)
  }

  @Test
  fun doesNotChangeWhenTheGivenCollectionsDo() {
    val sharkWeeks = mutableListOf(SharkWeek(jan, null))
    val logs = mutableMapOf<LocalDate, DayLog>()
    val notStart = mutableSetOf<LocalDate>()
    val history = History(sharkWeeks, logs, notStart)

    sharkWeeks.add(SharkWeek(feb, null))
    logs[mar] = DayLog(date = mar, flow = null, symptoms = emptyList(), note = "")
    notStart.add(mar)

    assertEquals(History(listOf(SharkWeek(jan, null))), history)
  }

  @Test
  fun equalsByValueAfterNormalising() {
    val log = DayLog(date = jan, flow = FlowLevel.HEAVY, symptoms = emptyList(), note = "")
    val one =
        History(listOf(SharkWeek(feb, null), SharkWeek(jan, null)), mapOf(jan to log), setOf(mar))
    val two =
        History(
            listOf(SharkWeek(jan, null), SharkWeek(feb, null), SharkWeek(feb, null)),
            mapOf(jan to log.copy()),
            setOf(mar),
        )

    assertEquals(one, two)
    assertEquals(one.hashCode(), two.hashCode())
  }

  @Test
  fun differsWhenAnyPartDiffers() {
    val log = DayLog(date = jan, flow = FlowLevel.HEAVY, symptoms = emptyList(), note = "")
    val history = History(listOf(SharkWeek(jan, null)), mapOf(jan to log), setOf(mar))

    assertNotEquals(history, History(listOf(SharkWeek(feb, null)), mapOf(jan to log), setOf(mar)))
    assertNotEquals(history, History(listOf(SharkWeek(jan, null)), emptyMap(), setOf(mar)))
    assertNotEquals(history, History(listOf(SharkWeek(jan, null)), mapOf(jan to log), emptySet()))
  }
}
