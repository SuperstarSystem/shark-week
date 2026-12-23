package dev.alinanova.tidalwatch.ui.home

import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TipsCardViewModelTest {
  private val settings = FakeSettingsRepository()
  private val tips = MutableSharedFlow<TipsState>(replay = 1)
  private var asked = 0

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.model(): TipsCardViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val model = TipsCardViewModel(tips, { asked++ }, settings, Writes(CoroutineScope(eager)))
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  private suspend fun say(
      hasKey: Boolean = true,
      busy: Boolean = false,
      text: String = "",
      sentence: TipsSentence? = null,
  ) = tips.emit(TipsState(hasKey, busy, text, sentence))

  @Test fun `nothing is known until the tips are`() = runTest { assertNull(model().state.value) }

  @Test
  fun `the card is shown only with a key`() = runTest {
    val model = model()

    say(hasKey = false)
    assertEquals(false, model.state.value?.shown)

    say(hasKey = true)
    assertEquals(true, model.state.value?.shown)
  }

  @Test
  fun `what the tips say and the notes choice are passed on`() = runTest {
    settings.update { it.copy(includeNotes = true) }
    val model = model()

    say(busy = true, text = "Rest.", sentence = TipsSentence.BUSY)

    assertEquals(
        TipsCardState(true, includeNotes = true, busy = true, "Rest.", TipsSentence.BUSY),
        model.state.value,
    )
  }

  @Test
  fun `Include my notes is saved, and only that`() = runTest {
    val model = model()
    say()

    model.onIncludeNotes(true)
    assertEquals(Settings(includeNotes = true), settings.settings.first())
    assertEquals(true, model.state.value?.includeNotes)

    model.onIncludeNotes(false)
    assertEquals(Settings(), settings.settings.first())
  }

  @Test
  fun `Get tips asks once for each tap`() = runTest {
    val model = model()

    model.onGet()
    model.onGet()

    assertEquals(2, asked)
  }
}
