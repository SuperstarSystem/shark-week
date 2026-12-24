package dev.alinanova.tidalwatch.wording

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Folders of plain text files that can reach the user from outside the app's sources, such as store
 * text. None yet. A folder added here must also be declared as an input of the test task, so that a
 * change in it runs the guard again.
 */
val guardedTextRoots: List<File> = emptyList()

private val RESOURCE_FOLDERS = listOf("res", "resources", "assets")

private val BINARY =
    setOf("png", "webp", "jpg", "jpeg", "gif", "ttf", "otf", "ttc", "mp3", "ogg", "wav", "mp4")

/** Attributes that name or configure a resource and are never shown. */
private val NOT_SHOWN = setOf("name", "parent", "quantity", "translatable", "formatted")

private val SHOWN_IN_MANIFEST = listOf("android:label", "android:description")

/** Scan 1: every text in every resource file of every source set that is not a test. */
fun resourceTexts(androidDir: File): List<GuardedText> {
  val files =
      productionSourceSets(androidDir)
          .flatMap { set -> RESOURCE_FOLDERS.map { File(set, it) } }
          .flatMap { it.walk().filter(File::isFile).toList() }
          .filter { it.extension.lowercase() !in BINARY }
  check(files.isNotEmpty()) { "No resource files under $androidDir" }
  val texts =
      files.sorted().flatMap { file ->
        val place = file.placeIn(androidDir)
        val found =
            if (file.extension == "xml") xmlTexts(place, root(file))
            else listOf(GuardedText(place, decodeEscapes(file.readText())))
        val language = languageOf(file)
        found.map { it.copy(language = language) }
      }
  check(texts.isNotEmpty()) { "No texts in the resource files under $androidDir" }
  return texts
}

private val NETWORK_CODE = Regex("""mcc\d+|mnc\d+""")
private val LANGUAGE_CODE = Regex("""[a-z]{2,3}""")

/** The one qualifier of two or three letters that is not a language: the car's screen. */
private const val CAR = "car"

/**
 * The language of the folder under res that holds [file], "pt" for values-pt-rBR and "sr" for
 * values-b+sr+Latn, or null when its name has none, as values and values-night have.
 */
private fun languageOf(file: File): String? {
  val folders = generateSequence(file.parentFile) { it.parentFile }
  val typed = folders.firstOrNull { it.parentFile?.name == "res" } ?: return null
  val qualifier = typed.name.split('-').drop(1).firstOrNull { !NETWORK_CODE.matches(it) }.orEmpty()
  val code =
      if (qualifier.startsWith("b+")) qualifier.split('+')[1]
      else qualifier.takeIf { LANGUAGE_CODE.matches(it) && it != CAR }
  // Android still takes the old codes, "iw" for "he": Locale gives the one of today.
  return code?.let { Locale.forLanguageTag(it).language }
}

/**
 * Scan 5: the labels and descriptions in every manifest that is not a test's. One that points at a
 * resource counts with no text of its own: scan 1 reads the resource.
 */
fun manifestTexts(androidDir: File): List<GuardedText> {
  val files =
      productionSourceSets(androidDir).map { File(it, "AndroidManifest.xml") }.filter { it.isFile }
  check(files.isNotEmpty()) { "No manifest under $androidDir" }
  val texts = files.flatMap { file ->
    val place = file.placeIn(androidDir)
    elements(root(file)).flatMap { element ->
      SHOWN_IN_MANIFEST.filter(element::hasAttribute).map { attribute ->
        val value = element.getAttribute(attribute)
        val text = if (value.isReference()) "" else androidText(value)
        GuardedText("$place: <${element.tagName}> $attribute", text)
      }
    }
  }
  check(texts.isNotEmpty()) { "No labels in the manifests under $androidDir" }
  return texts
}

/** The whole of every file in each of [roots]. A folder that is listed and holds nothing fails. */
fun plainTexts(roots: List<File>): List<GuardedText> = roots.flatMap { root ->
  val files = root.walk().filter { it.isFile }.sorted().toList()
  check(files.isNotEmpty()) { "No files under the guarded folder $root" }
  files.map { GuardedText(it.path, it.readText()) }
}

/**
 * A resource or theme reference and nothing else: `@null`, `@empty`, `@type/name` or `?attr/name`,
 * with or without a package. Text that only starts with "@" or "?" is shown as it is written.
 */
private val REFERENCE =
    Regex("""@null|@empty|@\+?(?:[\w.]+:)?\w+/[\w.]+|\?(?:[\w.]+:)?(?:attr/)?[\w.]+""")

/** A value that only points at another resource, whose name is never shown. */
private fun String.isReference() = REFERENCE.matches(trim())

private fun androidText(value: String) = decodeEscapes(value, dropQuotes = true)

private fun root(file: File): Element =
    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

private fun children(element: Element): List<Node> =
    (0 until element.childNodes.length).map(element.childNodes::item)

private fun elements(element: Element): List<Element> =
    listOf(element) + children(element).filterIsInstance<Element>().flatMap(::elements)

/**
 * The texts below [element]. An element with text of its own, and any string or item, is read as
 * one text with whatever markup is inside it.
 */
private fun xmlTexts(file: String, element: Element, name: String = ""): List<GuardedText> {
  val here = element.getAttribute("name").ifEmpty { name }
  val place = if (here.isEmpty()) "$file: <${element.tagName}>" else "$file: $here"
  val attributes =
      (0 until element.attributes.length)
          .map(element.attributes::item)
          .filterNot { it.nodeName in NOT_SHOWN || it.nodeName.startsWith("xmlns") }
          .filterNot { it.nodeValue.isReference() }
          .map { GuardedText("$place ${it.nodeName}", androidText(it.nodeValue)) }
  val whole =
      element.tagName == "string" ||
          element.tagName == "item" ||
          children(element).any { it.nodeType != Node.ELEMENT_NODE && it.isText() }
  if (whole) {
    val text = element.textContent
    // A reference has no markup: an element with elements inside it holds text to be shown.
    val reference = text.isReference() && children(element).none { it is Element }
    return if (reference) attributes else attributes + GuardedText(place, androidText(text))
  }
  val below =
      children(element).filterIsInstance<Element>().flatMapIndexed { index, child ->
        val part =
            if (child.tagName != "item" || child.hasAttribute("name")) here
            else "$here[${child.getAttribute("quantity").ifEmpty { index.toString() }}]"
        xmlTexts(file, child, part)
      }
  return attributes + below
}

private fun Node.isText() =
    (nodeType == Node.TEXT_NODE || nodeType == Node.CDATA_SECTION_NODE) && textContent.isNotBlank()
