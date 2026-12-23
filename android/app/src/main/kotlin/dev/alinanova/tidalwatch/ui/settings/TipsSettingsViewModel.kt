package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What the "Tips from Claude" card shows. It never holds the key, only whether there is one. */
data class TipsSettingsState(val hasKey: Boolean, val onOpen: Boolean, val model: TipsModel)

/**
 * What the user does on the card. Saving a key is not here: see [TipsSettingsViewModel.saveKey].
 */
sealed interface TipsSettingsEvent {
  /** "Remove key". */
  data object RemoveKeyTapped : TipsSettingsEvent

  /** "Get tips when I open the app". */
  data class OnOpenSet(val on: Boolean) : TipsSettingsEvent

  data class ModelPicked(val model: TipsModel) : TipsSettingsEvent
}

/** The web app's "Tips from Claude (optional)" card. [save] and [remove] return at once. */
class TipsSettingsViewModel(
    hasKey: Flow<Boolean>,
    private val save: (String) -> Unit,
    private val remove: () -> Unit,
    private val settings: SettingsRepository,
    private val writes: Writes,
) : ViewModel() {
  /** Null until it is known whether there is a key, and the settings are. */
  val state: StateFlow<TipsSettingsState?> =
      combine(hasKey, settings.settings) { has, chosen ->
            TipsSettingsState(has, chosen.tipsOnOpen, chosen.tipsModel)
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  /**
   * "Save key". A function of its own and never an event: an event's `toString` would print the
   * key. A blank field is ignored.
   */
  fun saveKey(text: String) {
    val key = text.trim()
    if (key.isNotEmpty()) save(key)
  }

  fun onEvent(event: TipsSettingsEvent) {
    when (event) {
      TipsSettingsEvent.RemoveKeyTapped -> remove()
      is TipsSettingsEvent.OnOpenSet ->
          writes.write { settings.update { it.copy(tipsOnOpen = event.on) } }
      is TipsSettingsEvent.ModelPicked ->
          writes.write { settings.update { it.copy(tipsModel = event.model) } }
    }
  }
}
