package dev.alinanova.tidalwatch.wording

import com.lemonappdev.konsist.api.Konsist
import dev.alinanova.tidalwatch.core.wording.ENGLISH
import dev.alinanova.tidalwatch.core.wording.NEVER_SHOW
import dev.alinanova.tidalwatch.core.wording.NeverShowList
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SOURCES = "app/src/main/kotlin"

/** Proves that each scan can fail: each is fed planted files or lists that hold a listed word. */
class WordingScansTest {
  @get:Rule val folder = TemporaryFolder()

  private val word = NEVER_SHOW.getValue(ENGLISH).words.first()
  private val head = word.take(3)
  private val tail = word.drop(3)

  // The word with its first letter written as a unicode escape.
  private val escaped = "\\u" + word.first().code.toString(16).padStart(4, '0') + word.drop(1)

  private val dollar = "$"
  private val triple = "\"\"\""

  private fun plant(path: String, content: String) {
    for (module in listOf("app", "core")) {
      File(folder.root, "$module/build.gradle.kts").apply { parentFile?.mkdirs() }.createNewFile()
    }
    File(folder.root, path).apply { parentFile?.mkdirs() }.writeText(content)
  }

  private fun places(texts: List<GuardedText>): List<String> =
      texts.filter { neverShowFailures(listOf(it)).isNotEmpty() }.map { it.place }

  @Test
  fun `a failure names the word, the place and the rule`() {
    val failure = neverShowFailures(listOf(GuardedText("there", "a $word"))).single()

    assertTrue(failure, listOf("\"$word\"", "there", "HANDOFF.md section 2").all { it in failure })
    assertThrows(AssertionError::class.java) {
      assertNoNeverShow(listOf(GuardedText("there", word)))
    }
  }

  @Test
  fun `planted resources are caught`() {
    val strings = "app/src/main/res/values/strings.xml"
    plant(
        strings,
        """
        <resources>
          <!-- $word -->
          <string name="clean">shark week</string>
          <string name="plain">Your $word</string>
          <string name="after_break">Your\n$word</string>
          <string name="unicode">$escaped</string>
          <string name="entity">&#${word.first().code};${word.drop(1)}</string>
          <string name="markup">$head<b>$tail</b></string>
          <string name="quoted">$head"$tail"</string>
          <string name="reference">@string/$word</string>
          <string name="spaced_reference"> @android:string/$word </string>
          <string name="theme_reference">?attr/$word</string>
          <string name="at_home">@home $word</string>
          <string name="at_alone">@ $word</string>
          <string name="styled">?Why <b>$word</b></string>
          <string name="styled_one_name">?<b>$word</b></string>
          <string-array name="array">
            <item>@string/$word</item><item>$word</item><item>@home $word</item>
          </string-array>
          <plurals name="count">
            <item quantity="one">ok</item>
            <item quantity="other">$word</item>
          </plurals>
        </resources>
        """,
    )
    val debug = "app/src/debug/res/xml/shortcuts.xml"
    plant(debug, """<shortcuts><shortcut label="$word" name="$word" /></shortcuts>""")
    plant("app/src/release/res/raw/note.txt", "a\\n$word")
    plant("app/src/test/res/values/strings.xml", """<r><string name="t">$word</string></r>""")

    assertEquals(
        listOf(
            "$debug: $word label",
            "$strings: plain",
            "$strings: after_break",
            "$strings: unicode",
            "$strings: entity",
            "$strings: markup",
            "$strings: quoted",
            "$strings: at_home",
            "$strings: at_alone",
            "$strings: styled",
            "$strings: styled_one_name",
            "$strings: array[1]",
            "$strings: array[2]",
            "$strings: count[other]",
            "app/src/release/res/raw/note.txt",
        ),
        places(resourceTexts(folder.root)),
    )
  }

  /** Lists with made-up words: "pl" wants whole words, "ja" finds them inside others too. */
  private val lists =
      NEVER_SHOW +
          mapOf(
              "pl" to NeverShowList(listOf("zorblat")),
              "ja" to NeverShowList(listOf("vumpix"), wholeWords = false),
              "pt" to NeverShowList(listOf("zorblat")),
              "sr" to NeverShowList(listOf("zorblat")),
              "he" to NeverShowList(listOf("zorblat")),
          )

  private fun strings(folder: String, vararg texts: String) =
      plant(
          "app/src/main/res/$folder/strings.xml",
          texts
              .mapIndexed { index, text -> """<string name="s$index">$text</string>""" }
              .joinToString("", "<resources>", "</resources>"),
      )

  private fun failures() = neverShowFailures(resourceTexts(folder.root), lists)

  private fun failedPlaces() =
      failures().map { it.substringAfter(" at app/src/main/res/").substringBefore(". Rule") }

  @Test
  fun `a folder of a language with no list fails, whatever it holds`() {
    strings("values-xx", "clean")
    strings("values-zz-rAA", "clean", "clean")

    val found = failures()

    assertEquals(2, found.size)
    assertTrue(found[0], "\"xx\"" in found[0] && "values-xx/strings.xml: s0" in found[0])
    assertTrue(found[1], "\"zz\"" in found[1] && "values-zz-rAA/strings.xml: s0" in found[1])
    assertThrows(AssertionError::class.java) { assertNoNeverShow(resourceTexts(folder.root)) }
  }

  @Test
  fun `a folder is read with its language's list and with the English one`() {
    strings("values-pl", "ZORBLAT!", "zorblats", word, "vumpix")
    strings("values-ja", "avumpixes", "zorblat", word, "a$word")
    // Not the language of either list: only the English one is for these.
    strings("values", "zorblat", "vumpix", word)
    strings("values-night", "zorblat", word)
    strings("values-car", "zorblat", word)

    assertEquals(
        listOf(
            "values-car/strings.xml: s1",
            "values-ja/strings.xml: s0",
            "values-ja/strings.xml: s2",
            "values-night/strings.xml: s1",
            "values-pl/strings.xml: s0",
            "values-pl/strings.xml: s2",
            "values/strings.xml: s2",
        ),
        failedPlaces(),
    )
  }

  @Test
  fun `regions, scripts, old codes and network codes lead to the language`() {
    val folders =
        listOf("values-b+sr+Latn", "values-iw", "values-mcc310-mnc004-pl", "values-pt-rBR")
    for (name in folders) strings(name, "zorblat")

    assertEquals(folders.map { "$it/strings.xml: s0" }, failedPlaces())
  }

  @Test
  fun `every kind of resource of a language is read with its list`() {
    val arrays = "app/src/debug/res/values-pl/arrays.xml"
    plant(
        arrays,
        """
        <resources>
          <string-array name="array"><item>ok</item><item>zorblat</item></string-array>
          <plurals name="count"><item quantity="few">zorblat</item></plurals>
        </resources>
        """,
    )
    plant("app/src/main/res/xml-pl/shortcuts.xml", """<shortcuts label="zorblat" />""")
    plant("app/src/main/res/raw-pl/note.txt", "zorblat")

    val places =
        listOf(
            "$arrays: array[1]",
            "$arrays: count[few]",
            "app/src/main/res/raw-pl/note.txt",
            "app/src/main/res/xml-pl/shortcuts.xml: <shortcuts> label",
        )
    assertEquals(places, failures().map { it.substringAfter(" at ").substringBefore(". Rule") })
  }

  @Test
  fun `planted manifest labels are caught`() {
    fun manifest(label: String) =
        """<manifest xmlns:android="http://schemas.android.com/apk/res/android">""" +
            """<application android:label="$label"/></manifest>"""
    plant("app/src/main/AndroidManifest.xml", manifest("@string/$word"))
    plant("app/src/debug/AndroidManifest.xml", manifest("My $word"))
    plant("app/src/release/AndroidManifest.xml", manifest("@home $word"))
    plant("app/src/test/AndroidManifest.xml", manifest(word))

    assertEquals(
        listOf("debug", "release").map {
          "app/src/$it/AndroidManifest.xml: <application> android:label"
        },
        places(manifestTexts(folder.root)),
    )
  }

  @Test
  fun `planted literals are caught`() {
    val source = "$SOURCES/Planted.kt"
    plant(
        source,
        listOf(
                "val plain = \"$word\"",
                "val broken = \"Your\\n$word\"",
                "val unicode = \"$escaped\"",
                "val joined = \"$head\" + // why",
                "    \"$tail\"",
                "val raw = $triple$word$triple",
                "val template = \"$dollar{count}$word\"",
                "val named = \"$dollar{dollar}name $word\"",
                "val inside = \"a $dollar{if (on) \"$word\" else other} b\"",
                "val braces = \"$dollar{list.map { it }} $word\"",
            )
            .joinToString("\n"),
    )

    assertEquals(
        listOf(1, 2, 3, 4, 6, 7, 8, 9, 10).map { "$source:$it" },
        places(sourceTexts(folder.root)),
    )
  }

  @Test
  fun `names, comments and code in templates are not text`() {
    plant(
        "$SOURCES/Clean.kt",
        listOf(
                "// \"$word\"",
                "/* $word */",
                "val $word = 1",
                "val a = \"$dollar$word days\" + \"$dollar{$word.size} more\"",
                "val b = '\"'",
            )
            .joinToString("\n"),
    )

    assertEquals(emptyList<String>(), places(sourceTexts(folder.root)))
  }

  @Test
  fun `a string the reader cannot follow fails the scan`() {
    val cut = "val a = \"$dollar{f { g(\"x\") }} y\""
    val lines = "val a = \"one $dollar{\n  two\n} three\""
    for (code in listOf(cut, lines)) {
      plant("$SOURCES/Deep.kt", code)

      val failure =
          assertThrows(code, IllegalStateException::class.java) {
            sourceTexts(folder.root)
          }
      assertTrue(failure.message.orEmpty(), "$SOURCES/Deep.kt:" in failure.message.orEmpty())
    }
  }

  @Test
  fun `only the tips declaration in core is left out`() {
    val declaration = "const val TIPS_SYSTEM: String =\n    \"$word \" +\n        \"$word\""
    val other = "const val OTHER: String = \"$word\""
    plant("core/src/main/kotlin/Tips.kt", "$declaration\n$other")
    plant("$SOURCES/Copy.kt", declaration)

    assertEquals(
        listOf("$SOURCES/Copy.kt:2", "core/src/main/kotlin/Tips.kt:4"),
        places(sourceTexts(folder.root)),
    )
  }

  @Test
  fun `planted lists are caught`() {
    assertEquals(listOf(":core PLANTED[1]"), places(listTexts("PLANTED", listOf("ok", word))))
  }

  @Test
  fun `a new list of texts in core that is not named is found`() {
    plant(
        "core/src/main/kotlin/NewLists.kt",
        """
        val NAMED: List<String> = listOf("a")
        val NEW_STRINGS: List<String> = listOf("a")
        public val NEW_QUALIFIED: kotlin.collections.List<kotlin.String> = emptyList()
        val INFERRED = listOf("a")
        private val HIDDEN = listOf("a")
        internal val INSIDE: List<String> = listOf("a")
        val OTHER: Int = 1
        """
            .trimIndent(),
    )
    val files = Konsist.scopeFromExternalDirectory(folder.root.absolutePath).files

    assertEquals(
        listOf("NEW_STRINGS", "NEW_QUALIFIED", "INFERRED"),
        unnamedTextLists(files, setOf("NAMED")).map { it.substringBefore(' ') },
    )
  }

  @Test
  fun `planted files in a guarded folder are caught`() {
    plant("store/en/full.txt", "About\n$word")

    val found = places(plainTexts(listOf(File(folder.root, "store"))))

    assertEquals(listOf(File(folder.root, "store/en/full.txt").path), found)
  }

  @Test
  fun `a scan that finds nothing to read fails`() {
    plant("app/src/main/res/values/colors.xml", "<resources/>")
    assertThrows(IllegalStateException::class.java) { resourceTexts(folder.root) }
    assertThrows(IllegalStateException::class.java) { manifestTexts(folder.root) }
    assertThrows(IllegalStateException::class.java) { sourceTexts(folder.root) }
    plant("$SOURCES/NoText.kt", "val a = 1")
    assertThrows(IllegalStateException::class.java) { sourceTexts(folder.root) }
    assertThrows(IllegalStateException::class.java) { plainTexts(listOf(folder.newFolder())) }
    assertThrows(IllegalStateException::class.java) { listTexts("EMPTY", emptyList()) }
  }
}
