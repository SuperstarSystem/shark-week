package dev.alinanova.tidalwatch.arch

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val UI = "src/main/kotlin/dev/alinanova/tidalwatch/ui"

class TextLiteralsTest {
  @Test
  fun `no screen has words of its own`() {
    // Unit tests run in the module's folder.
    val files = File(UI).walk().filter { it.extension == "kt" }.toList()
    assertTrue("No sources under $UI", files.size > 10)

    val found = files.flatMap { file ->
      textLiterals(withoutComments(file.readText())).map { "${file.name}:$it" }
    }

    assertEquals(emptyList<String>(), found)
  }

  private fun found(code: String) = textLiterals(withoutComments(code))

  @Test
  fun `a literal in a text composable is found`() {
    assertEquals(listOf(1), found("""Text("Hello")"""))
    assertEquals(listOf(1), found("Text(\n    \"Hello\",\n)"))
    assertEquals(listOf(1), found("""Text(text = "Hello")"""))
    assertEquals(listOf(1), found("""Text(if (on) "On" else off)"""))
    assertEquals(listOf(1), found("BasicText(\"\$count days\")"))
    assertEquals(listOf(1), found("""Icon(mark, contentDescription = "Fin")"""))
    assertEquals(listOf(1), found("""DateField(day, label = "Started")"""))
    assertEquals(listOf(1), found("""Modifier.semantics { stateDescription = "on" }"""))
  }

  @Test
  fun `values, resources, comments and animation labels pass`() {
    val code =
        """
        Text(stringResource(R.string.app_name))
        Text(level.key, Modifier.testTag("x"))
        Text(date?.let { niceDate(it) }.orEmpty())
        Text(name.orElse(""))
        Icon(mark, contentDescription = null)
        // Text("in a comment")
        rememberInfiniteTransition(label = "tide")
        transition.animateFloat(0f, 1f, infiniteRepeatable(spec), label = "wave")
        val key = "home.sheet"
        """

    assertEquals(emptyList<Int>(), found(code))
  }
}
