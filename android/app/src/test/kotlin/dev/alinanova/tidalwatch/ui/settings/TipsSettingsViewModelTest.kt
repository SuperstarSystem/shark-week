package dev.alinanova.tidalwatch.ui.settings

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
  private var opened = 0
  private val choices = MutableStateFlow(TipsModelLists.of(emptyList()))

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.model(): TipsSettingsViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val writes = Writes(CoroutineScope(eager))
    val key = KeyActions({ saved += it }, { removed++ }, { opened++ })
    val model = TipsSettingsViewModel(hasKey, choices, key, settings, writes)
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  @Test
  fun `it shows whether there is a key, what is kept and the choices`() = runTest {
    val model = model()
    // Before there is any list.
    assertEquals(
        TipsSettingsState(false, false, TipsModelLists.of(emptyList())),
        model.state.value,
    )

    hasKey.value = true
    settings.update { it.copy(tipsOnOpen = true) }
    choices.value = TipsModelLists.unlisted

    assertEquals(TipsSettingsState(true, true, TipsModelLists.unlisted), model.state.value)
  }

  @Test
  fun `opening the chooser asks once, and nothing else asks`() = runTest {
    val model = model()

    model.onEvent(TipsSettingsEvent.ModelPicked("claude-haiku-5-5"))
    model.onEvent(TipsSettingsEvent.OnOpenSet(true))
    assertEquals(0, opened)
    model.onEvent(TipsSettingsEvent.ModelChooserOpened)

    assertEquals(1, opened)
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
