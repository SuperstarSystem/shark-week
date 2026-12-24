package dev.alinanova.tidalwatch.wording

import dev.alinanova.tidalwatch.core.wording.ENGLISH
import dev.alinanova.tidalwatch.core.wording.NEVER_SHOW
import dev.alinanova.tidalwatch.core.wording.NeverShowList
import dev.alinanova.tidalwatch.core.wording.neverShowHits
import java.io.File
import org.junit.Assert.fail

/**
 * A text the app can show. [place] says where it was found, for the person who has to look.
 * [language] is that of its resource folder, when the folder names one.
 */
data class GuardedText(val place: String, val text: String, val language: String? = null)

/**
 * One line for each never-show word in each of [texts], and one for each language that has no list
 * of them in [lists]. Every text is read with the English list, and one of another language with
 * its own as well.
 */
fun neverShowFailures(
    texts: List<GuardedText>,
    lists: Map<String, NeverShowList> = NEVER_SHOW,
): List<String> {
  val (listed, unlisted) =
      texts.partition { it.language == null || lists[it.language]?.words.orEmpty().isNotEmpty() }
  val missing =
      unlisted
          .distinctBy { it.language }
          .map {
            "No never-show words for the language \"${it.language}\", needed at ${it.place}. " +
                "Add its list to NEVER_SHOW (android/TRANSLATING.md)."
          }
  val found =
      (listed + unlisted.map { it.copy(language = null) }).flatMap { (place, text, own) ->
        listOfNotNull(ENGLISH, own)
            .distinct()
            .flatMap { neverShowHits(text, it, lists) }
            .distinct()
            .map { word ->
              "Never-show word \"$word\" at $place. Rule: HANDOFF.md section 2. " +
                  "The wording is the maintainer's to change."
            }
      }
  return missing + found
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
