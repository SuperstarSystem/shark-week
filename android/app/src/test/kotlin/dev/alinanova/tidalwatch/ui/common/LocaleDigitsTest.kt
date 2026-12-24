package dev.alinanova.tidalwatch.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.history.HistoryMonths
import dev.alinanova.tidalwatch.ui.history.HistoryScreen
import dev.alinanova.tidalwatch.ui.history.historyStateOf
import dev.alinanova.tidalwatch.ui.home.HomeHistories
import dev.alinanova.tidalwatch.ui.home.HomeStatus
import dev.alinanova.tidalwatch.ui.home.StatusCard
import dev.alinanova.tidalwatch.ui.home.homeStateOf
import dev.alinanova.tidalwatch.ui.settings.HeadsUpCard
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import dev.alinanova.tidalwatch.words.InTheWordsDirection
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** In a region with digits of its own, every number is written with them, not the dates alone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class LocaleDigitsTest {
  @get:Rule(order = 0)
  val phone =
      object : ExternalResource() {
        override fun before() {
          RuntimeEnvironment.setQualifiers("+ar-rEG-ldrtl")
          // Tall enough for all of History.
          RuntimeEnvironment.setQualifiers("+h1300dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  private fun show(content: @Composable () -> Unit) {
    compose.setContent { TidalTheme(ThemeName.CLASSIC) { content() } }
  }

  /** What is shown or read aloud with one of the digits 0 to 9 in it. */
  private fun western(): List<String> {
    fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
    return all(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        .flatMap { node ->
          node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
              node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }
        .filter { text -> text.any { it in '0'..'9' } }
  }

  private fun status(status: HomeStatus) {
    show { StatusCard(homeStateOf(HomeHistories.hints).copy(status = status, headsUp = false)) }
  }

  @Test
  fun `the day of shark week`() {
    status(HomeStatus.Active(3, LocalDate.of(2024, 3, 18)))

    compose.onNodeWithText("Shark week day ٣", substring = true).assertExists()
    assertEquals(emptyList<String>(), western())
  }

  @Test
  fun `the range of the guess`() {
    status(HomeStatus.Ahead(12, 2, 4))

    compose.onNodeWithText("٢–٤ days", substring = true).assertExists()
    assertEquals(emptyList<String>(), western())
  }

  @Test
  fun `the calendar and the past weeks`() {
    // As the app's root lays it out: English words, so left to right on this phone too.
    show {
      InTheWordsDirection {
        Surface(color = MaterialTheme.colorScheme.background) {
          HistoryScreen(historyStateOf(HistoryMonths.typical), {})
        }
      }
    }

    // The calendar's numbers are for the eye alone, so the picture is what shows their digits.
    compose.captureGuarded("arabic-digits-history.png")
    assertEquals(emptyList<String>(), western())
  }

  @Test
  fun `the days of the heads-up`() {
    show { HeadsUpCard(3, {}) }

    compose.onNodeWithText("٣").assertExists()
    assertEquals(emptyList<String>(), western())
  }

  @Test
  fun `the keys of the number pad`() {
    show { NumberPad(0, true, "", PadKeys({}, {}, {})) }

    compose.onNodeWithText("٠").assertExists()
    assertEquals(emptyList<String>(), western())
  }
}
