package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.SelectField
import dev.alinanova.tidalwatch.ui.common.localNumber

/** The days the web app's list offers. */
private val DAY_CHOICES = (1..7).toList()

/**
 * The web app's "Heads-up" card. The reminders come with [extra], which is drawn under the days.
 */
@Composable
internal fun HeadsUpCard(
    days: Int,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
) {
  SettingsCard(stringResource(R.string.settings_heads_up_title), modifier) {
    SelectField(
        stringResource(R.string.settings_heads_up_days),
        DAY_CHOICES,
        days,
        name = { localNumber(it) },
        onPick = { onEvent(SettingsEvent.HeadsUpDaysPicked(it)) },
    )
    extra?.invoke()
  }
}
