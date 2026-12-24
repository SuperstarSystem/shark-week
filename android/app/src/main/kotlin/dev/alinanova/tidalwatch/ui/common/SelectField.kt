package dev.alinanova.tidalwatch.ui.common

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R

/**
 * The web app's list to pick from: the label and the [selected] choice, which opens the choices.
 * [name] is what a choice is called. [onOpen] is called each time the user opens the list. A [note]
 * is shown as a line at the top of the open list, where the list does not cover it as it covers
 * what is under the field. The list is closed by a rotation, and when the field leaves the screen,
 * so that it never floats where its field is not.
 */
@Composable
fun <T> SelectField(
    label: String,
    choices: List<T>,
    selected: T,
    name: @Composable (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit = {},
    note: String? = null,
) {
  // Plain remember, not saveable: an open list does not come back after the phone is turned.
  var open by remember { mutableStateOf(false) }
  Box(
      modifier.onGloballyPositioned {
        // No part of the field is on the screen, or in the part of a scrolling parent in view.
        if (open && it.boundsInWindow().isEmpty) open = false
      }
  ) {
    // The label is part of what is tapped, so that a screen reader says it with the choice.
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.DropdownList) {
          open = true
          onOpen()
        },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FieldLabel(label)
      Row(
          Modifier.fillMaxWidth()
              .heightIn(min = FIELD_HEIGHT)
              .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(name(selected), Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_expand),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    DropdownMenu(open, { open = false }) {
      if (note != null) {
        Text(
            note,
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
      for (choice in choices) {
        DropdownMenuItem(
            text = { Text(name(choice)) },
            onClick = {
              open = false
              onPick(choice)
            },
            modifier = Modifier.semantics { this.selected = choice == selected },
            leadingIcon = { if (choice == selected) Tick() },
        )
      }
    }
  }
}
