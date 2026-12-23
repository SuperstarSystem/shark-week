package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.QuestionContent
import dev.alinanova.tidalwatch.ui.common.QuestionSheet
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton

/** The web app's question before everything is deleted. Closing it keeps everything. */
@Composable
internal fun DeleteSheet(onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
  QuestionSheet({ onEvent(SettingsEvent.DeleteClosed) }, modifier) { DeleteSheetContent(onEvent) }
}

/** What [DeleteSheet] shows. */
@Composable
internal fun DeleteSheetContent(onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
  QuestionContent(
      stringResource(R.string.ask_delete_title),
      stringResource(R.string.ask_delete_intro),
      buttons = {
        TidalOutlinedButton({ onEvent(SettingsEvent.DeleteClosed) }) {
          Text(stringResource(R.string.button_keep))
        }
        TidalOutlinedButton({ onEvent(SettingsEvent.DeleteConfirmed) }, danger = true) {
          Text(stringResource(R.string.button_delete_everything))
        }
      },
      modifier = modifier,
  ) {}
}
