package dev.alinanova.tidalwatch.wording

import com.lemonappdev.konsist.api.Konsist
import dev.alinanova.tidalwatch.core.tips.TIPS_SYSTEM
import dev.alinanova.tidalwatch.core.wording.NEVER_SHOW_IN_TIPS_SYSTEM
import dev.alinanova.tidalwatch.core.wording.neverShowHits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
  fun `the tips instructions say shark week and name exactly the agreed words`() {
    assertTrue(TIPS_SYSTEM.contains("shark week"))
    assertEquals(NEVER_SHOW_IN_TIPS_SYSTEM.toSet(), neverShowHits(TIPS_SYSTEM).toSet())
  }

  @Test
  fun `the tips instructions are the text the source scan leaves out`() {
    val texts = sourceTexts(ANDROID_DIR)

    assertTrue(texts.any { it.place.startsWith("core/src/main/") })
    assertTrue(texts.none { it.text == TIPS_SYSTEM })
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
