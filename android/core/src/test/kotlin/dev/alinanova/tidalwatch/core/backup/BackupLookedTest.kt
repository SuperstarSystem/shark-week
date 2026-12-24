package dev.alinanova.tidalwatch.core.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BackupLookedTest {
  private val read =
      readOk(
          version2(
              sharkWeeks =
                  """[{"start": "2025-03-01", "end": null}, {"start": "2025-04-01", "end": null}]""",
              days = """[{"date": "2025-03-02", "flow": "heavy", "note": "made up words"}]""",
          )
      )

  @Test
  fun theSummaryCountsSharkWeeksAndLoggedDays() {
    assertEquals(BackupSummary(sharkWeeks = 2, loggedDays = 1), backupSummary(read.data))
    assertEquals(BackupSummary(0, 0), backupSummary(readOk(version2()).data))
  }

  @Test
  fun aLookedAtFileSumsItselfUpAndTellsNothingAsText() {
    val holds = BackupLooked.Holds(read.data, read.notes, read.savedOn)

    assertEquals(BackupSummary(2, 1), holds.summary)
    assertEquals("Holds", holds.toString())
  }
}
