package dev.alinanova.tidalwatch.ui.settings

import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

private const val MARKER = "marker-not-a-key"

@OptIn(ExperimentalCoroutinesApi::class)
class TipsSettingsViewModelTest {
  private val settings = FakeSettingsRepository()
  private val hasKey = MutableStateFlow(false)
  private val saved = mutableListOf<String>()
  private var removed = 0

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.model(): TipsSettingsViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val writes = Writes(CoroutineScope(eager))
    val model = TipsSettingsViewModel(hasKey, { saved += it }, { removed++ }, settings, writes)
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  @Test
  fun `it shows whether there is a key, and what is kept`() = runTest {
    val model = model()
    assertEquals(TipsSettingsState(false, false, DEFAULT_TIPS_MODEL), model.state.value)

    hasKey.value = true
    settings.update { it.copy(tipsOnOpen = true, tipsModel = "claude-haiku-5-5") }

    assertEquals(TipsSettingsState(true, true, "claude-haiku-5-5"), model.state.value)
  }

  @Test
  fun `Save key trims, and ignores an empty field`() = runTest {
    val model = model()

    model.saveKey("")
    model.saveKey("  \n\t ")
    model.saveKey("  $MARKER \n")

    assertEquals(listOf(MARKER), saved)
  }

  @Test
  fun `the typed key is in no state and no text of the view model`() = runTest {
    val model = model()

    model.saveKey(MARKER)
    hasKey.value = true

    assertFalse(model.state.value.toString().contains(MARKER))
    assertFalse(model.toString().contains(MARKER))
    assertEquals(Settings(), settings.settings.first())
  }

  @Test
  fun `Remove key removes`() = runTest {
    model().onEvent(TipsSettingsEvent.RemoveKeyTapped)

    assertEquals(1, removed)
  }

  @Test
  fun `the switch and the model are saved`() = runTest {
    val model = model()

    model.onEvent(TipsSettingsEvent.OnOpenSet(true))
    model.onEvent(TipsSettingsEvent.ModelPicked("claude-sonnet-5-5"))

    assertEquals(
        Settings(tipsOnOpen = true, tipsModel = "claude-sonnet-5-5"),
        settings.settings.first(),
    )
    model.onEvent(TipsSettingsEvent.OnOpenSet(false))
    assertEquals(Settings(tipsModel = "claude-sonnet-5-5"), settings.settings.first())
  }
}
