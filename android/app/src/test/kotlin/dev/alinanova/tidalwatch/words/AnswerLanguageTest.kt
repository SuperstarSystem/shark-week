package dev.alinanova.tidalwatch.words

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the tips request calls the language of the words. */
class AnswerLanguageTest {
  private fun name(tag: String) = englishNameOf(Locale.forLanguageTag(tag))

  @Test
  fun `English in any region is not named`() {
    assertNull(name("en"))
    assertNull(name("en-GB"))
  }

  @Test
  fun `a language alone is named by itself`() {
    assertEquals("German", name("de"))
  }

  @Test
  fun `a script and a region are named too`() {
    assertEquals("Chinese (Traditional)", name("zh-Hant"))
    assertEquals("Chinese (Simplified)", name("zh-Hans"))
    assertEquals("Portuguese (Brazil)", name("pt-BR"))
  }
}
