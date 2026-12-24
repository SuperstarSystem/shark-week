package dev.alinanova.tidalwatch.core.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AutoBackupTest {
  @Test
  fun theNameOfADayGivesTheDayBack() {
    assertEquals("tidal-watch-auto-2026-01-02.json", autoBackupFileName(day("2026-01-02")))
    assertEquals(day("2026-01-02"), autoBackupDate("tidal-watch-auto-2026-01-02.json"))
    assertEquals(day("2024-02-29"), autoBackupDate("tidal-watch-auto-2024-02-29.json"))
  }

  @Test
  fun noOtherNameIsAnAutomaticBackup() {
    val others =
        listOf(
            "tidal-watch-auto-2026-01-02 (1).json",
            "tidal-watch-auto-2026-01-02.json (1)",
            "tidal-watch-auto-2026-01-02.json.bak",
            "tidal-watch-auto-2026-01-02",
            "Tidal-Watch-Auto-2026-01-02.json",
            "my tidal-watch-auto-2026-01-02.json",
            "tidal-watch-auto-2026-01-02xjson",
            "tidal-watch-auto-2026-02-30.json",
            "tidal-watch-auto-2025-02-29.json",
            "tidal-watch-auto-2026-1-2.json",
            "tidal-watch-auto-+10000-01-02.json",
            "tidal-watch-auto-.json",
            backupFileName(day("2026-01-02")),
            "holiday.json",
            "",
        )
    for (name in others) assertNull(autoBackupDate(name), name)
  }

  @Test
  fun theLimits() {
    assertEquals(5, AUTO_BACKUP_KEEP)
    assertEquals(16_777_216, MAX_BACKUP_BYTES)
  }
}
