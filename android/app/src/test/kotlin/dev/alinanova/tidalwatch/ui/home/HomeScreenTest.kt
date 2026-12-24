package dev.alinanova.tidalwatch.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Home says to a screen reader, and what its taps send. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class HomeScreenTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<HomeEvent>()

  private fun show(state: HomeState) = compose.setContent {
    TidalTheme(ThemeName.CLASSIC) { HomeScreen(state, { events += it }) }
  }

  private fun show(history: History) = show(homeStateOf(history))

  private fun node(text: String) = compose.onNodeWithText(text)

  private fun tap(text: String) = node(text).performScrollTo().performClick()

  @Test
  fun `the status card is one thing to a screen reader`() {
    val state = homeStateOf(HomeHistories.hints)
    show(state.copy(headsUp = homeStateOf(HomeHistories.headsUp).headsUp))

    val card =
        compose
            .onNode(hasText("About 6 days until the next shark week"))
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .map { it.text }

    assertEquals(
        listOf(
            "About 6 days until the next shark week",
            "(maybe 4–8 days). Only a guess from what you have logged.",
            "You've often logged headache 2 days before. Just a pattern, not a promise.",
            "After shark week you've often logged tiredness. Just a pattern, not a promise.",
        ),
        card.take(4),
    )
    // And the banner's title and body.
    assertEquals(6, card.size)
  }

  @Test
  fun `a status with no number in it has the web app's two lines`() {
    // Character for character from `renderHome` in index.html.
    val words =
        listOf(
            HomeStatus.MaybeToday to
                listOf(
                    "Shark week might start today",
                    "Only a guess. Log it when it really starts.",
                ),
            HomeStatus.Late to
                listOf(
                    "A little later than the guess",
                    "It could start any day. Only a guess from what you have logged.",
                ),
            HomeStatus.LongAgo to
                listOf(
                    "Not sure about the next one yet.",
                    "It has been a while since the last logged shark week. " +
                        "Log when the next one starts and the app will adjust.",
                ),
            HomeStatus.NeedMore to
                listOf(
                    "Not enough info yet.",
                    "Log when the next shark week starts and the app will start to learn.",
                ),
            HomeStatus.NoStart to
                listOf(
                    "Not enough info yet.",
                    "Log when shark week starts and the app will learn.",
                ),
        )
    val none = homeStateOf(HomeHistories.none)
    var state by mutableStateOf(none)
    compose.setContent { TidalTheme(ThemeName.CLASSIC) { HomeScreen(state, {}) } }

    for ((status, lines) in words) {
      state = none.copy(status = status)
      compose.waitForIdle()

      val card =
          compose
              .onNode(hasText(lines[0]))
              .fetchSemanticsNode()
              .config[SemanticsProperties.Text]
              .map { it.text }
      assertEquals(status.toString(), lines, card)
    }
  }

  @Test
  fun `Ended is disabled with no active shark week`() {
    show(HomeHistories.none)

    node("Shark week ended").assertIsNotEnabled()
    node("Log today").assertIsEnabled()
    node("How's today?").assertExists()
  }

  @Test
  fun `an active day has its own words, and Ended names the start`() {
    show(HomeHistories.active)

    node("Shark week day 3").assertExists()
    node("Started Mon, Mar 18.").assertExists()
    node("How's the water today? 🌊").assertExists()
    node("Log today (edit)").assertExists()
    tap("Shark week ended")

    assertEquals(listOf<HomeEvent>(HomeEvent.EndTapped(HOME_TODAY.minusDays(2))), events)
  }

  @Test
  fun `chips say whether they are selected`() {
    show(HomeHistories.active)

    node("medium").assertIsSelected()
    node("light").assertIsNotSelected()
    node("none").assertIsNotSelected()
    node("cramps").assertIsSelected()
    node("headache").assertIsNotSelected()
  }

  @Test
  fun `every tap carries the day on the screen`() {
    show(HomeHistories.active)

    listOf("Shark week started", "Log today (edit)", "Add an earlier one").forEach(::tap)
    listOf("heavy", "headache", "More…").forEach(::tap)

    assertEquals(
        listOf(
            HomeEvent.StartTapped,
            HomeEvent.LogTapped(HOME_TODAY),
            HomeEvent.AddEarlierTapped,
            HomeEvent.FlowTapped(HOME_TODAY, FlowLevel.HEAVY),
            HomeEvent.SymptomTapped(HOME_TODAY, "headache"),
            HomeEvent.LogTapped(HOME_TODAY),
        ),
        events,
    )
  }

  @Test
  @Config(qualifiers = "fa")
  fun `the day of shark week is in the phone's digits, as its dates are`() {
    show(HomeHistories.active)

    node("Shark week day ۳").assertExists()
  }

  @Test
  fun `the start card asks about its day`() {
    show(HomeHistories.startCard)

    node("You logged spotting recently. Did shark week start?").assertExists()
    tap("Check")

    assertEquals(listOf<HomeEvent>(HomeEvent.CheckTapped(HOME_TODAY.minusDays(1))), events)
  }

  @Test
  fun `each sheet answers for itself`() {
    show(homeStateOf(HomeHistories.none).copy(sheet = HomeSheet.Start))

    node("When did it start?").assertExists()
    node("Save").performClick()

    assertEquals(listOf<HomeEvent>(HomeEvent.DateSaved(HomeSheet.Start, HOME_TODAY)), events)
  }

  @Test
  fun `Cancel closes the sheet for an earlier one`() {
    val sheet = HomeSheet.AddEarlier(0)
    show(homeStateOf(HomeHistories.none).copy(sheet = sheet))

    node("Cancel").performClick()

    assertTrue(events == listOf(HomeEvent.SheetClosed(sheet)))
  }
}
