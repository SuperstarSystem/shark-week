package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.FieldLabel
import dev.alinanova.tidalwatch.ui.common.Tick

/** The days the web app's list offers. */
private val DAY_CHOICES = 1..7

/**
 * The web app's "Heads-up" card, without the reminders: they come with [extra], which is drawn
 * under the days.
 */
@Composable
internal fun HeadsUpCard(
    days: Int,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
) {
  SettingsCard(stringResource(R.string.settings_heads_up_title), modifier) {
    DaysSelect(days, { onEvent(SettingsEvent.HeadsUpDaysPicked(it)) })
    extra?.invoke()
  }
}

/** The web app's list to pick from: the label and the number, which opens the choices. */
@Composable
private fun DaysSelect(days: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
  var open by rememberSaveable { mutableStateOf(false) }
  Box(modifier) {
    // The label is part of what is tapped, so that a screen reader says it with the number.
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.DropdownList) { open = true },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FieldLabel(stringResource(R.string.settings_heads_up_days))
      Row(
          Modifier.fillMaxWidth()
              .heightIn(min = 50.dp)
              .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(days.toString(), Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_expand),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    DropdownMenu(open, { open = false }) {
      for (choice in DAY_CHOICES) {
        DropdownMenuItem(
            text = { Text(choice.toString()) },
            onClick = {
              open = false
              onPick(choice)
            },
            modifier = Modifier.semantics { selected = choice == days },
            leadingIcon = { if (choice == days) Tick() },
        )
      }
    }
  }
}
