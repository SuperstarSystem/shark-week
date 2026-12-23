package dev.alinanova.tidalwatch.arch

import org.junit.Assert.assertEquals
import org.junit.Test

/** Proves the matching behind the architecture rules on small pieces of source. */
class SourceRulesTest {
  private val names = banned("java.util.Date", "LocalDate.now")

  private fun hits(source: String) =
      SourceFile("/android/app/src/main/kotlin/Sample.kt", "sample", source).uses(names).size

  private fun assertHits(expected: Int, vararg sources: String) {
    for (source in sources) assertEquals(source, expected, hits(source))
  }

  @Test
  fun findsAUse() {
    assertHits(
        1,
        "import java.util.Date",
        "val a = java.util.Date()",
        "import java.util.*",
        "import java.time.LocalDate.*",
        "import java.time.LocalDate as Day\nval a = Day.now()",
        "val a = \"on \${LocalDate.now()}\"",
        "val a = \$\$\"on \$\${LocalDate.now()}\"",
    )
  }

  @Test
  fun skipsProseAndSimilarNames() {
    assertHits(
        0,
        "// java.util.Date",
        "/* outer /* LocalDate.now() */ java.util.Date */",
        "val a = \"java.util.Date\"",
        "val a = \"\"\"LocalDate.now()\"\"\"",
        "import java.util.DateFormat",
        "val a = LocalDate.nowhere()",
    )
  }

  @Test
  fun anOddStringHidesNoCodeAfterIt() {
    val quotes = "\"".repeat(4)
    assertHits(
        1,
        "val a = ${quotes}text$quotes\nval b = LocalDate.now()",
        "val a = ${quotes}text$quotes; val b = LocalDate.now()",
        "val a = \"never closed\nval b = LocalDate.now()",
        "val a = \$\$\"\${\"; val b = LocalDate.now()",
    )
  }
}
