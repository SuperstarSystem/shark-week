package dev.alinanova.tidalwatch.words

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * With the longer words, the largest font and a 360dp wide phone, every text has its room: none
 * runs over its box, is cut short with "…", or is cut off by what it is in.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class LongWordsTest(private val screen: Any) {
  private val shown = screen as PseudoScreen

  @get:Rule(order = 0) val fontSize = fontSizeRule { true }

  @get:Rule(order = 0)
  val phone =
      object : ExternalResource() {
        override fun before() {
          RuntimeEnvironment.setQualifiers(ACCENTED)
          RuntimeEnvironment.setQualifiers("+w360dp-h${shown.longHeight}dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun `no text is cut`() {
    compose.setContent { shown.content() }

    val texts =
        compose
            .onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true,
            )
            .fetchSemanticsNodes()
    val cut = texts.mapNotNull { node ->
      val results = mutableListOf<TextLayoutResult>()
      assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) == true)
      val layout = results.single()
      val why =
          when {
            layout.didOverflowHeight -> "is too tall for its box"
            widestLine(layout) > layout.size.width + 1 -> "is too wide for its box"
            breaksAWord(layout) -> "is broken inside a word"
            (0 until layout.lineCount).any(layout::isLineEllipsized) -> "is cut short"
            node.boundsInRoot.width < node.size.width -> "is cut off at a side"
            node.boundsInRoot.height < node.size.height -> "is cut off at the top or bottom"
            else -> null
          }
      why?.let { "\"${layout.layoutInput.text.text}\" $it" }
    }

    assertTrue("No text was read", texts.isNotEmpty())
    assertEquals(emptyList<String>(), cut)
  }

  // Not didOverflowWidth, nor hasVisualOverflow which includes it: the layout that semantics hands
  // out is made anew at the widest the text could be, so it says so of every text narrower than
  // that.
  private fun widestLine(layout: TextLayoutResult) =
      (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }

  private fun breaksAWord(layout: TextLayoutResult): Boolean {
    val text = layout.layoutInput.text.text
    return (0 until layout.lineCount - 1).any {
      val end = layout.getLineEnd(it)
      end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
    }
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun screens(): List<Any> = ALL_SCREENS
  }
}
