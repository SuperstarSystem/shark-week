package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The web app's `.toggle`: words with a switch at the end. The whole row is the switch's touch
 * target, and a screen reader takes it as one thing.
 */
@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
  Row(
      modifier
          .fillMaxWidth()
          .toggleable(
              value = checked,
              enabled = enabled,
              role = Role.Switch,
              onValueChange = onChange,
          )
          .heightIn(min = BUTTON_HEIGHT),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, Modifier.weight(1f))
    // The row takes the taps.
    Switch(checked, onCheckedChange = null, enabled = enabled)
  }
}
