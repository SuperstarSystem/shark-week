package dev.alinanova.tidalwatch.words

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.home.HOME_TODAY
import dev.alinanova.tidalwatch.ui.home.HomeEvent
import dev.alinanova.tidalwatch.ui.home.HomeHistories
import dev.alinanova.tidalwatch.ui.home.HomeScreen
import dev.alinanova.tidalwatch.ui.home.homeState
import dev.alinanova.tidalwatch.ui.log.LOG_TODAY
import dev.alinanova.tidalwatch.ui.log.LogEvent
import dev.alinanova.tidalwatch.ui.log.LogScreen
import dev.alinanova.tidalwatch.ui.log.LogStates
import dev.alinanova.tidalwatch.ui.settings.GearCard
import dev.alinanova.tidalwatch.ui.settings.SettingsEvent
import dev.alinanova.tidalwatch.ui.settings.ThemeCard
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** In another language the screens show its words and still send the keys. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class OtherLanguageScreensTest {
  @get:Rule(order = 0) val language = OtherLanguageRule()

  @get:Rule(order = 1) val compose = createComposeRule()

  private val events = mutableListOf<Any>()

  private fun show(content: @Composable () -> Unit) = compose.setContent {
    TidalTheme(ThemeName.CLASSIC) { content() }
  }

  private fun node(text: String) = compose.onNodeWithText(text)

  private fun tap(text: String) = node(text).performScrollTo().performClick()

  @Test
  fun `Log shows the words and a tap sends the key`() {
    val own = "Back pain"
    val state = LogStates.typical.copy(symptoms = LogStates.typical.symptoms + own)
    show { LogScreen(state, { events += it }, {}) }

    node("żcramps").assertIsSelected()
    node("żmedium").assertIsSelected()
    node(own).assertExists()
    tap("żheadache")
    tap(own)

    assertEquals(
        listOf(
            LogEvent.SymptomTapped(LOG_TODAY, "headache"),
            LogEvent.SymptomTapped(LOG_TODAY, own),
        ),
        events,
    )
  }

  @Test
  fun `Home's chips and hints are in the language, and a tap sends the key`() {
    val state = homeState(HomeHistories.hints, Settings(), HOME_TODAY, null)
    show { HomeScreen(state, { events += it }) }

    node(
            "You've often logged żheadache 2 days before. Just a pattern, not a promise.",
            useUnmergedTree = true,
        )
        .assertExists()
    node(
            "After shark week you've often logged żtiredness. Just a pattern, not a promise.",
            useUnmergedTree = true,
        )
        .assertExists()
    tap("żheadache")

    assertEquals(listOf(HomeEvent.SymptomTapped(HOME_TODAY, "headache")), events)
  }

  @Test
  fun `the card asking about a start names the flow in the language`() {
    val history: History = HomeHistories.startCard
    val state = homeState(history, Settings(), HOME_TODAY, null)
    assertEquals(FlowLevel.SPOTTING, state.startCard?.flow)
    show { HomeScreen(state, {}) }

    node("You logged żspotting recently. Did shark week start?").assertExists()
  }

  @Test
  fun `Settings shows the things and themes in the language`() {
    show {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        GearCard(listOf("binder", "heat pad"), emptySet(), { events += it })
        ThemeCard(ThemeName.CLASSIC, {})
      }
    }

    node("heat pad").assertExists()
    node("żTrans pride").assertExists()
    tap("żbinder")

    assertEquals(listOf<Any>(SettingsEvent.GearTapped("binder")), events)
  }

  private fun node(text: String, useUnmergedTree: Boolean) =
      compose.onNodeWithText(text, useUnmergedTree = useUnmergedTree)
}
