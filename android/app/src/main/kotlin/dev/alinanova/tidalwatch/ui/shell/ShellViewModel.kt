package dev.alinanova.tidalwatch.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tide.tideLevel
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** How long the data is still watched with no screen: long enough to last through a rotation. */
private const val KEEP_MILLIS = 5_000L

/** What the shell's look takes from the data: the theme, and the tide behind the screens. */
data class ShellLook(val theme: ThemeName, val tide: Boolean, val tideLevel: Double)

class ShellViewModel(
    logs: LogRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
    saved: SavedStateHandle,
    showLogDay: (LocalDate) -> Unit,
) : ViewModel() {
  val shell = ShellState(saved, showLogDay)

  /** Null until both repositories have answered, so that no start flashes the defaults. */
  val look: StateFlow<ShellLook?> =
      combine(logs.history, settings.settings, today) { history, chosen, date ->
            ShellLook(chosen.theme, chosen.tide, tideLevel(history, date))
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)
}
