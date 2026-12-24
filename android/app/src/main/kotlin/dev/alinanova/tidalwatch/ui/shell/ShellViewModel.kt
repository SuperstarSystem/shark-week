package dev.alinanova.tidalwatch.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tide.tideLevel
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** What the shell's look takes from the data: the theme, and the tide behind the screens. */
data class ShellLook(val theme: ThemeName, val tide: Boolean, val tideLevel: Double)

class ShellViewModel(
    logs: LogRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
    saved: SavedStateHandle,
    unread: Flow<Boolean> = flowOf(false),
    showLogDay: (LocalDate) -> Unit,
) : ViewModel() {
  val shell = ShellState(saved, showLogDay)

  /**
   * The logs, or an empty history while they cannot be read and none has been: the tabs are shown
   * either way, so that Settings can be reached.
   */
  private val histories: Flow<History> = flow {
    var read = false
    emitAll(
        merge(
            logs.history.onEach { read = true },
            unread.filter { it && !read }.map { History() },
        )
    )
  }

  /** Null until both repositories have answered, so that no start flashes the defaults. */
  val look: StateFlow<ShellLook?> =
      combine(histories, settings.settings, today) { history, chosen, date ->
            ShellLook(chosen.theme, chosen.tide, tideLevel(history, date))
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)
}
