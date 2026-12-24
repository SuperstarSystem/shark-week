package dev.alinanova.tidalwatch.words

import android.content.res.AssetManager
import java.io.File
import java.nio.file.Files
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.w3c.dom.Element

/*
 * The second language of the tests: src/test/resources/other-language/strings.xml. No source set of
 * the app has a folder for it, so it is compiled here, with the app's own resource ids, and added to
 * the running app. A string, plural or array added to that file is picked up by itself.
 *
 * Robolectric ignores Android's ResourcesLoader, hence the two ways below. It needs aapt2 and an
 * android.jar from ANDROID_HOME.
 */

private const val PACKAGE = "dev.alinanova.tidalwatch"

/**
 * Sets the phone to Polish and gives the app the second language. Call it before an activity is
 * started. It holds until the test ends.
 */
fun loadOtherLanguage() {
  RuntimeEnvironment.setQualifiers("+pl-rPL")
  val app = RuntimeEnvironment.getApplication()
  // The app's own assets, which its activities share.
  val add = AssetManager::class.java.getMethod("addAssetPath", String::class.java)
  check(add.invoke(app.assets, otherLanguageApk.path) != 0) { "The second language did not load" }
  // A context for another configuration has new assets, built with these.
  app.applicationInfo.sharedLibraryFiles = arrayOf(otherLanguageApk.path)
}

/** [loadOtherLanguage] as a rule, to run before a compose rule starts its activity. */
class OtherLanguageRule : ExternalResource() {
  override fun before() = loadOtherLanguage()
}

/** Compiled once for all tests of a run. */
private val otherLanguageApk: File by lazy {
  val dir = Files.createTempDirectory("other-language").toFile()
  Runtime.getRuntime().addShutdownHook(Thread { dir.deleteRecursively() })

  val source = File(dir, "res/values-pl/strings.xml").apply { parentFile!!.mkdirs() }
  val fixture =
      checkNotNull(OtherLanguageRule::class.java.getResource("/other-language/strings.xml"))
  source.writeText(fixture.readText())
  val manifest = File(dir, "AndroidManifest.xml")
  manifest.writeText(
      "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$PACKAGE\"/>"
  )
  val ids = File(dir, "ids.txt").apply { writeText(stableIds(source)) }

  val sdk = File(checkNotNull(System.getenv("ANDROID_HOME")) { "ANDROID_HOME is not set" })
  val aapt2 = newest(File(sdk, "build-tools"), "aapt2").path
  val androidJar = newest(File(sdk, "platforms"), "android.jar").path
  val compiled = File(dir, "compiled.zip").path
  val apk = File(dir, "other-language.apk")
  run(aapt2, "compile", "--dir", File(dir, "res").path, "-o", compiled)
  run(
      aapt2,
      "link",
      "-o",
      apk.path,
      "-I",
      androidJar,
      "--manifest",
      manifest.path,
      "--stable-ids",
      ids.path,
      // Without it aapt2 drops what has no English beside it.
      "--no-resource-removal",
      compiled,
  )
  apk
}

/** Each name in [source] with the id the app's R class has for it. */
private fun stableIds(source: File): String {
  val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(source).documentElement
  val elements =
      (0 until root.childNodes.length).map(root.childNodes::item).filterIsInstance<Element>()
  return elements.joinToString("\n") {
    val type = if (it.tagName == "string-array") "array" else it.tagName
    val name = it.getAttribute("name")
    val id = Class.forName("$PACKAGE.R\$$type").getField(name).getInt(null)
    "$PACKAGE:$type/$name = 0x%08x".format(id)
  }
}

private fun newest(folder: File, file: String): File =
    checkNotNull(folder.listFiles()?.map { File(it, file) }?.filter { it.isFile }?.maxOrNull()) {
      "No $file under $folder"
    }

private fun run(vararg command: String) {
  val process = ProcessBuilder(*command).redirectErrorStream(true).start()
  val output = process.inputStream.bufferedReader().readText()
  check(process.waitFor() == 0) { "${command.toList()} failed: $output" }
}
