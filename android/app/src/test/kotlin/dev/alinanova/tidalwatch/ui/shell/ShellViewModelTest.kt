package dev.alinanova.tidalwatch.ui.shell

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tide.tideLevel
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private val TODAY = LocalDate.parse("2024-03-05")
private val STARTED = History(listOf(SharkWeek(TODAY, null)))

@OptIn(ExperimentalCoroutinesApi::class)
class ShellViewModelTest {
  private val shownDays = mutableListOf<LocalDate>()

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun model(
      logs: LogRepository = FakeLogRepository(),
      settings: SettingsRepository = FakeSettingsRepository(),
      today: Flow<LocalDate> = MutableStateFlow(TODAY),
      saved: SavedStateHandle = SavedStateHandle(),
  ) = ShellViewModel(logs, settings, today, saved) { shownDays += it }

  @Test
  fun `look stays null until both repositories have emitted`() = runTest {
    val history = MutableSharedFlow<History>()
    val chosen = MutableSharedFlow<Settings>()
    val logs =
        object : LogRepository by FakeLogRepository() {
          override val history = history
        }
    val settings =
        object : SettingsRepository by FakeSettingsRepository() {
          override val settings = chosen
        }

    model(logs, settings).look.test {
      assertNull(awaitItem())
      history.emit(STARTED)
      expectNoEvents()
      chosen.emit(Settings(theme = ThemeName.KELP, tide = false))

      assertEquals(ShellLook(ThemeName.KELP, false, tideLevel(STARTED, TODAY)), awaitItem())
    }
  }

  @Test
  fun `look is there while the logs cannot be read, so that the tabs are shown`() = runTest {
    val unread = MutableStateFlow(false)
    val logs =
        object : LogRepository by FakeLogRepository() {
          override val history: Flow<History> = MutableSharedFlow()
        }
    val chosen = FakeSettingsRepository(Settings(theme = ThemeName.KELP))

    ShellViewModel(logs, chosen, MutableStateFlow(TODAY), SavedStateHandle(), unread) {}
        .look
        .test {
          assertNull(awaitItem())
          unread.value = true

          assertEquals(ShellLook(ThemeName.KELP, true, tideLevel(History(), TODAY)), awaitItem())
        }
  }

  @Test
  fun `a read that works later brings the tide of the logs`() = runTest {
    val unread = MutableStateFlow(true)
    val history = MutableSharedFlow<History>()
    val logs =
        object : LogRepository by FakeLogRepository() {
          override val history: Flow<History> = history
        }

    ShellViewModel(
            logs,
            FakeSettingsRepository(),
            MutableStateFlow(TODAY),
            SavedStateHandle(),
            unread,
        ) {}
        .look
        .test {
          assertEquals(tideLevel(History(), TODAY), awaitItem()!!.tideLevel, 0.0)
          history.emit(STARTED)

          assertEquals(tideLevel(STARTED, TODAY), awaitItem()!!.tideLevel, 0.0)
        }
  }

  @Test
  fun `look follows the data and the day`() = runTest {
    val logs = FakeLogRepository()
    val settings = FakeSettingsRepository()
    val today = MutableStateFlow(TODAY)

    model(logs, settings, today).look.test {
      assertEquals(ShellLook(ThemeName.CLASSIC, true, tideLevel(History(), TODAY)), awaitItem())

      logs.addStart(TODAY)
      assertEquals(tideLevel(STARTED, TODAY), awaitItem()!!.tideLevel, 0.0)

      settings.update { it.copy(theme = ThemeName.TRANS) }
      assertEquals(ThemeName.TRANS, awaitItem()!!.theme)

      today.value = TODAY.plusDays(20)
      assertEquals(tideLevel(STARTED, TODAY.plusDays(20)), awaitItem()!!.tideLevel, 0.0)
    }
  }

  @Test
  fun `the tab starts on Home and survives in the saved state`() {
    val saved = SavedStateHandle()
    val first = model(saved = saved)
    assertEquals(Tab.HOME, first.shell.tab.value)

    first.shell.select(Tab.SETTINGS)

    assertEquals(Tab.SETTINGS, model(saved = saved).shell.tab.value)
  }

  @Test
  fun `openLog shows the day and selects Log`() {
    val model = model()

    model.shell.openLog(TODAY)

    assertEquals(listOf(TODAY), shownDays)
    assertEquals(Tab.LOG, model.shell.tab.value)
  }
}
