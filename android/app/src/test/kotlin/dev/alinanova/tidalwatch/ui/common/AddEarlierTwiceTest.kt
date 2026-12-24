package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.history.HistoryScreen
import dev.alinanova.tidalwatch.ui.history.HistoryViewModel
import dev.alinanova.tidalwatch.ui.home.HomeScreen
import dev.alinanova.tidalwatch.ui.home.HomeViewModel
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val TODAY = LocalDate.of(2024, 3, 20)

/** What "Add an earlier one" starts its fields with. */
private val OFFERED = TODAY.minusDays(28)

/**
 * A double tap on "Add": the sheet of the next one is drawn, with "Add" in the same place, before
 * the second tap lands (ALI-6782). Home and History have the same sheet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class AddEarlierTwiceTest {
  @get:Rule val compose = createComposeRule()

  private val logs = FakeLogRepository()
  private val time = TestTimeSource()
  private val writes = Writes(CoroutineScope(UnconfinedTestDispatcher()))

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun tap(text: String) {
    compose.onNodeWithText(text).performClick()
    compose.waitForIdle()
  }

  private fun saved() = runBlocking { logs.history.first().sharkWeeks }

  /** Opens the sheet, gives an end to the shark week it offers and double taps "Add". */
  private fun doubleTapAdd() {
    compose.onNodeWithText("Add an earlier one").performScrollTo()
    tap("Add an earlier one")
    tap("Ended (leave empty if you don't know)")
    tap("Saturday, February 24, 2024")
    tap("OK")

    tap("Add")
    tap("Add")
  }

  /** The end that was typed is still there, and a tap meant for the next sheet then counts. */
  private fun assertOneSavedAndTheNextAddWorks() {
    val typed = SharkWeek(OFFERED, LocalDate.of(2024, 2, 24))
    assertEquals(listOf(typed), saved())

    time += 1.seconds
    tap("Add")

    // The same days again, with no end: now it was asked for.
    assertEquals(listOf(SharkWeek(OFFERED, null)), saved())
  }

  @Test
  fun `on Home a double tap on Add saves once`() {
    val model =
        HomeViewModel(
            logs,
            FakeSettingsRepository(),
            MutableStateFlow(TODAY),
            writes,
            Splashes(time),
            SavedStateHandle(),
            time = time,
        )
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        val state by model.state.collectAsStateWithLifecycle()
        state?.let { HomeScreen(it, model::onEvent) }
      }
    }

    doubleTapAdd()

    assertOneSavedAndTheNextAddWorks()
  }

  @Test
  fun `on History a double tap on Add saves once`() {
    val model = HistoryViewModel(logs, MutableStateFlow(TODAY), writes, SavedStateHandle(), time)
    model.weekStartsOn(DayOfWeek.SUNDAY)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        val state by model.state.collectAsStateWithLifecycle()
        state?.let { HistoryScreen(it, model::onEvent) }
      }
    }

    doubleTapAdd()

    assertOneSavedAndTheNextAddWorks()
  }
}
