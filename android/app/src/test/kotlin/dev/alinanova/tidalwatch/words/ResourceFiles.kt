package dev.alinanova.tidalwatch.words

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/* The values folders of a res folder, read as XML, for the tests about what a translator gets. */

fun valuesFolders(res: File): List<File> =
    res.listFiles()
        .orEmpty()
        .filter { it.isDirectory && (it.name == "values" || it.name.startsWith("values-")) }
        .sorted()

/** The elements of every xml file in [values], file by file, each in its order. */
fun resourceElements(values: File): List<Element> =
    values
        .listFiles()
        .orEmpty()
        .filter { it.extension == "xml" }
        .sorted()
        .flatMap { file ->
          val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
          val root = builder.parse(file).documentElement
          (0 until root.childNodes.length).map(root.childNodes::item).filterIsInstance<Element>()
        }
