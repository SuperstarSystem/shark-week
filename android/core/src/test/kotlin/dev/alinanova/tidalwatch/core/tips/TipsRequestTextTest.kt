package dev.alinanova.tidalwatch.core.tips

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The line that asks for another language; what else is sent is in the golden test. */
class TipsRequestTextTest {
  @Test
  fun aLanguageIsOneLineUnderTheSummary() {
    assertEquals("a\nb\nAnswer in German.", tipsRequestText("a\nb", "", "German"))
  }

  @Test
  fun theLineStaysWithTheSummaryWhenMoreTipsAreAskedFor() {
    val english = tipsRequestText("a", "One.")

    assertEquals(
        english.replaceFirst("a", "a\nAnswer in German."),
        tipsRequestText("a", "One.", "German"),
    )
  }
}
