package dev.alinanova.tidalwatch.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Whether the Tips card is there, and what is in it. */
data class TipsCardState(
    /** Only with a saved key. */
    val shown: Boolean,
    val includeNotes: Boolean,
    val busy: Boolean,
    /** Today's tips, or empty. */
    val tips: String,
    val sentence: TipsSentence?,
)

/** The web app's Tips card. [get] asks for tips and returns at once. */
class TipsCardViewModel(
    tips: Flow<TipsState>,
    private val get: () -> Unit,
    private val settings: SettingsRepository,
    private val writes: Writes,
) : ViewModel() {
  /** Null until the tips and the settings are known. */
  val state: StateFlow<TipsCardState?> =
      combine(tips, settings.settings) { now, chosen ->
            TipsCardState(now.hasKey, chosen.includeNotes, now.busy, now.tips, now.sentence)
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  /** "Get tips" and "More tips". */
  fun onGet() = get()

  /** "Include my notes". */
  fun onIncludeNotes(on: Boolean) = writes.write { settings.update { it.copy(includeNotes = on) } }
}
