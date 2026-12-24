package dev.alinanova.tidalwatch.ui.lock

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.ui.common.QuestionContent
import dev.alinanova.tidalwatch.ui.common.QuestionSheet
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton

/** The two questions before everything is deleted. Closing either keeps everything. */
@Composable
internal fun ForgotSheet(
    state: LockState,
    onEvent: (LockEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  val keep =
      if (state.forgot == ForgotQuestion.SURE) LockEvent.DeleteCancelled else LockEvent.KeepTrying
  QuestionSheet({ onEvent(keep) }, modifier, secure = true) { ForgotSheetContent(state, onEvent) }
}

/** What [ForgotSheet] shows. */
@Composable
internal fun ForgotSheetContent(
    state: LockState,
    onEvent: (LockEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  val sure = state.forgot == ForgotQuestion.SURE
  QuestionContent(
      if (sure) stringResource(R.string.lock_sure_title) else forgotWords(state),
      if (sure) stringResource(R.string.lock_sure_intro) else explanation(state),
      buttons = {
        if (sure) {
          TidalOutlinedButton({ onEvent(LockEvent.DeleteCancelled) }) {
            Text(stringResource(R.string.button_cancel), textAlign = TextAlign.Center)
          }
          TidalOutlinedButton({ onEvent(LockEvent.DeleteConfirmed) }, danger = true) {
            Text(stringResource(R.string.button_yes_delete), textAlign = TextAlign.Center)
          }
        } else {
          TidalOutlinedButton({ onEvent(LockEvent.KeepTrying) }) {
            Text(stringResource(R.string.button_keep_trying), textAlign = TextAlign.Center)
          }
          TidalOutlinedButton({ onEvent(LockEvent.DeleteTapped) }, danger = true) {
            Text(stringResource(R.string.button_start_over), textAlign = TextAlign.Center)
          }
        }
      },
      modifier = modifier,
  ) {}
}

/** Why there is no other way in. A file that cannot be read is treated as a PIN's. */
@Composable
private fun explanation(state: LockState): String {
  val pin = state.pin || !state.readable
  val why = stringResource(if (pin) R.string.lock_forgot_explain else R.string.lock_cannot_unlock)
  val wayBack = stringResource(R.string.lock_way_back)
  return if (state.pin && state.biometric) {
    val other = stringResource(R.string.lock_forgot_biometric)
    stringResource(R.string.lock_explanation_and_more, why, wayBack, other)
  } else {
    stringResource(R.string.lock_explanation, why, wayBack)
  }
}
