package dev.alinanova.tidalwatch.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SettingsTest {
  @Test
  fun takesHeadsUpDaysFromOneToSeven() {
    assertEquals(1, Settings(headsUpDays = 1).headsUpDays)
    assertEquals(7, Settings(headsUpDays = 7).headsUpDays)
  }

  @Test
  fun refusesHeadsUpDaysOutOfRange() {
    assertThrows(IllegalArgumentException::class.java) { Settings(headsUpDays = 0) }
    assertThrows(IllegalArgumentException::class.java) { Settings(headsUpDays = 8) }
    assertThrows(IllegalArgumentException::class.java) { Settings().copy(headsUpDays = 8) }
  }

  @Test
  fun pullsHeadsUpDaysIntoRange() {
    val pulled =
        listOf(Int.MIN_VALUE, 0, 1, 5, 7, 8, Int.MAX_VALUE).map {
          Settings().withHeadsUpDays(it).headsUpDays
        }

    assertEquals(listOf(1, 1, 1, 5, 7, 7, 7), pulled)
  }

  @Test
  fun changingHeadsUpDaysKeepsTheRest() {
    val settings = Settings(remindersOn = true, gear = listOf("binder"), tide = false)

    assertEquals(settings.copy(headsUpDays = 5), settings.withHeadsUpDays(5))
  }
}
