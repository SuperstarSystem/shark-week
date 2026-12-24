package dev.alinanova.tidalwatch

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The version scheme of app/build.gradle.kts. The build script runs its functions over a list of
 * cases and hands the answers over as system properties; a case it does not know has none.
 */
class VersionTest {
  @Test
  fun theCodeIsWorkedOutFromTheName() {
    val expected =
        mapOf(
            "0.0.1" to 1,
            "0.1.0" to 100,
            "0.1.99" to 199,
            "0.2.0" to 200,
            "1.0.0" to 10_000,
            "1.2.3" to 10_203,
            "12.34.56" to 123_456,
        )

    for ((name, code) in expected) assertEquals(name, code.toString(), codeOf(name))
  }

  @Test
  fun anythingElseIsRefused() {
    val refused =
        listOf("0.0.0", "1.0", "1.0.0.0", "v1.0.0", "1.0.0-preview", "01.0.0", "1.02.0") +
            listOf("1.0.03", "1.100.0", "1.0.100", "-1.0.0", "")

    for (name in refused) assertEquals(name, "refused", codeOf(name))
  }

  // The versionName, the repository's v* tags; then a part of what is said about them.
  @Test
  fun aReleaseIsNewAndAboveEveryTag() {
    val expected =
        mapOf(
            "0.2.0;" to "none",
            "0.2.0;v0.1.0" to "none",
            "0.10.0;v0.9.0,v0.1.5" to "none",
            "0.2.0;v0.2.0" to "The tag v0.2.0 exists already",
            "0.2.0;v0.3.0" to "v0.3.0 is not below",
            "0.2.0;v0.1.0,v1.0.0" to "v1.0.0 is not below",
            "0.2.0;vnext" to "vnext is not vMAJOR.MINOR.PATCH",
            "0.2.0;v0.1" to "v0.1 is not vMAJOR.MINOR.PATCH",
        )

    for ((case, part) in expected) {
      val said = System.getProperty("releaseProblem:$case")
      assertTrue("$case: $said", said != null && part in said)
    }
  }

  @Test
  fun belowOneOhOhIsAnAlphaAndSaysSoInTheTitleOnly() {
    val expected =
        mapOf(
            "0.1.0" to "Tidal Watch 0.1.0 (alpha)",
            "0.10.3" to "Tidal Watch 0.10.3 (alpha)",
            "1.0.0" to "Tidal Watch 1.0.0",
            "12.0.1" to "Tidal Watch 12.0.1",
        )

    for ((name, title) in expected) {
      assertEquals(
          name,
          (name.startsWith("0.")).toString(),
          System.getProperty("isPreRelease:$name"),
      )
      assertEquals(name, title, System.getProperty("releaseTitle:$name"))
    }
  }

  @Test
  fun everyBuildCarriesTheCodeOfItsName() {
    val name = versionOf("release", "versionName")
    val code = codeOf(name)

    for (buildType in listOf("debug", "release", "preview")) {
      assertEquals(buildType, code, versionOf(buildType, "versionCode"))
    }
    assertEquals(name, versionOf("debug", "versionName"))
    assertEquals("$name-preview", versionOf("preview", "versionName"))
  }

  private fun codeOf(name: String): String? = System.getProperty("versionCodeOf:$name")

  private fun versionOf(buildType: String, attribute: String): String {
    val path = requireNotNull(System.getProperty("mergedManifest.$buildType")) { buildType }
    val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
    val manifest: Element = factory.newDocumentBuilder().parse(File(path)).documentElement
    return manifest.getAttributeNS("http://schemas.android.com/apk/res/android", attribute)
  }
}
