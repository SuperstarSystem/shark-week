package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.ViewModel
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockCardState
import kotlinx.coroutines.flow.StateFlow

/**
 * The "App lock" card. Both are `di`'s: what the card shows, and the way to say what was done in
 * it. Who has to be asked before a change is decided behind them, where the proof stays, and so is
 * what survives a rotation.
 */
class AppLockViewModel(
    val state: StateFlow<LockCardState>,
    private val send: (LockCardEvent) -> Unit,
) : ViewModel() {
  fun onEvent(event: LockCardEvent) = send(event)

  /** A sheet does not outlast the screens. */
  override fun onCleared() = send(LockCardEvent.Closed)
}
