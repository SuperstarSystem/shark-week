package dev.alinanova.tidalwatch.wording

import dev.alinanova.tidalwatch.core.wording.neverShowHits
import java.io.File
import org.junit.Assert.fail

/** A text the app can show. [place] says where it was found, for the person who has to look. */
data class GuardedText(val place: String, val text: String)

/** One line for each never-show word in each of [texts]. */
fun neverShowFailures(texts: List<GuardedText>): List<String> = texts.flatMap { (place, text) ->
  neverShowHits(text).map { word ->
    "Never-show word \"$word\" at $place. Rule: HANDOFF.md section 2. " +
        "The wording is the maintainer's to change."
  }
}

/** Fails, with every finding, when any of [texts] holds a never-show word. */
fun assertNoNeverShow(texts: List<GuardedText>) {
  val found = neverShowFailures(texts)
  if (found.isNotEmpty()) fail(found.joinToString("\n"))
}

/** The folder that holds the modules. Unit tests run in the folder of their own module, :app. */
val ANDROID_DIR = File("..")

/**
 * The source sets that are not tests, of every module in [androidDir]: src/main, and also any
 * src/debug or src/release. The test task declares these folders of :app and :core as inputs.
 */
fun productionSourceSets(androidDir: File): List<File> =
    androidDir
        .listFiles()
        .orEmpty()
        .filter { File(it, "build.gradle.kts").isFile }
        .flatMap { File(it, "src").listFiles().orEmpty().toList() }
        .filter { it.isDirectory && !it.name.isTestSourceSet() }
        .sorted()

private fun String.isTestSourceSet() = startsWith("test") || startsWith("androidTest")

/** A file as it is named in a failure: from [base] on, with "/" between the parts. */
fun File.placeIn(base: File): String = toRelativeString(base).replace(File.separatorChar, '/')

private const val UNICODE_ESCAPE = 6

/**
 * The character that the escape starting at [at] in [text] stands for, and how many characters the
 * escape takes. Kotlin and Android's string resources agree on those that matter here.
 */
fun escapeAt(text: String, at: Int): Pair<String, Int> {
  val kind = text.getOrNull(at + 1) ?: return "\\" to 1
  val code =
      if (kind == 'u') text.drop(at + 2).take(UNICODE_ESCAPE - 2).takeIf { it.length == 4 }
      else null
  val unicode = code?.toIntOrNull(radix = 16)
  return when {
    unicode != null -> unicode.toChar().toString() to UNICODE_ESCAPE
    kind == 'n' -> "\n" to 2
    kind == 't' -> "\t" to 2
    kind == 'r' -> "\r" to 2
    kind == 'b' -> "\b" to 2
    else -> kind.toString() to 2
  }
}

/**
 * [text] with every escape replaced by what it stands for. With [dropQuotes], a double quote that
 * is not escaped is left out, as Android does with those in a resource.
 */
fun decodeEscapes(text: String, dropQuotes: Boolean = false): String {
  val out = StringBuilder()
  var at = 0
  while (at < text.length) {
    val (char, length) =
        when {
          text[at] == '\\' -> escapeAt(text, at)
          dropQuotes && text[at] == '"' -> "" to 1
          else -> text[at].toString() to 1
        }
    out.append(char)
    at += length
  }
  return out.toString()
}
