package dev.alinanova.tidalwatch.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState

private val PAD_ROWS = listOf(1..3, 4..6, 7..9)
private const val DOT = "●"

/** What is shown in place of the whole app while it is locked. */
@Composable
fun LockScreen(state: LockState, onEvent: (LockEvent) -> Unit, modifier: Modifier = Modifier) {
  Column(
      modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        stringResource(R.string.app_name),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
    if (state.forgot == null) Door(state, onEvent) else Question(state, onEvent)
  }
}

@Composable
private fun ColumnScope.Door(state: LockState, onEvent: (LockEvent) -> Unit) {
  if (state.pin) {
    Words(stringResource(R.string.lock_enter_pin))
    if (state.biometric) Words(stringResource(R.string.lock_or_biometric))
  }
  if (state.biometric) {
    Button({ onEvent(LockEvent.BiometricTapped) }) {
      Text(stringResource(R.string.button_use_biometric))
    }
  }
  if (state.pin) {
    Dots(state.typed)
    Pad(state.busy, onEvent)
  }
  Status(state.says, onEvent)
  val forgot = if (state.pin) R.string.button_forgot_pin else R.string.button_cannot_unlock
  TextButton({ onEvent(LockEvent.ForgotTapped) }, enabled = !state.busy) {
    Text(stringResource(forgot))
  }
}

@Composable
private fun Dots(typed: Int) {
  val spoken = pluralStringResource(R.plurals.lock_digits_typed, typed, typed)
  Text(
      DOT.repeat(typed),
      Modifier.semantics {
        contentDescription = spoken
        liveRegion = LiveRegionMode.Polite
      },
      style = MaterialTheme.typography.headlineSmall,
  )
}

@Composable
private fun ColumnScope.Pad(busy: Boolean, onEvent: (LockEvent) -> Unit) {
  for (row in PAD_ROWS) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      for (digit in row) Key(digit.toString(), !busy) { onEvent(LockEvent.Digit(digit)) }
    }
  }
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Key(stringResource(R.string.button_delete_digit), !busy) { onEvent(LockEvent.Delete) }
    Key(0.toString(), !busy) { onEvent(LockEvent.Digit(0)) }
    Key(stringResource(R.string.button_ok), !busy) { onEvent(LockEvent.Ok) }
  }
}

@Composable
private fun Key(label: String, enabled: Boolean, onClick: () -> Unit) {
  TextButton(onClick, Modifier.sizeIn(minWidth = 72.dp, minHeight = 56.dp), enabled = enabled) {
    Text(label, style = MaterialTheme.typography.titleLarge)
  }
}

@Composable
private fun ColumnScope.Status(says: LockSentence?, onEvent: (LockEvent) -> Unit) {
  Text(
      says?.let { words(it) }.orEmpty(),
      Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      textAlign = TextAlign.Center,
  )
  if (says == LockSentence.NoScreenLock) {
    Button({ onEvent(LockEvent.NoticeRead) }) { Text(stringResource(R.string.button_ok)) }
  }
}

@Composable
private fun words(says: LockSentence): String =
    when (says) {
      LockSentence.DidNotMatch -> stringResource(R.string.lock_did_not_match)
      is LockSentence.TooManyTries ->
          pluralStringResource(R.plurals.lock_too_many, says.secondsLeft, says.secondsLeft)
      LockSentence.TryAgainNow -> stringResource(R.string.lock_try_again_now)
      LockSentence.TooShort -> stringResource(R.string.lock_too_short)
      LockSentence.NotChecked -> stringResource(R.string.lock_not_checked)
      LockSentence.PromptFailed -> stringResource(R.string.lock_prompt_failed)
      LockSentence.NoScreenLock -> stringResource(R.string.lock_no_screen_lock)
      LockSentence.Unreadable -> stringResource(R.string.lock_unreadable)
    }

@Composable
private fun ColumnScope.Question(state: LockState, onEvent: (LockEvent) -> Unit) {
  if (state.forgot == ForgotQuestion.EXPLAIN) {
    if (state.pin) {
      Words(stringResource(R.string.lock_forgot_explain))
      if (state.biometric) Words(stringResource(R.string.lock_forgot_biometric))
    } else {
      Words(stringResource(R.string.lock_cannot_unlock))
    }
    Button({ onEvent(LockEvent.KeepTrying) }) { Text(stringResource(R.string.button_keep_trying)) }
    TextButton({ onEvent(LockEvent.DeleteTapped) }) {
      Text(stringResource(R.string.button_start_over))
    }
  } else {
    Words(stringResource(R.string.lock_sure_title))
    Words(stringResource(R.string.lock_sure_intro))
    Button({ onEvent(LockEvent.DeleteCancelled) }) { Text(stringResource(R.string.button_cancel)) }
    TextButton({ onEvent(LockEvent.DeleteConfirmed) }) {
      Text(stringResource(R.string.button_yes_delete))
    }
  }
}

@Composable
private fun Words(words: String) {
  Text(words, textAlign = TextAlign.Center)
}
