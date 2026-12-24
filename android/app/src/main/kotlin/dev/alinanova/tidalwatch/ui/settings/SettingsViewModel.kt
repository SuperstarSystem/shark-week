package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.lists.GEAR_SUGGESTIONS
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.ownName
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Whether "Delete everything?" is open. */
private const val ASKING = "settings.delete"

/**
 * The web app's `renderSettings`. Every change is saved at once. [deleteEverything] is false when
 * something could not be deleted, and must finish also when its caller is cancelled. [builtInGear]
 * is the key of the built-in thing that a typed word names in the language of now, or null.
 */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val writes: Writes,
    private val deleteEverything: suspend () -> Boolean,
    version: String,
    private val saved: SavedStateHandle,
    private val builtInGear: (String) -> String?,
) : ViewModel() {
  /** Null until the repository has answered. */
  val state: StateFlow<SettingsState?> =
      combine(settings.settings, saved.getStateFlow(ASKING, false)) { chosen, asking ->
            SettingsState(
                theme = chosen.theme,
                tide = chosen.tide,
                headsUpDays = chosen.headsUpDays,
                gear = allGear(chosen),
                selectedGear = chosen.gear.toSet(),
                version = version,
                askingToDelete = asking,
            )
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  fun onEvent(event: SettingsEvent) {
    when (event) {
      is SettingsEvent.ThemeTapped -> save { it.copy(theme = event.theme) }
      is SettingsEvent.TideSet -> save { it.copy(tide = event.on) }
      is SettingsEvent.HeadsUpDaysPicked -> save { it.withHeadsUpDays(event.days) }
      is SettingsEvent.GearTapped -> save { it.toggleGear(event.name) }
      is SettingsEvent.GearAdded -> addGear(event.text)
      SettingsEvent.DeleteTapped -> saved[ASKING] = true
      SettingsEvent.DeleteConfirmed -> delete()
      SettingsEvent.DeleteClosed -> saved[ASKING] = false
    }
  }

  /**
   * Through the queue of all saves, so that none made before "Delete everything" lands after it.
   */
  private fun save(change: (Settings) -> Settings) {
    writes.write { settings.update(change) }
  }

  private fun addGear(text: String) {
    val name = builtInGear(text) ?: ownName(text)
    if (name.isNotEmpty()) save { it.addGear(name) }
  }

  /** Closes the question first, so that a second tap finds nothing to answer. */
  private fun delete() {
    if (saved.get<Boolean>(ASKING) != true) return
    saved[ASKING] = false
    viewModelScope.launch {
      // There are no words for a failure: the question again is the way to retry.
      if (!deleteEverything()) saved[ASKING] = true
    }
  }
}

private fun allGear(chosen: Settings) = GEAR_SUGGESTIONS + chosen.customGear

private fun Settings.toggleGear(name: String) =
    copy(gear = if (name in gear) gear - name else gear + name)

/** The thing is selected, and kept as the user's own if it was not offered. */
private fun Settings.addGear(name: String) =
    copy(
        customGear = if (name in allGear(this)) customGear else customGear + name,
        gear = if (name in gear) gear else gear + name,
    )
