package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LoadedSettingsTest {
  private val early = day("2025-03-01")
  private val late = day("2025-04-01")

  private fun marks(of: Settings) = of.lastNotified to of.lastCheckin

  private fun both(notified: String?, checkin: String?) =
      Settings(lastNotified = notified?.let(::day), lastCheckin = checkin?.let(::day))

  @Test
  fun `the later day is kept, whichever side has it`() {
    val phone = Settings(lastNotified = late, lastCheckin = early)
    val file = Settings(lastNotified = early, lastCheckin = late)

    assertEquals(late to late, marks(loadedSettings(file, phone)))
    assertEquals(late to late, marks(loadedSettings(phone, file)))
  }

  @Test
  fun `no day is the earliest`() {
    val some = both("2025-03-01", "2025-04-01")

    assertEquals(marks(some), marks(loadedSettings(Settings(), some)))
    assertEquals(marks(some), marks(loadedSettings(some, Settings())))
    assertEquals(null to null, marks(loadedSettings(Settings(), Settings())))
  }

  @Test
  fun `everything else is the file's`() {
    val phone = Settings(headsUpDays = 1, gear = listOf("cup"), theme = ThemeName.OCEAN)
    val file = Settings(headsUpDays = 6, remindersOn = true, tide = false)

    assertEquals(file, loadedSettings(file, phone))
  }
}
