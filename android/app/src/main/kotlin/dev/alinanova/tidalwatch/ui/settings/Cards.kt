package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.AddYourOwn
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.ChipRow
import dev.alinanova.tidalwatch.ui.common.FieldLook
import dev.alinanova.tidalwatch.ui.common.SymptomChip
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.ToggleRow
import dev.alinanova.tidalwatch.words.gearLabel

/** The web app's "Tide background" card. */
@Composable
internal fun TideCard(
    on: Boolean,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  SettingsCard(stringResource(R.string.settings_tide_title), modifier) {
    ToggleRow(
        stringResource(R.string.settings_tide_toggle),
        on,
        { onEvent(SettingsEvent.TideSet(it)) },
    )
    SettingsNote(stringResource(R.string.settings_tide_about))
  }
}

/** The web app's "Things I wear or use" card. */
@Composable
internal fun GearCard(
    gear: List<String>,
    selected: Set<String>,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  SettingsCard(stringResource(R.string.settings_gear_title), modifier) {
    SettingsNote(stringResource(R.string.settings_gear_about))
    ChipRow {
      for (name in gear) {
        SymptomChip(gearLabel(name), name in selected, { onEvent(SettingsEvent.GearTapped(name)) })
      }
    }
    AddYourOwn(
        // As tall as the button beside it.
        FieldLook(label = null, stringResource(R.string.settings_gear_add_hint), BUTTON_HEIGHT),
        { onEvent(SettingsEvent.GearAdded(it)) },
    )
  }
}

/**
 * The web app's "Your data" card. What keeps the data safe comes with [extra], which is drawn above
 * "Delete everything".
 */
@Composable
internal fun DataCard(
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
) {
  SettingsCard(stringResource(R.string.settings_data_title), modifier) {
    SettingsNote(stringResource(R.string.settings_data_about))
    extra?.invoke()
    TidalOutlinedButton(
        { onEvent(SettingsEvent.DeleteTapped) },
        Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
        danger = true,
    ) {
      Text(stringResource(R.string.button_delete_everything))
    }
  }
}
