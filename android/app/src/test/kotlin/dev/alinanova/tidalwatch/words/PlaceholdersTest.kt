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

private const val SOME_TEXTS = 100

/** A place in a text that a number or a word fills: `%1$d` is index 1, type `d`. */
private data class Slot(val index: Int, val type: Char) {
  override fun toString() = "%$index\$$type"
}

/** What a text asks for, or what is wrong with it as a format. */
private class Format(val slots: Set<Slot>, val broken: List<String>)

/** The conversions of Java's formatter that a resource may use; `t` and `T` take a letter more. */
private const val CONVERSIONS = "sSdxXofeEgGcCbBhH"

private val SPEC = Regex("""%(?:(\d+)\$)?([-#+ 0,(<]*)(\d+)?(?:\.(\d+))?([tT][a-zA-Z]|[a-zA-Z%])""")

/**
 * The places of [text] and the formats in it that do not parse, such as `%y` or a `%` that ends the
 * text. `%%` and `%n` fill nothing. Places without a number count up, as Java's do.
 */
private fun format(text: String): Format {
  val slots = mutableSetOf<Slot>()
  val broken = mutableListOf<String>()
  var next = 1
  var at = text.indexOf('%')
  while (at >= 0) {
    val found = SPEC.matchAt(text, at)
    val conversion = found?.groupValues?.get(5).orEmpty()
    val fills = conversion.length == 2 || conversion in CONVERSIONS.map { it.toString() }
    val fillsNothing = conversion == "n" || conversion == "%"
    if (found == null || !(fills || fillsNothing)) {
      broken += text.substring(at, minOf(text.length, at + 3))
      at = text.indexOf('%', at + 1)
      continue
    }
    if (fills) {
      val number = found.groupValues[1].toIntOrNull() ?: next++
      val type = if (conversion.length == 2) 't' else conversion[0].lowercaseChar()
      slots += Slot(number, type)
    }
    at = text.indexOf('%', at + found.value.length)
  }
  return Format(slots, broken)
}

/** A `<string>`'s text under "", or a `<plurals>`' forms under their quantities. */
private class Text(val plural: Boolean, val forms: Map<String, String>)

private fun texts(files: List<File>): Map<String, Text> =
    files
        .flatMap { file ->
          val root =
              javax.xml.parsers.DocumentBuilderFactory.newInstance()
                  .newDocumentBuilder()
                  .parse(file)
                  .documentElement
          (0 until root.childNodes.length).map(root.childNodes::item).filterIsInstance<Element>()
        }
        .mapNotNull { element ->
          val name = element.getAttribute("name")
          when (element.tagName) {
            "string" -> name to Text(false, mapOf("" to element.textContent))
            "plurals" -> {
              val items = element.getElementsByTagName("item")
              name to
                  Text(
                      true,
                      (0 until items.length)
                          .map { items.item(it) as Element }
                          .associate { it.getAttribute("quantity") to it.textContent },
                  )
            }
            else -> null
          }
        }
        .toMap()

private fun xmlFiles(values: File): List<File> =
    values.listFiles().orEmpty().filter { it.extension == "xml" }.sorted()

/**
 * One line for each place where [translated] does not keep the placeholders of [english]: a
 * missing, extra or retyped one, or a format that does not parse. In a plural, a form may leave out
 * a number (`%1$d`), as "one day" does, but may add or retype nothing.
 */
private fun placeholderProblems(
    where: String,
    english: Map<String, Text>,
    translated: Map<String, Text>,
): List<String> = translated.flatMap { (name, text) ->
  val base = english[name] ?: return@flatMap emptyList()
  val wanted = base.forms.values.flatMap { format(it).slots }.toSet()
  val wantedIndexes = wanted.associate { it.index to it.type }
  text.forms.flatMap { (quantity, words) ->
    val form = format(words)
    val label = "$where: $name" + if (text.plural) "[$quantity]" else ""
    val found = form.slots.map { it.index }.toSet()
    form.broken.map { "$label: \"$it\" is not a format" } +
        form.slots
            .filter { it !in wanted }
            .map {
              val was = wantedIndexes[it.index]
              if (was == null) "$label: $it is not in the English"
              else "$label: $it was %${it.index}\$$was in the English"
            } +
        wanted
            .filter { it.index !in found && !(text.plural && it.type == 'd') }
            .map { "$label: $it is missing" }
  }
}

/** One line for each English text with a format that does not parse. */
private fun brokenEnglish(english: Map<String, Text>): List<String> =
    english.flatMap { (name, text) ->
      text.forms.flatMap { (quantity, words) ->
        format(words).broken.map { "values: $name[$quantity]: \"$it\" is not a format" }
      }
    }

/** Every problem of the values folders of [res]. */
private fun problems(res: File): List<String> {
  val english = texts(xmlFiles(File(res, "values")))
  return brokenEnglish(english) +
      valuesFolders(res)
          .filter { it.name != "values" }
          .flatMap { placeholderProblems(it.name, english, texts(xmlFiles(it))) }
}

/**
 * A translation has the places of the English text: lint compares those of a `<string>` but not of
 * a `<plurals>` form, and says nothing of a format that does not parse, which stops the app when
 * the text is shown (TRANSLATING.md).
 */
class PlaceholdersTest {
  @get:Rule val folder = TemporaryFolder()

  private fun plant(values: String, xml: String) =
      File(folder.root, "$values/strings.xml")
          .apply { parentFile?.mkdirs() }
          .writeText("<resources>$xml</resources>")

  @Test
  fun `every language keeps the placeholders of the English`() {
    val folders =
        productionSourceSets(ANDROID_DIR).map { File(it, "res") }.filter { it.isDirectory }
    val english = texts(xmlFiles(File(ANDROID_DIR, "app/src/main/res/values")))
    assertTrue(english.size > SOME_TEXTS)
    assertTrue(
        english.values.any { it.plural && format(it.forms.values.first()).slots.isNotEmpty() }
    )

    val wrong = folders.flatMap { res -> problems(res).map { "${res.placeIn(ANDROID_DIR)}/$it" } }
    assertEquals(emptyList<String>(), wrong)
  }

  @Test
  fun `the second language of the tests keeps them too`() {
    val english = texts(xmlFiles(File(ANDROID_DIR, "app/src/main/res/values")))
    val other =
        texts(listOf(File(ANDROID_DIR, "app/src/test/resources/other-language/strings.xml")))
    assertTrue(other.size > 10)
    assertEquals(emptyList<String>(), placeholderProblems("other-language", english, other))
  }

  @Test
  fun `a missing, retyped or extra placeholder and a broken format are found`() {
    plant(
        "values",
        """
        <string name="a">%1${'$'}s and %2${'$'}d</string>
        <string name="b">%1${'$'}s</string>
        <string name="c">%1${'$'}d days</string>
        <string name="d">100%%, %n</string>
        <plurals name="p">
          <item quantity="one">%1${'$'}d day, %2${'$'}s</item>
          <item quantity="other">%1${'$'}d days, %2${'$'}s</item>
        </plurals>
        <plurals name="q">
          <item quantity="one">a day</item>
          <item quantity="other">%1${'$'}d days</item>
        </plurals>
        """
            .trimIndent(),
    )
    plant(
        "values-xx",
        """
        <string name="a">%1${'$'}s</string>
        <string name="b">%1${'$'}d</string>
        <string name="c">%1${'$'}d, %2${'$'}s</string>
        <string name="d">100%% %n</string>
        <plurals name="p">
          <item quantity="one">one day, %2${'$'}s</item>
          <item quantity="few">%1${'$'}d, %2${'$'}s, %3${'$'}d</item>
          <item quantity="other">%1${'$'}d days</item>
        </plurals>
        <plurals name="q">
          <item quantity="one">%1${'$'}d day</item>
          <item quantity="other">%1${'$'}s days</item>
        </plurals>
        """
            .trimIndent(),
    )
    plant("values-yy", """<string name="b">%y and 50 %</string><string name="c">%d</string>""")

    assertEquals(
        listOf(
            "values-xx: a: %2${'$'}d is missing",
            "values-xx: b: %1${'$'}d was %1${'$'}s in the English",
            "values-xx: c: %2${'$'}s is not in the English",
            "values-xx: p[few]: %3${'$'}d is not in the English",
            "values-xx: p[other]: %2${'$'}s is missing",
            "values-xx: q[other]: %1${'$'}s was %1${'$'}d in the English",
            "values-yy: b: \"%y \" is not a format",
            "values-yy: b: \"%\" is not a format",
            "values-yy: b: %1${'$'}s is missing",
        ),
        problems(folder.root),
    )
  }

  @Test
  fun `a broken format in the English is found`() {
    plant("values", """<string name="a">half %y full</string>""")

    assertEquals(listOf("values: a[]: \"%y \" is not a format"), problems(folder.root))
  }
}
