package dev.alinanova.tidalwatch.words

import dev.alinanova.tidalwatch.wording.ANDROID_DIR
import dev.alinanova.tidalwatch.wording.placeIn
import dev.alinanova.tidalwatch.wording.productionSourceSets
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element
import org.w3c.dom.Node

private const val SOME_STRINGS = 200

/** Every word to translate has a comment above it for the translator (TRANSLATING.md). */
class TranslatorNotesTest {
  @get:Rule val folder = TemporaryFolder()

  private fun words(res: File): List<Element> =
      resourceElements(File(res, "values")).filter {
        it.tagName == "string" || it.tagName == "plurals" || it.tagName.endsWith("-array")
      }

  private fun Element.hasNote(): Boolean {
    val before =
        generateSequence(previousSibling) { it.previousSibling }
            .firstOrNull { it.nodeType != Node.TEXT_NODE || it.textContent.isNotBlank() }
    return before?.nodeType == Node.COMMENT_NODE && before.textContent.isNotBlank()
  }

  private fun withoutNote(res: File): List<String> =
      words(res).filterNot { it.hasNote() }.map { it.getAttribute("name") }

  @Test
  fun `every string, plural and array has a comment above it`() {
    val folders =
        productionSourceSets(ANDROID_DIR).map { File(it, "res") }.filter { it.isDirectory }
    assertTrue(folders.sumOf { words(it).size } > SOME_STRINGS)

    val missing = folders.flatMap { res ->
      withoutNote(res).map { "${res.placeIn(ANDROID_DIR)}: $it" }
    }
    assertEquals(emptyList<String>(), missing)
  }

  @Test
  fun `a resource without a comment of its own is found`() {
    File(folder.root, "values/strings.xml")
        .apply { parentFile?.mkdirs() }
        .writeText(
            """
            <resources>
              <string name="bare">x</string>
              <!-- Where it shows. -->
              <string name="noted">x</string>
              <string name="second">A comment is for one only.</string>
              <!-- -->
              <plurals name="empty"><item quantity="other">x</item></plurals>
              <!-- Where it shows. -->

              <string-array name="spaced"><item>x</item></string-array>
              <string-array name="listed"><item>x</item></string-array>
            </resources>
            """
                .trimIndent()
        )

    assertEquals(listOf("bare", "second", "empty", "listed"), withoutNote(folder.root))
  }
}
