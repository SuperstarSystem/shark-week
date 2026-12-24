package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.SavedStateHandle
import dev.alinanova.tidalwatch.core.lists.GEAR_SUGGESTIONS
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val VERSION = "1.2.3"

/** 39 characters, then one that is two halves, so that 40 would cut it in two. */
private val HALVED = "a".repeat(39) + "🦈"

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
  private val settings = FakeSettingsRepository()

  /** How often "Delete everything" was run, and what each run answers. */
  private var deletions = 0
  private var answer: suspend () -> Boolean = { true }

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  /** A view model whose state is watched, as a screen would, for the length of the test. */
  private fun TestScope.model(saved: SavedStateHandle = SavedStateHandle()): SettingsViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val delete = suspend {
      deletions++
      answer()
    }
    val model =
        SettingsViewModel(settings, Writes(CoroutineScope(eager)), delete, VERSION, saved) { typed
          ->
          GEAR_SUGGESTIONS.firstOrNull { it.equals(typed.trim(), ignoreCase = true) }
        }
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  private val SettingsViewModel.now
    get() = state.value!!

  private suspend fun kept() = settings.settings.first()

  /** As after the process was ended: a new handle with what the old one held. */
  private fun SavedStateHandle.restored() = SavedStateHandle(keys().associateWith { get<Any>(it) })

  // What is shown

  @Test
  fun `the defaults, the suggested things and the version`() = runTest {
    assertEquals(
        SettingsState(
            theme = ThemeName.CLASSIC,
            tide = true,
            headsUpDays = 3,
            gear = GEAR_SUGGESTIONS,
            selectedGear = emptySet(),
            version = VERSION,
            askingToDelete = false,
        ),
        model().now,
    )
  }

  @Test
  fun `what is kept is shown, the user's own things after the suggested ones`() = runTest {
    settings.update {
      it.copy(
          theme = ThemeName.KELP,
          tide = false,
          headsUpDays = 6,
          customGear = listOf("heat pad"),
          gear = listOf("heat pad", "cup"),
      )
    }

    val state = model().now

    assertEquals(ThemeName.KELP, state.theme)
    assertEquals(false, state.tide)
    assertEquals(6, state.headsUpDays)
    assertEquals(GEAR_SUGGESTIONS + "heat pad", state.gear)
    assertEquals(setOf("heat pad", "cup"), state.selectedGear)
  }

  // Each control

  @Test
  fun `a theme tapped applies at once`() = runTest {
    val model = model()

    for (theme in ThemeName.entries.reversed()) {
      model.onEvent(SettingsEvent.ThemeTapped(theme))

      assertEquals(Settings(theme = theme), kept())
      assertEquals(theme, model.now.theme)
    }
  }

  @Test
  fun `the tide switch writes the tide`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.TideSet(false))
    assertEquals(Settings(tide = false), kept())
    assertEquals(false, model.now.tide)

    model.onEvent(SettingsEvent.TideSet(true))
    assertEquals(Settings(), kept())
  }

  @Test
  fun `the heads-up days are written, pulled into 1 to 7`() = runTest {
    val model = model()

    for ((picked, days) in listOf(5 to 5, 1 to 1, 7 to 7, 0 to 1, -3 to 1, 8 to 7, 100 to 7)) {
      model.onEvent(SettingsEvent.HeadsUpDaysPicked(picked))

      assertEquals(Settings(headsUpDays = days), kept())
      assertEquals(days, model.now.headsUpDays)
    }
  }

  // Things the user wears or uses

  @Test
  fun `a thing tapped is selected, and tapped again is not`() = runTest {
    settings.update { it.copy(customGear = listOf("heat pad")) }
    val model = model()

    model.onEvent(SettingsEvent.GearTapped("cup"))
    model.onEvent(SettingsEvent.GearTapped("heat pad"))
    assertEquals(listOf("cup", "heat pad"), kept().gear)
    assertEquals(setOf("cup", "heat pad"), model.now.selectedGear)

    model.onEvent(SettingsEvent.GearTapped("cup"))
    assertEquals(Settings(gear = listOf("heat pad"), customGear = listOf("heat pad")), kept())
    assertEquals(GEAR_SUGGESTIONS + "heat pad", model.now.gear)
  }

  @Test
  fun `a thing of the user's own is trimmed, added to the list and selected`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.GearAdded("  heat pad \n"))

    assertEquals(Settings(gear = listOf("heat pad"), customGear = listOf("heat pad")), kept())
    assertEquals(GEAR_SUGGESTIONS + "heat pad", model.now.gear)
    assertEquals(setOf("heat pad"), model.now.selectedGear)
  }

  @Test
  fun `a long name is cut at 40, never through the middle of a character`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.GearAdded("b".repeat(50)))
    model.onEvent(SettingsEvent.GearAdded(HALVED))

    assertEquals(listOf("b".repeat(40), "a".repeat(39)), kept().customGear)
  }

  @Test
  fun `a thing added again is kept once, and stays or becomes selected`() = runTest {
    val model = model()
    model.onEvent(SettingsEvent.GearAdded("heat pad"))

    model.onEvent(SettingsEvent.GearAdded("heat pad"))
    assertEquals(Settings(gear = listOf("heat pad"), customGear = listOf("heat pad")), kept())

    model.onEvent(SettingsEvent.GearTapped("heat pad"))
    model.onEvent(SettingsEvent.GearAdded("heat pad "))
    assertEquals(Settings(gear = listOf("heat pad"), customGear = listOf("heat pad")), kept())
  }

  @Test
  fun `a suggested name typed again is selected, not added to the user's own`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.GearAdded("binder"))

    assertEquals(Settings(gear = listOf("binder")), kept())
    assertEquals(GEAR_SUGGESTIONS, model.now.gear)
  }

  @Test
  fun `an empty name adds nothing`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.GearAdded(""))
    model.onEvent(SettingsEvent.GearAdded("  \t "))

    assertEquals(Settings(), kept())
  }

  // Delete everything

  @Test
  fun `the button only asks, and keeping it does nothing`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.DeleteTapped)
    assertEquals(true, model.now.askingToDelete)

    model.onEvent(SettingsEvent.DeleteClosed)
    assertEquals(false, model.now.askingToDelete)
    assertEquals(0, deletions)
  }

  @Test
  fun `confirming with no question open does nothing`() = runTest {
    val model = model()

    model.onEvent(SettingsEvent.DeleteConfirmed)

    assertEquals(0, deletions)
  }

  @Test
  fun `confirming closes the question and deletes once, also with a second tap`() = runTest {
    val done = CompletableDeferred<Boolean>()
    answer = { done.await() }
    val model = model()
    model.onEvent(SettingsEvent.DeleteTapped)

    model.onEvent(SettingsEvent.DeleteConfirmed)
    model.onEvent(SettingsEvent.DeleteConfirmed)
    assertEquals(false, model.now.askingToDelete)
    done.complete(true)

    assertEquals(1, deletions)
    assertEquals(false, model.now.askingToDelete)
  }

  @Test
  fun `when something could not be deleted the question shows again, to retry`() = runTest {
    answer = { false }
    val model = model()
    model.onEvent(SettingsEvent.DeleteTapped)

    model.onEvent(SettingsEvent.DeleteConfirmed)
    assertEquals(true, model.now.askingToDelete)

    answer = { true }
    model.onEvent(SettingsEvent.DeleteConfirmed)
    assertEquals(false, model.now.askingToDelete)
    assertEquals(2, deletions)
  }

  @Test
  fun `the open question survives the process being ended`() = runTest {
    val saved = SavedStateHandle()
    model(saved).onEvent(SettingsEvent.DeleteTapped)

    assertEquals(true, model(saved.restored()).now.askingToDelete)
  }
}
