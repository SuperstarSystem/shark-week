package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

private val DAY = LocalDate.parse("2025-03-04")
private val DATA = BackupData(History(sharkWeeks = listOf(SharkWeek(DAY, null))), Settings())

class BackupMarkTest {
  @Test
  fun `the same data has the same mark`() {
    assertEquals(backupMark(DATA), backupMark(DATA.copy()))
    assertEquals(64, backupMark(DATA).length)
  }

  @Test
  fun `a change to the logs or a setting changes it`() {
    assertNotEquals(backupMark(DATA), backupMark(DATA.copy(history = History())))
    assertNotEquals(backupMark(DATA), backupMark(DATA.copy(settings = Settings(headsUpDays = 5))))
  }

  @Test
  fun `the days of the last reminders do not`() {
    val reminded = DATA.settings.copy(lastNotified = DAY, lastCheckin = DAY)

    assertEquals(backupMark(DATA), backupMark(DATA.copy(settings = reminded)))
  }
}
