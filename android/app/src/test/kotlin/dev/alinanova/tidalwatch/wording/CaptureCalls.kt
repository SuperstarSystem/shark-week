package dev.alinanova.tidalwatch.wording

import java.io.File

/*
 * No picture is taken without the screen being read: only captureGuarded may call Roborazzi. Rather
 * than list its capture functions (there are many, and a new version may add one), no other source
 * file of any module may name the library at all, so an import under another name, a "*" import
 * and a call written out in full are caught alike. captureToImage is Compose's own, not Roborazzi's.
 */

/** The library's package, in two parts so that this file does not name it. */
private val LIBRARY = listOf("com.github.takahirom", "roborazzi").joinToString(".")

/** The one file that may name the library: it holds captureGuarded. */
const val CAPTURE_HELPER =
    "app/src/test/kotlin/dev/alinanova/tidalwatch/ui/theme/ScreenshotSettings.kt"

/** All that the helper's file takes from the library. */
private val HELPER_IMPORTS =
    listOf("RoborazziOptions", "ThresholdValidator", "captureRoboImage").map {
      "import $LIBRARY.$it"
    }

private val CAPTURE = Regex("""\bcaptureRoboImage\b""")
private val SPACED_DOT = Regex("""\s*\.\s*""")

/** The source files of every module in [androidDir], tests too, that could take a picture. */
fun unguardedCaptures(androidDir: File): List<String> {
  val files =
      androidDir
          .listFiles()
          .orEmpty()
          .filter { File(it, "build.gradle.kts").isFile }
          .flatMap { module -> File(module, "src").walk().toList() }
          .filter { it.extension == "kt" || it.extension == "java" }
          .sorted()
  check(files.isNotEmpty()) { "No sources under $androidDir" }
  return files
      .filter { file ->
        val code = file.readText()
        if (file.placeIn(androidDir) == CAPTURE_HELPER) !isAsAgreed(code) else namesLibrary(code)
      }
      .map { it.placeIn(androidDir) }
}

private fun namesLibrary(code: String) = LIBRARY in code.replace("`", "").replace(SPACED_DOT, ".")

/** The helper's file takes what it needs and no more, and takes one picture in one place. */
private fun isAsAgreed(code: String): Boolean {
  val (imports, rest) = code.lines().partition { it in HELPER_IMPORTS }
  val body = rest.joinToString("\n")
  return imports.size == HELPER_IMPORTS.size &&
      !namesLibrary(body) &&
      CAPTURE.findAll(body).count() == 1
}
