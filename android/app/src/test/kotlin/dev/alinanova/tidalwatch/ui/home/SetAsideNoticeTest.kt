package dev.alinanova.tidalwatch.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SENTENCE =
    "Your logs could not be opened. They have been set aside, and you can load a backup in " +
        "Settings."

/** The sentence on Home that the logs were set aside. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class SetAsideNoticeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `it comes on and goes as the notice says, and OK is passed on`() = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
    try {
      val stands = MutableStateFlow(false)
      var dismissed = 0
      val model =
          HomeViewModel(
              FakeLogRepository(),
              FakeSettingsRepository(),
              flowOf(HOME_TODAY),
              Writes(CoroutineScope(UnconfinedTestDispatcher(testScheduler))),
              Splashes(),
              SavedStateHandle(),
              HomeNotice(stands) { dismissed++ },
          )
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      assertFalse(model.state.value!!.logsSetAside)

      stands.value = true
      assertTrue(model.state.value!!.logsSetAside)
      model.onEvent(HomeEvent.SetAsideOkTapped)

      assertEquals(1, dismissed)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `the card stands above the others, is announced, and has an OK`() {
    val events = mutableListOf<HomeEvent>()
    var state by mutableStateOf(homeStateOf(HomeHistories.none))
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { HomeScreen(state, { events += it }) }
    }
    compose.onNodeWithText(SENTENCE).assertDoesNotExist()

    state = state.copy(logsSetAside = true)

    val sentence = compose.onNodeWithText(SENTENCE).fetchSemanticsNode()
    val status = compose.onNodeWithText("Not enough info yet.").fetchSemanticsNode()
    assertTrue(sentence.boundsInRoot.bottom <= status.boundsInRoot.top)
    compose
        .onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText(SENTENCE)
        )
        .assertExists()
    compose.onNodeWithText("OK").performClick()
    assertEquals(listOf<HomeEvent>(HomeEvent.SetAsideOkTapped), events)
  }

  @Test
  fun `the sentence that the logs came back without the lock comes, and OK is passed on`() =
      runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
          val stands = MutableStateFlow(false)
          var dismissed = 0
          val model =
              HomeViewModel(
                  FakeLogRepository(),
                  FakeSettingsRepository(),
                  flowOf(HOME_TODAY),
                  Writes(CoroutineScope(UnconfinedTestDispatcher(testScheduler))),
                  Splashes(),
                  SavedStateHandle(),
                  notRestored = HomeNotice(stands) { dismissed++ },
              )
          backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            model.state.collect {}
          }
          assertFalse(model.state.value!!.lockNotRestored)

          stands.value = true
          assertTrue(model.state.value!!.lockNotRestored)
          assertFalse(model.state.value!!.logsSetAside)
          model.onEvent(HomeEvent.NotRestoredOkTapped)

          assertEquals(1, dismissed)
        } finally {
          Dispatchers.resetMain()
        }
      }

  @Test
  fun `that sentence stands above the others too, with its own OK`() {
    val events = mutableListOf<HomeEvent>()
    val words = "Your logs were restored without the app lock. You can set it again in Settings."
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        HomeScreen(homeStateOf(HomeHistories.none).copy(lockNotRestored = true), { events += it })
      }
    }

    val sentence = compose.onNodeWithText(words).fetchSemanticsNode()
    val status = compose.onNodeWithText("Not enough info yet.").fetchSemanticsNode()
    assertTrue(sentence.boundsInRoot.bottom <= status.boundsInRoot.top)
    compose.onNodeWithText("OK").performClick()
    assertEquals(listOf<HomeEvent>(HomeEvent.NotRestoredOkTapped), events)
  }
}
