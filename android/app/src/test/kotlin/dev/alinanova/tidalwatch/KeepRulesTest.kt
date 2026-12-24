package dev.alinanova.tidalwatch

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shrinker rules of every source set: each says why it is there, and none undoes shrinking. */
class KeepRulesTest {
  private class Rule(val file: String, val commented: Boolean, val text: String)

  @Test
  fun everyRuleHasACommentDirectlyAboveIt() {
    assertEquals(emptyList<String>(), rules().filterNot { it.commented }.map(::describe))
  }

  @Test
  fun noRuleKeepsEverythingOrSilencesEverything() {
    val tooWide = rules().filter { rule -> FORBIDDEN.any { it.containsMatchIn(rule.text) } }

    assertEquals(emptyList<String>(), tooWide.map(::describe))
  }

  private fun describe(rule: Rule) = "${rule.file}: ${rule.text}"

  // A rule starts with a dash and runs on until its braces close.
  private fun rules(): List<Rule> {
    // Unit tests run in the module's own directory.
    val files =
        File("src").listFiles().orEmpty().flatMap {
          File(it, "keepRules").walk().filter(File::isFile).toList()
        }
    assertTrue("No rule file found", files.isNotEmpty())
    return files.flatMap { file ->
      val lines = file.readLines().map(String::trim)
      lines.indices
          .filter { lines[it].startsWith("-") }
          .map { start ->
            var open = 0
            var end = start
            while (end < lines.size) {
              val code = lines[end].substringBefore('#')
              open += code.count { it == '{' } - code.count { it == '}' }
              if (open <= 0) break
              end++
            }
            val text =
                lines
                    .subList(start, minOf(end + 1, lines.size))
                    .joinToString(" ") { it.substringBefore('#') }
                    .trim()
            Rule(file.path, start > 0 && lines[start - 1].startsWith("#"), text)
          }
    }
  }

  private companion object {
    val FORBIDDEN =
        listOf(
            // Any kind of -keep for a class named by stars alone.
            Regex("""^-keep\S*\s.*\b(class|interface|enum)\s+[*.]+(\s|\{|$)"""),
            Regex("""^-(dontobfuscate|dontoptimize|dontshrink|ignorewarnings)\b"""),
            // With no class named, or stars alone, every warning is silenced.
            Regex("""^-dontwarn(\s*$|(.*[\s,])?[*.]+(\s|,|$))"""),
        )
  }
}
