package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.ui.common.ButtonRow
import dev.alinanova.tidalwatch.ui.common.SelectField
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.ToggleRow

/**
 * The web app's "Tips from Claude (optional)" card, for [SettingsSlot.TIPS]. [onSaveKey] is given
 * what was typed, which this card then forgets.
 */
@Composable
fun TipsSettingsCard(
    state: TipsSettingsState,
    onSaveKey: (String) -> Unit,
    onEvent: (TipsSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  SettingsCard(stringResource(R.string.settings_tips_title), modifier) {
    SettingsNote(stringResource(R.string.settings_tips_about))
    KeyEntry(state.hasKey, onSaveKey, { onEvent(TipsSettingsEvent.RemoveKeyTapped) })
    if (state.hasKey) {
      ToggleRow(
          stringResource(R.string.settings_tips_on_open),
          state.onOpen,
          { onEvent(TipsSettingsEvent.OnOpenSet(it)) },
      )
      SettingsNote(stringResource(R.string.settings_tips_on_open_about))
    }
    SelectField(
        stringResource(R.string.settings_model),
        TipsModel.entries,
        state.model,
        name = { stringResource(modelName(it)) },
        onPick = { onEvent(TipsSettingsEvent.ModelPicked(it)) },
        modifier = Modifier.fillMaxWidth(),
    )
  }
}

/** The key's field with "Save key" and "Remove key". */
@Composable
private fun KeyEntry(
    hasKey: Boolean,
    onSaveKey: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
  // Plain remember, never the saveable kind: that would put the key in saved state. So what is
  // typed is gone after a rotation.
  val typed = remember { TextFieldState() }
  val save = {
    if (typed.text.isNotBlank()) {
      onSaveKey(typed.text.toString())
      typed.forget()
    }
  }
  val hint = if (hasKey) R.string.settings_key_saved_hint else R.string.settings_key_hint
  KeyField(typed, stringResource(hint), save, modifier)
  ButtonRow {
    TidalOutlinedButton(save) { Text(stringResource(R.string.settings_key_save)) }
    TidalOutlinedButton(
        {
          typed.forget()
          onRemove()
        },
        enabled = hasKey,
        danger = true,
    ) {
      Text(stringResource(R.string.settings_key_remove))
    }
  }
}

/** Clearing alone can be undone, which would bring the key back. */
@OptIn(ExperimentalFoundationApi::class)
private fun TextFieldState.forget() {
  clearText()
  undoState.clearHistory()
}

private fun modelName(model: TipsModel) =
    when (model) {
      TipsModel.OPUS -> R.string.settings_model_best
      TipsModel.SONNET -> R.string.settings_model_middle
      TipsModel.HAIKU -> R.string.settings_model_cheapest
    }
