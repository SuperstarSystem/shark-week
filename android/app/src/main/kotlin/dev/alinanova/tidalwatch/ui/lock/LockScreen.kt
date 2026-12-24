package dev.alinanova.tidalwatch.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.ui.common.KEY_HEIGHT
import dev.alinanova.tidalwatch.ui.common.NumberPad
import dev.alinanova.tidalwatch.ui.common.PAD_WIDTH
import dev.alinanova.tidalwatch.ui.common.PadKeys
import dev.alinanova.tidalwatch.ui.common.StatusLine

/**
 * What is shown in place of the whole app while it is locked. It is in the middle of the screen,
 * and scrolls when a large font makes it longer than that.
 */
@Composable
fun LockScreen(state: LockState, onEvent: (LockEvent) -> Unit, modifier: Modifier = Modifier) {
  Column(
      modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        stringResource(R.string.app_name),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
    )
    Door(state, onEvent)
  }
  if (state.forgot != null) ForgotSheet(state, onEvent)
}

@Composable
private fun ColumnScope.Door(state: LockState, onEvent: (LockEvent) -> Unit) {
  if (state.pin) {
    // One sentence in two parts, so they are kept together.
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Words(stringResource(R.string.lock_enter_pin))
      if (state.biometric) Words(stringResource(R.string.lock_or_biometric))
    }
  }
  if (state.biometric) {
    Button(
        { onEvent(LockEvent.BiometricTapped) },
        Modifier.widthIn(max = PAD_WIDTH).fillMaxWidth().heightIn(min = KEY_HEIGHT),
        enabled = !state.busy,
    ) {
      Text(
          stringResource(R.string.button_use_biometric),
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
      )
    }
  }
  val says = state.says
  val sentence = says?.let { words(it) }.orEmpty()
  val counting = says is LockSentence.TooManyTries
  if (state.pin) {
    NumberPad(
        state.typed,
        enabled = !state.busy && !counting,
        sentence = sentence,
        keys =
            PadKeys(
                onDigit = { onEvent(LockEvent.Digit(it)) },
                onDelete = { onEvent(LockEvent.Delete) },
                onOk = { onEvent(LockEvent.Ok) },
            ),
        busy = state.busy,
        counting = counting,
    )
  } else {
    StatusLine(sentence, busy = state.busy)
  }
  WayOut(state, onEvent)
}

/**
 * Under everything else: "OK" when the phone lost its screen lock and nothing else is left to ask
 * for, and otherwise the way to start over.
 */
@Composable
private fun WayOut(state: LockState, onEvent: (LockEvent) -> Unit) {
  val pinOrUnreadable = state.pin || !state.readable
  if (state.says == LockSentence.NoScreenLock && !pinOrUnreadable && !state.biometric) {
    Button(
        { onEvent(LockEvent.NoticeRead) },
        Modifier.widthIn(max = PAD_WIDTH).fillMaxWidth().heightIn(min = KEY_HEIGHT),
    ) {
      Text(stringResource(R.string.button_ok), style = MaterialTheme.typography.titleMedium)
    }
    return
  }
  TextButton(
      { onEvent(LockEvent.ForgotTapped) },
      Modifier.heightIn(min = 48.dp),
      enabled = !state.busy,
      colors =
          ButtonDefaults.textButtonColors(
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant
          ),
  ) {
    Text(forgotWords(state))
  }
}

/** The button that asks about starting over, and the title of its question. */
@Composable
internal fun forgotWords(state: LockState): String =
    stringResource(
        if (state.pin || !state.readable) R.string.button_forgot_pin
        else R.string.button_cannot_unlock
    )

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
private fun Words(words: String) {
  Text(words, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}
