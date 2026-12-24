package dev.alinanova.tidalwatch.words

import dev.alinanova.tidalwatch.wording.ANDROID_DIR
import dev.alinanova.tidalwatch.wording.placeIn
import dev.alinanova.tidalwatch.wording.productionSourceSets
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * An item's place in a list means the same in every language: a fact is chosen by the date, and a
 * title goes with the body at its place. Lint compares arrays too; this says it outright.
 */
class ArrayLengthsTest {
  @get:Rule val folder = TemporaryFolder()

  /** The number of items of each array in the xml files of [values]. */
  private fun lengths(values: File): Map<String, Int> =
      resourceElements(values)
          .filter { it.tagName == "array" || it.tagName.endsWith("-array") }
          .associate {
            it.getAttribute("name") to it.getElementsByTagName("item").length
          }

  /** One line for each array of a values folder under [res] that is not as long as the English. */
  private fun wrongLengths(res: File): List<String> {
    val english = lengths(File(res, "values"))
    return valuesFolders(res).flatMap { values ->
      lengths(values)
          .filter { (name, length) -> english[name] != length }
          .map { (name, length) -> "${values.name}: $name has $length, not ${english[name]}" }
    }
  }

  @Test
  fun `every language's arrays are as long as the English ones`() {
    val folders =
        productionSourceSets(ANDROID_DIR).map { File(it, "res") }.filter { it.isDirectory }
    val main = File(ANDROID_DIR, "app/src/main/res")
    assertEquals(30, lengths(File(main, "values"))["shark_facts"])

    val wrong = folders.flatMap { res ->
      wrongLengths(res).map { "${res.placeIn(ANDROID_DIR)}/$it" }
    }
    assertEquals(emptyList<String>(), wrong)
  }

  @Test
  fun `an array that is shorter, longer or unknown in English is found`() {
    fun plant(values: String, vararg arrays: Pair<String, Int>) =
        File(folder.root, "$values/arrays.xml")
            .apply { parentFile?.mkdirs() }
            .writeText(
                arrays.joinToString("", "<resources>", "</resources>") { (name, length) ->
                  "<string-array name=\"$name\">${"<item>x</item>".repeat(length)}</string-array>"
                }
            )
    plant("values", "a" to 2, "b" to 2)
    plant("values-xx", "a" to 1, "b" to 2)
    plant("values-yy", "a" to 2, "b" to 3, "c" to 1)

    assertEquals(
        listOf(
            "values-xx: a has 1, not 2",
            "values-yy: b has 3, not 2",
            "values-yy: c has 1, not null",
        ),
        wrongLengths(folder.root),
    )
  }
}
