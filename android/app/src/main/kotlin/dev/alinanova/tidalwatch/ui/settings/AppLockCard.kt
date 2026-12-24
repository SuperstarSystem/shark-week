package dev.alinanova.tidalwatch.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.ToggleRow
import dev.alinanova.tidalwatch.ui.common.lockWords

/** The "App lock" card of Settings, for [SettingsSlot.APP_LOCK], with its sheet. */
@Composable
fun AppLockCard(
    state: LockCardState,
    onEvent: (LockCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  Arrivals(onEvent)
  SettingsCard(stringResource(R.string.app_lock_title), modifier) {
    ToggleRow(
        stringResource(R.string.app_lock_pin),
        state.pinOn,
        { onEvent(LockCardEvent.PinSet(it)) },
    )
    if (state.pinOn) {
      TidalOutlinedButton(
          { onEvent(LockCardEvent.ChangePin) },
          Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
      ) {
        Text(stringResource(R.string.button_change_pin))
      }
    }
    BiometricSwitch(state, onEvent)
    SettingsNote(stringResource(R.string.app_lock_about))
    ToggleRow(
        stringResource(R.string.app_lock_hide),
        state.hideOn,
        { onEvent(LockCardEvent.HideSet(it)) },
    )
    val locked = state.pinOn || state.biometricOn
    SettingsNote(
        stringResource(
            if (locked) R.string.app_lock_hide_about_locked else R.string.app_lock_hide_about
        )
    )
  }
  state.sheet?.let { AppLockSheet(it, onEvent) }
}

/** The switch for fingerprint or face, and under it what the last change in the card came to. */
@Composable
private fun BiometricSwitch(
    state: LockCardState,
    onEvent: (LockCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(modifier) {
    // What is on can always be switched off.
    val canSwitch = state.biometricOn || state.biometricOffered
    ToggleRow(
        stringResource(R.string.button_use_biometric),
        state.biometricOn,
        { onEvent(LockCardEvent.BiometricSet(it)) },
        enabled = canSwitch,
    )
    if (!canSwitch) SettingsNote(stringResource(R.string.app_lock_no_biometric))
    // Always there, so that a screen reader says what appears in it.
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
          liveRegion = LiveRegionMode.Polite
        }
    ) {
      state.says?.let { Text(lockWords(it), Modifier.padding(top = 8.dp)) }
    }
  }
}

/**
 * Tells of the card coming and going: an old sentence is dropped, whether a fingerprint or face can
 * be offered is asked anew each time the app is in front, and the sheet goes with the card.
 */
@Composable
private fun Arrivals(onEvent: (LockCardEvent) -> Unit) {
  val latest by rememberUpdatedState(onEvent)
  // Kept through a rotation, and gone when another tab is opened.
  var arrived by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    if (!arrived) latest(LockCardEvent.Arrived)
    arrived = true
  }
  LifecycleResumeEffect(Unit) {
    latest(LockCardEvent.ToFront)
    onPauseOrDispose {}
  }
  val activity = LocalActivity.current
  DisposableEffect(Unit) {
    // A turned phone keeps the sheet open.
    onDispose { if (activity?.isChangingConfigurations != true) latest(LockCardEvent.Closed) }
  }
}
