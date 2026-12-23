package dev.alinanova.tidalwatch.arch

/*
 * What the architecture rules read. A rule is a list of dotted names that a file must not use.
 * The names are looked for in the code with comments and string contents blanked out, so an
 * import, a name written out in full and an import alias are all found, and prose is not.
 */

const val ROOT_PACKAGE = "dev.alinanova.tidalwatch"

/** One production Kotlin file. */
class SourceFile(
    val path: String,
    val packageName: String,
    private val text: String,
) {
  val name = path.substringAfterLast('/')
  val isCore = "/android/core/src/" in path

  /** True for a file in this package or one below it. */
  fun isUnder(parent: String) = packageName == parent || packageName.startsWith("$parent.")

  /** Every use of a banned name, as "file:line uses name". */
  fun uses(banned: List<BannedName>): List<String> {
    val code = withoutAliases(codeOnly(text))
    val lines = text.lines()
    val hits = banned.flatMap { ban ->
      (ban.pattern.findAll(code) + ban.wildcardImport.findAll(code)).map {
        code.take(it.range.first).count { char -> char == '\n' } to it.value
      }
    }
    return hits
        .distinctBy { it.first }
        .sortedBy { it.first }
        .map { (line, found) ->
          val shown = path.substringAfterLast("/android/")
          "$shown:${line + 1} uses '$found' in: ${lines[line].trim()}"
        }
  }

  /** Puts the real name back wherever an import gave it another one. */
  private fun withoutAliases(code: String): String =
      ALIASED_IMPORT.findAll(code).fold(code) { result, match ->
        val (fullName, alias) = match.destructured
        result.replace(Regex("""(?<![\w.])$alias(?!\w)"""), fullName)
      }

  private companion object {
    val ALIASED_IMPORT = Regex("""\bimport\s+([\w.]+)\s+as\s+(\w+)""")
  }
}

/** A use that a rule forbids: the pattern in the code, and a wildcard import that hides it. */
class BannedName(val pattern: Regex, val wildcardImport: Regex = NOTHING)

private val NOTHING = Regex("""(?!)""")

/**
 * A dotted name such as "java.io" or "LocalDate.now". It also covers whatever is below it, and a
 * "*" stands for the rest of a part: "Clock.system*". Where the name is a class or a member of one,
 * a wildcard import of its parent counts too, as it would bring the name in unseen.
 */
fun bannedName(name: String): BannedName {
  val parts = name.split('.')
  val inCode = parts.joinToString("""\s*(?:\?\.|\.|::)\s*""") { it.replace("*", """\w*""") }
  // "android.util" must not be found inside another qualified name, but a class may be qualified.
  val isPackageName = parts.size > 1 && parts.first().first().isLowerCase()
  val start = if (isPackageName) """(?<![\w.])""" else """(?<!\w)"""
  return BannedName(Regex("""$start$inCode(?!\w)"""), wildcardImportOf(parts))
}

private fun wildcardImportOf(parts: List<String>): Regex {
  val parent = parts.dropLast(1)
  val hidesIt = parent.isNotEmpty() && (parts.last().isClassName() || parent.last().isClassName())
  if (!hidesIt) return NOTHING
  // A parent such as "LocalDate" is a class that may come from any package.
  val anyPackage = if (parent.first().isClassName()) """(?:[\w.]+\.)?""" else ""
  return Regex("""\bimport\s+$anyPackage${parent.joinToString("""\.""")}\.\*""")
}

private fun String.isClassName() = first().isUpperCase()

fun banned(vararg names: String) = names.map(::bannedName)

/** Kotlin's console functions, which need no import. */
val CONSOLE_CALLS =
    BannedName(Regex("""(?<![\w.])(?<!fun )(?:print|println|readLine|readln|readlnOrNull)\s*\("""))

/** The text with comments, string contents and backticks blanked. Line breaks stay. */
fun codeOnly(text: String): String = CodeOnly(text).read()

private class CodeOnly(private val text: String) {
  private val code = StringBuilder(text)
  private var at = 0

  fun read(): String {
    readCode(inTemplate = false)
    return code.toString()
  }

  /** Reads code up to the end of the text, or to the brace that closes a string template. */
  private fun readCode(inTemplate: Boolean) {
    var depth = 0
    while (at < text.length && !(closesTemplate(depth) && inTemplate)) {
      when {
        text.startsWith("//", at) -> blankTo(endOf("\n", at, keep = true))
        text.startsWith("/*", at) -> blankComment()
        text.startsWith(RAW_QUOTE, at) -> readString(RAW_QUOTE, raw = true)
        text[at] == '"' -> readString("\"", raw = false)
        text[at] == '\'' -> blankCharacter()
        text[at] == '`' -> skipBackticks()
        else -> {
          if (text[at] == '{') depth++
          if (text[at] == '}') depth--
          at++
        }
      }
    }
  }

  private fun closesTemplate(depth: Int) = depth == 0 && text[at] == '}'

  /**
   * Blanks a string and reads the code in its templates. An ordinary string also ends at a line
   * break, so that one misread cannot hide the rest of the file.
   */
  private fun readString(quote: String, raw: Boolean) {
    val dollars = templateDollars()
    at += quote.length
    while (isInString(quote, raw)) {
      when {
        !raw && text[at] == '\\' -> blankTo(at + 2)
        text[at] == '$' -> readDollars(dollars)
        else -> blankTo(at + 1)
      }
    }
    // Of a longer run of quotes, the last three close a raw string; the others belong to it.
    while (raw && text.startsWith(quote + '"', at)) blankTo(at + 1)
    if (text.startsWith(quote, at)) at += quote.length
  }

  private fun isInString(quote: String, raw: Boolean) =
      at < text.length && !text.startsWith(quote, at) && (raw || text[at] != '\n')

  /** How many "$" open a template in the string that starts here: one, unless it says more. */
  private fun templateDollars(): Int {
    var first = at
    while (first > 0 && text[first - 1] == '$') first--
    return maxOf(1, at - first)
  }

  /** With "$$" strings, a single "${" is text. Dollars beyond the needed ones are text too. */
  private fun readDollars(needed: Int) {
    var end = at
    while (end < text.length && text[end] == '$') end++
    val opensTemplate = end - at >= needed && text.getOrNull(end) == '{'
    blankTo(end)
    if (opensTemplate) {
      at++
      readCode(inTemplate = true)
      at++
    }
  }

  /** Kotlin block comments nest. */
  private fun blankComment() {
    var depth = 0
    do {
      val step =
          when {
            text.startsWith("/*", at) -> 2.also { depth++ }
            text.startsWith("*/", at) -> 2.also { depth-- }
            else -> 1
          }
      blankTo(at + step)
    } while (depth > 0 && at < text.length)
  }

  private fun blankCharacter() {
    val first = at + 1
    val afterFirst = if (text.getOrNull(first) == '\\') first + 2 else first + 1
    blankTo(endOf("'", afterFirst, keep = false))
  }

  /** A name in backticks is code: only the backticks go. */
  private fun skipBackticks() {
    val end = endOf("`", at + 1, keep = false)
    blankTo(at + 1)
    at = end - 1
    blankTo(end)
  }

  private fun endOf(mark: String, from: Int, keep: Boolean): Int {
    val found = text.indexOf(mark, from)
    return when {
      found < 0 -> text.length
      keep -> found
      else -> found + mark.length
    }
  }

  private fun blankTo(end: Int) {
    while (at < minOf(end, text.length)) {
      if (text[at] != '\n') code[at] = ' '
      at++
    }
  }

  private companion object {
    const val RAW_QUOTE = "\"\"\""
  }
}
