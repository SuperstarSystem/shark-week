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
  fun skipsCommentsAndSimilarNames() {
    assertHits(
        0,
        "// java.util.Date",
        "/* java.util.Date\n * LocalDate.now() */",
        "val a = 1 // LocalDate.now()",
        "val a = '\"' // LocalDate.now()",
        "val a = \"\${f(\"x\")}\" // LocalDate.now()",
        "import java.util.DateFormat",
        "val a = LocalDate.nowhere()",
    )
  }

  @Test
  fun aCommentMarkInAStringHidesNoCodeAfterIt() {
    val raw = "\"\"\""
    assertHits(
        1,
        "val a = \"https://example.org\"; val b = LocalDate.now()",
        "val a = \"/*\"\nval b = LocalDate.now() /* */",
        "val a = \"\${f(\"//\")}\"; val b = LocalDate.now()",
        "val a = $raw/*$raw\nval b = LocalDate.now() /* */",
        "val a = '\"'; val c = \"//\"; val b = LocalDate.now()",
        "fun `a // b`() = LocalDate.now()",
        "val a = \"never closed\nval b = LocalDate.now()",
    )
  }

  @Test
  fun findsEveryWayToAProvider() {
    fun found(source: String) =
        SourceFile("/android/app/src/main/kotlin/Sample.kt", "sample", source)
            .uses(PROVIDER_ACCESS)
            .size

    val uses =
        listOf(
            "import android.content.ContentResolver",
            "val a = context.contentResolver.openInputStream(uri)",
            "val a = context.getContentResolver()",
            "import android.provider.DocumentsContract as Docs",
            "val a = android.provider.DocumentsContract.getTreeDocumentId(uri)",
        )
    for (source in uses) assertEquals(source, 1, found(source))
    assertEquals(0, found("// ContentResolver\nval a = MyContentResolverLike()"))
  }

  /** False alarms that are accepted: the alternative is a lexer. */
  @Test
  fun aNameInAStringOrAfterANestedCommentCounts() {
    assertHits(
        1,
        "val a = \"java.util.Date\"",
        "/* outer /* inner */ java.util.Date */",
    )
  }
}
