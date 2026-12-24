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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.tips.ModelChoices
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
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
    KeyEntry(state, onSaveKey, { onEvent(TipsSettingsEvent.RemoveKeyTapped) })
    if (state.hasKey) {
      ToggleRow(
          stringResource(R.string.settings_tips_on_open),
          state.onOpen,
          { onEvent(TipsSettingsEvent.OnOpenSet(it)) },
      )
      SettingsNote(stringResource(R.string.settings_tips_on_open_about))
    }
    ModelChooser(state.models, onEvent)
  }
}

/** The list of models to pick from, by the names Anthropic gives them. */
@Composable
private fun ModelChooser(
    models: ModelChoices,
    onEvent: (TipsSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  val notLoaded =
      if (models.sentence == ModelsSentence.NOT_LOADED) {
        stringResource(R.string.settings_models_not_loaded)
      } else {
        null
      }
  SelectField(
      stringResource(R.string.settings_model),
      models.choices,
      // The stored model is always among the choices.
      models.choices.first { it.id == models.stored },
      name = { choice ->
        if (choice.id == models.stored && !models.listed) {
          stringResource(R.string.settings_model_unlisted, choice.name)
        } else {
          choice.name
        }
      },
      onPick = { onEvent(TipsSettingsEvent.ModelPicked(it.id)) },
      modifier = modifier.fillMaxWidth(),
      onOpen = { onEvent(TipsSettingsEvent.ModelChooserOpened) },
      // The open list covers the sentence under the field, so it says it again inside.
      note = notLoaded,
  )
  if (notLoaded != null) SettingsSentence(notLoaded)
}

/** What went wrong, shown and announced as Home's Tips card does it. */
@Composable
private fun SettingsSentence(text: String, modifier: Modifier = Modifier) {
  SettingsNote(text, modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** The key's field with "Save key" and "Remove key", and a word when the key was refused. */
@Composable
private fun KeyEntry(
    state: TipsSettingsState,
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
  val hint = if (state.hasKey) R.string.settings_key_saved_hint else R.string.settings_key_hint
  KeyField(typed, stringResource(hint), save, modifier)
  if (state.models.sentence == ModelsSentence.WRONG_KEY) {
    SettingsSentence(stringResource(R.string.settings_key_not_working))
  }
  ButtonRow {
    TidalOutlinedButton(save) { Text(stringResource(R.string.settings_key_save)) }
    TidalOutlinedButton(
        {
          typed.forget()
          onRemove()
        },
        enabled = state.hasKey,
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
