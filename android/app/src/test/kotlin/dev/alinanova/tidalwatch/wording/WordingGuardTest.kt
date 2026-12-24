package dev.alinanova.tidalwatch.wording

import com.lemonappdev.konsist.api.Konsist
import dev.alinanova.tidalwatch.core.tips.TIPS_SYSTEM
import dev.alinanova.tidalwatch.core.wording.NEVER_SHOW_IN_TIPS_SYSTEM
import dev.alinanova.tidalwatch.core.wording.neverShowHits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Long enough that a text also found in the tips instructions comes from them. */
private const val LONG_TEXT = 30

/** The wording guard over the app as it is (HANDOFF.md section 2). */
class WordingGuardTest {
  @Test fun `no resource holds a never-show word`() = assertNoNeverShow(resourceTexts(ANDROID_DIR))

  @Test fun `no built-in text of core holds a never-show word`() = assertNoNeverShow(coreTexts())

  @Test
  fun `no string written into the code holds a never-show word`() =
      assertNoNeverShow(sourceTexts(ANDROID_DIR))

  @Test
  fun `no manifest label holds a never-show word`() = assertNoNeverShow(manifestTexts(ANDROID_DIR))

  @Test
  fun `no guarded folder holds a never-show word`() =
      assertNoNeverShow(plainTexts(guardedTextRoots))

  @Test
  fun `the scans read both modules`() {
    val sets = productionSourceSets(ANDROID_DIR).map { it.placeIn(ANDROID_DIR) }
    assertTrue("$sets", sets.containsAll(listOf("app/src/main", "core/src/main")))
    assertTrue("$sets", sets.none { "/src/test" in it })
  }

  @Test
  fun `the scan of the resources reads the strings file`() {
    val places = resourceTexts(ANDROID_DIR).map { it.place }

    assertTrue("$places", places.any { it.startsWith("app/src/main/res/values/strings.xml: ") })
  }

  @Test
  fun `the scan of the resources reads each item of the facts and messages`() {
    val places = resourceTexts(ANDROID_DIR).map { it.place }

    val lists = listOf("heads_up", "checkin_shark", "checkin_other")
    val arrays = listOf("shark_facts") + lists.flatMap { listOf("${it}_titles", "${it}_bodies") }
    for (array in arrays) {
      val first = "app/src/main/res/values/arrays.xml: $array[0]"
      assertTrue("$first in $places", first in places)
    }
  }

  @Test
  fun `the texts of core include its enums and what the summary writes`() {
    val places = coreTexts().map { it.place }

    for (part in listOf("FlowLevel.", "ThemeName.", "CheckinMode.", "buildSummary, ")) {
      assertTrue("$part in $places", places.any { it.startsWith(":core $part") })
    }
  }

  @Test
  fun `the tips instructions say shark week and name exactly the agreed words`() {
    assertTrue(TIPS_SYSTEM.contains("shark week"))
    assertEquals(NEVER_SHOW_IN_TIPS_SYSTEM.toSet(), neverShowHits(TIPS_SYSTEM).toSet())
  }

  @Test
  fun `the tips instructions are the text the source scan leaves out`() {
    val texts = sourceTexts(ANDROID_DIR)

    assertTrue(texts.any { it.place.startsWith("core/src/main/") })
    assertTrue(texts.none { it.text == TIPS_SYSTEM })
    // Nor is a part of it read on its own, as when the literals are not joined as one.
    val parts = texts.filter { it.text.length >= LONG_TEXT && it.text in TIPS_SYSTEM }
    assertEquals(emptyList<GuardedText>(), parts)
  }

  @Test
  fun `every public list of texts in core is read`() {
    val files = Konsist.scopeFromProduction().files.filter { "/android/core/src/" in it.path }
    val named = CORE_TEXT_LISTS.map { it.name }.toSet()

    val properties = files.flatMap { it.properties(includeNested = false) }.map { it.name }
    assertTrue("Konsist found $properties", properties.containsAll(named))
    assertEquals(emptyList<String>(), unnamedTextLists(files, named))
  }
}
