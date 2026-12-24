package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import dev.alinanova.tidalwatch.core.lock.PIN_MAX
import dev.alinanova.tidalwatch.core.lock.PIN_MIN
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.NumberPad
import dev.alinanova.tidalwatch.ui.common.PadKeys
import dev.alinanova.tidalwatch.ui.common.QuestionContent
import dev.alinanova.tidalwatch.ui.common.QuestionSheet
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.lockWords
import dev.alinanova.tidalwatch.ui.common.pluralWords

/** The sheet in which a PIN is typed. It is left out of screenshots. */
@Composable
internal fun AppLockSheet(
    sheet: LockSheet,
    onEvent: (LockCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  QuestionSheet({ onEvent(LockCardEvent.Closed) }, modifier, secure = true) {
    AppLockSheetContent(sheet, onEvent)
  }
}

/** What [AppLockSheet] shows. */
@Composable
internal fun AppLockSheetContent(
    sheet: LockSheet,
    onEvent: (LockCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  val (title, intro) = heading(sheet)
  QuestionContent(
      title,
      intro,
      buttons = {
        TidalOutlinedButton({ onEvent(LockCardEvent.Closed) }) {
          Text(stringResource(R.string.button_cancel), textAlign = TextAlign.Center)
        }
      },
      modifier = modifier,
  ) {
    if (sheet is LockSheet.CurrentPin && sheet.biometric) {
      Button(
          { onEvent(LockCardEvent.UseBiometric) },
          Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
          enabled = !sheet.busy,
      ) {
        Text(stringResource(R.string.button_use_biometric), textAlign = TextAlign.Center)
      }
    }
    val says = sheet.says
    val counting = says is LockSentence.TooManyTries
    NumberPad(
        sheet.typed,
        enabled = !sheet.busy && !counting,
        sentence = says?.let { lockWords(it) }.orEmpty(),
        keys =
            PadKeys(
                onDigit = { onEvent(LockCardEvent.Key(LockEvent.Digit(it))) },
                onDelete = { onEvent(LockCardEvent.Key(LockEvent.Delete)) },
                onOk = { onEvent(LockCardEvent.Key(LockEvent.Ok)) },
            ),
        busy = sheet.busy,
        counting = counting,
    )
  }
}

/** The title and the line under it. */
@Composable
private fun heading(sheet: LockSheet): Pair<String, String> =
    when {
      sheet is LockSheet.CurrentPin ->
          stringResource(R.string.app_lock_current_title) to
              stringResource(R.string.app_lock_current_intro)
      sheet is LockSheet.NewPin && sheet.again ->
          stringResource(R.string.app_lock_again_title) to
              stringResource(R.string.app_lock_again_intro)
      else ->
          stringResource(R.string.app_lock_new_title) to
              pluralWords(R.plurals.app_lock_new_intro, PIN_MAX, PIN_MIN, PIN_MAX)
    }
