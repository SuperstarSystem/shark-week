package dev.alinanova.tidalwatch.wording

import dev.alinanova.tidalwatch.arch.COMMENT_OR_LITERAL
import java.io.File

/*
 * Scan 3: the string literals written into the Kotlin sources. They are read with the architecture
 * rules' reader of comments and literals, which is a pattern and not a compiler. Where it cannot
 * follow a string (a template too deep for it, mostly) the scan fails rather than skip it.
 *
 * It reads what is written, not what runs. It does not see text put together from variables, calls,
 * characters or templates, or changed afterwards (replace, format, trimMargin, joinToString, a
 * change of case), nor literals joined by anything but a bare "+", such as ones in brackets. The
 * scan of the screens sees what of that is drawn.
 */

private val PLUS = Regex("""\s*\+\s*""")

/** The one declaration that is not scanned: it names the words in order to forbid them. */
private val TIPS_DECLARATION =
    Regex("""(?<![^\n])const val TIPS_SYSTEM\s*(?::\s*String\s*)?=\s*\z""")

/** Scan 3: every string literal in every Kotlin file of every source set that is not a test. */
fun sourceTexts(androidDir: File): List<GuardedText> {
  val files =
      productionSourceSets(androidDir).flatMap { set ->
        set.walk().filter { it.extension == "kt" }.sorted().toList()
      }
  check(files.isNotEmpty()) { "No Kotlin sources under $androidDir" }
  val texts = files.flatMap { file ->
    val path = file.placeIn(androidDir)
    KotlinReader(path, isCore = path.startsWith("core/")).read(file.readText(), firstLine = 1)
  }
  check(texts.isNotEmpty()) { "No string literals in the sources under $androidDir" }
  return texts
}

private class KotlinReader(private val path: String, private val isCore: Boolean) {
  /** The literals of [code], those joined with "+" read as one text. */
  fun read(code: String, firstLine: Int): List<GuardedText> {
    fun line(at: Int) = firstLine + code.take(at).count { it == '\n' }
    val tokens = COMMENT_OR_LITERAL.findAll(code).toList()
    val bare = blanked(code, tokens)
    // A quote that is left over belongs to a string the reader did not take as one.
    val stray = bare.indexOf('"')
    if (stray >= 0) cannotRead(line(stray))

    val chains = mutableListOf<MutableList<MatchResult>>()
    for (literal in tokens.filter { it.value.startsWith('"') }) {
      val last = chains.lastOrNull()
      fun gap(from: MatchResult) = bare.substring(from.range.last + 1, literal.range.first)
      if (last != null && PLUS.matches(gap(last.last()))) last.add(literal)
      else chains.add(mutableListOf(literal))
    }

    return chains
        .filterNot { isCore && TIPS_DECLARATION.containsMatchIn(bare.take(it[0].range.first)) }
        .flatMap { chain ->
          val start = line(chain[0].range.first)
          val inTemplates = mutableListOf<GuardedText>()
          val text =
              chain.joinToString("") { literal ->
                val dollars = code.take(literal.range.first).takeLastWhile { it == '$' }.length
                decode(literal.value, maxOf(dollars, 1), line(literal.range.first), inTemplates)
              }
          listOf(GuardedText("$path:$start", text)) + inTemplates
        }
  }

  /**
   * The text of one [literal]: escapes decoded, and each template replaced by a space. The literals
   * inside a template are added to [inTemplates]. A template is marked by [dollars] dollar signs.
   */
  private fun decode(
      literal: String,
      dollars: Int,
      line: Int,
      inTemplates: MutableList<GuardedText>,
  ): String {
    val raw = literal.startsWith("\"\"\"")
    val quotes = if (raw) 3 else 1
    val body = literal.substring(quotes, literal.length - quotes)
    val out = StringBuilder()
    var at = 0
    while (at < body.length) {
      var run = 0
      while (body.getOrNull(at + run) == '$') run++
      val next = body.getOrNull(at + run)
      val marked = run >= dollars
      val named = next != null && (next.isLetter() || next in "_`")
      if (marked && next == '{') {
        val open = at + run
        val templateLine = line + body.take(open).count { it == '\n' }
        val close = closingBrace(body, open) ?: cannotRead(templateLine)
        inTemplates += read(body.substring(open + 1, close), templateLine)
        out.append("$".repeat(run - dollars)).append(' ')
        at = close + 1
      } else if (marked && named) {
        out.append("$".repeat(run - dollars)).append(' ')
        at = afterName(body, at + run)
      } else if (run > 0) {
        out.append("$".repeat(run))
        at += run
      } else {
        val (char, length) =
            if (!raw && body[at] == '\\') escapeAt(body, at) else body[at].toString() to 1
        out.append(char)
        at += length
      }
    }
    return out.toString()
  }

  private fun cannotRead(line: Int): Nothing =
      error(
          "$path:$line: the wording guard cannot read a string here, so it cannot check it. " +
              "Take the inner string out of the template into a value of its own."
      )
}

/** The code with every comment and literal blanked. Line breaks stay. */
private fun blanked(code: String, tokens: List<MatchResult>): String {
  val out = StringBuilder(code)
  for (token in tokens) {
    for (at in token.range) if (out[at] != '\n') out.setCharAt(at, ' ')
  }
  return out.toString()
}

/** Where the brace at [open] is closed, braces in comments and literals not counted. */
private fun closingBrace(code: String, open: Int): Int? {
  var depth = 0
  var at = open
  var close: Int? = null
  while (close == null && at < code.length) {
    val token = COMMENT_OR_LITERAL.matchAt(code, at)
    if (token == null) {
      if (code[at] == '{') depth++
      if (code[at] == '}' && --depth == 0) close = at
      at++
    } else {
      at = token.range.last + 1
    }
  }
  return close
}

/** The place after the name, plain or in backticks, that starts at [from]. */
private fun afterName(text: String, from: Int): Int {
  if (text[from] == '`')
      return text.indexOf('`', from + 1).let { if (it < 0) text.length else it + 1 }
  var at = from
  while (at < text.length && (text[at].isLetterOrDigit() || text[at] == '_')) at++
  return at
}
