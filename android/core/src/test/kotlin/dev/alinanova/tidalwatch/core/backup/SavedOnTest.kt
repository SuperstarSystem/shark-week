package dev.alinanova.tidalwatch.core.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The day a file says it was saved. */
class SavedOnTest {
  private fun file(savedOn: String): String =
      version2().replace(""""savedOn": "2025-05-01",""", savedOn)

  @Test
  fun aFileOfThisAppSaysWhenItWasSaved() {
    assertEquals(day("2025-05-01"), readOk(version2()).savedOn)
  }

  @Test
  fun aMissingOrBrokenDayIsLeftOutWithoutANote() {
    val broken =
        listOf("null", "7", "true", "[]", "{}", "\"\"", "\"soon\"", "\"2025-02-30\"").map {
          """"savedOn": $it,"""
        }
    for (savedOn in broken + "") {
      val read = readOk(file(savedOn))

      assertNull(read.savedOn, savedOn)
      assertEquals(emptyList<BackupNote>(), read.notes, savedOn)
    }
  }

  @Test
  fun aWebAppFileNeverSays() {
    assertNull(readOk(version1()).savedOn)
    assertNull(readOk(version1().replaceFirst("{", """{"savedOn": "2025-05-01", """)).savedOn)
  }
}
