package dev.alinanova.tidalwatch.arch

/*
 * What the architecture rules read. A rule is a list of dotted names that a file must not use.
 * The names are looked for in the source with its comments blanked out, so an import, a name
 * written out in full and an import alias are all found. A name inside a string is found too; that
 * is rare, and cheaper than telling strings and code apart.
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
    val code = withoutAliases(withoutComments(text))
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

/** The ways to another app's content. A context hands out the resolver without naming its class. */
val PROVIDER_ACCESS =
    banned("ContentResolver", "contentResolver", "getContentResolver", "DocumentsContract")

/** Kotlin's printing functions, which need no import. On Android they write to Logcat. */
val PRINT_CALLS = consoleCalls("print|println")

/** Printing, and the functions that read from the console. */
val CONSOLE_CALLS = consoleCalls("print|println|readLine|readln|readlnOrNull")

private fun consoleCalls(names: String) =
    BannedName(Regex("""(?<![\w.])(?<!fun )(?:$names)\s*\("""))

private const val QUOTED = """"(?:\\.|[^"\\\n])*""""

/**
 * A comment, or something that may hold the start of a comment and is not one: a raw string, a
 * string (with strings in its templates, one level deep), a character or a name in backticks. The
 * wording guard reads string literals with it too.
 */
internal val COMMENT_OR_LITERAL =
    Regex(
        listOf(
                """(?<comment>//[^\n]*|/\*[\s\S]*?\*/)""",
                "\"\"\"[\\s\\S]*?\"\"\"+",
                """"(?:\\.|\$\{(?:$QUOTED|[^{}"\n])*\}|[^"\\\n])*\"""",
                """'(?:\\[^\n][^'\n]*|[^'\\\n])'""",
                """`[^`\n]*`""",
            )
            .joinToString("|")
    )

/** The text with comments blanked and backticks dropped. Line breaks stay. */
internal fun withoutComments(text: String): String =
    COMMENT_OR_LITERAL.replace(text) { match ->
          if (match.groups["comment"] == null) match.value
          else match.value.replace(Regex("""[^\n]"""), " ")
        }
        .replace("`", "")
