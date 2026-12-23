package dev.alinanova.tidalwatch.core.tips

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.predict.day
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The summary leaves the phone, so what stays out of it matters. */
class BuildSummaryTest {
  private val today = day("2025-06-15")
  private val note = "invented note"
  private val history =
      History(
          logs = mapOf(today to DayLog(today, flow = null, symptoms = emptyList(), note = note))
      )

  @Test
  fun notesAreLeftOutUnlessAskedFor() {
    assertFalse(note in buildSummary(history, Settings(), today))
    assertTrue(note in buildSummary(history, Settings(includeNotes = true), today))
  }
}
