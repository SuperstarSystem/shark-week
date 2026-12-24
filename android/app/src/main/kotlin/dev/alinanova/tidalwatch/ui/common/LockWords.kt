package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lock.LockSentence

/** The words of a sentence of the lock, on the lock screen and in Settings alike. */
@Composable
internal fun lockWords(says: LockSentence): String =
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
      LockSentence.NewPinsDiffer -> stringResource(R.string.lock_new_pins_differ)
    }
