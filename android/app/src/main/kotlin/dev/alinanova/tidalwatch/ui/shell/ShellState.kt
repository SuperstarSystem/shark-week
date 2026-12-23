package dev.alinanova.tidalwatch.ui.shell

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.flow.StateFlow

private const val TAB = "tab"

/** Which tab is selected. It is kept in [saved], so that it survives the process being ended. */
class ShellState(
    private val saved: SavedStateHandle,
    private val showLogDay: (LocalDate) -> Unit,
) {
  val tab: StateFlow<Tab> = saved.getStateFlow(TAB, Tab.HOME)

  fun select(tab: Tab) {
    saved[TAB] = tab
  }

  /** Switches to Log, on [date]. */
  fun openLog(date: LocalDate) {
    showLogDay(date)
    select(Tab.LOG)
  }
}
