package dev.alinanova.tidalwatch.words

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** Lint does not miss a folder's words_language, so this does. */
class WordsLanguageTest {
  @Test
  fun `every folder with words names its own language`() {
    val folders =
        File("src/main/res").listFiles().orEmpty().filter {
          it.name.startsWith("values") && File(it, "strings.xml").exists()
        }
    val named = folders.associate { folder ->
      val file = File(folder, "donottranslate.xml")
      val text = if (file.exists()) file.readText() else ""
      folder.name to Regex("""name="words_language">([^<]*)<""").find(text)?.groupValues?.get(1)
    }

    // values-pt-rBR is pt-BR, values-b+sr+Latn is sr-Latn, and the folder with no qualifier is the
    // English.
    val expected = folders.associate { folder ->
      val qualifier = folder.name.removePrefix("values").removePrefix("-")
      val tag = qualifier.removePrefix("b+").replace('+', '-').replace("-r", "-").ifEmpty { "en" }
      folder.name to Locale.forLanguageTag(tag).toLanguageTag()
    }
    assertEquals(expected, named)
  }
}
