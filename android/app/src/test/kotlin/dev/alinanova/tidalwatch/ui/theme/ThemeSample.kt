package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName

/**
 * One screen with the parts the real screens use, to look a theme over. Every word is one the web
 * app shows. Call it inside [TidalTheme].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSample(theme: ThemeName, modifier: Modifier = Modifier) {
  Scaffold(
      modifier = modifier,
      topBar = {
        Column {
          TopAppBar(title = { Text("Tidal Watch") })
          FlagStripe(theme, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 4.dp))
        }
      },
      bottomBar = { SampleNavigationBar() },
  ) { insets ->
    Column(
        Modifier.padding(insets)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SampleCard()
      FlowChips()
      SymptomChips()
      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(onClick = {}) { Text("Shark week started") }
        OutlinedButton(onClick = {}) { Text("Log today") }
      }
      SwitchRow()
    }
  }
}

@Composable
private fun SampleCard() {
  TidalCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Not enough info yet.", style = MaterialTheme.typography.bodyLarge)
      Text(
          "Log when shark week starts and the app will learn.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Each chip wears its own shade, as a day in the web app's calendar does. */
@Composable
private fun FlowChips() {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (level in FlowLevel.entries) {
      val shade = LocalFlowColors.current[level] ?: continue
      val selected = level == FlowLevel.MEDIUM
      FilterChip(
          selected = selected,
          onClick = {},
          label = { Text(level.key) },
          leadingIcon = if (selected) ({ Tick() }) else null,
          colors =
              FilterChipDefaults.filterChipColors(
                  containerColor = shade.container,
                  labelColor = shade.content,
                  selectedContainerColor = shade.container,
                  selectedLabelColor = shade.content,
                  selectedLeadingIconColor = shade.content,
              ),
      )
    }
  }
}

@Composable
private fun SymptomChips() {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (symptom in listOf("tiredness", "headache", "back pain")) {
      val selected = symptom == "headache"
      FilterChip(
          selected = selected,
          onClick = {},
          label = { Text(symptom) },
          leadingIcon = if (selected) ({ Tick() }) else null,
      )
    }
  }
}

@Composable
private fun SwitchRow() {
  Row(
      Modifier.fillMaxWidth()
          .heightIn(min = 54.dp)
          .toggleable(value = true, role = Role.Switch, onValueChange = {}),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text("Gentle waves behind the screen", Modifier.weight(1f))
    Switch(checked = true, onCheckedChange = null)
  }
}

@Composable
private fun SampleNavigationBar() {
  NavigationBar {
    for (tab in listOf("Home", "Log", "History", "Settings")) {
      NavigationBarItem(
          selected = tab == "Home",
          onClick = {},
          icon = { Dot() },
          label = { Text(tab) },
          colors = tidalNavigationBarItemColors(),
      )
    }
  }
}

// No icon library: the web app's bar has no icons, and these are drawn for the sample alone.

/** The mark of a selected chip. */
@Composable
private fun Tick() {
  val color = LocalContentColor.current
  Canvas(Modifier.size(FilterChipDefaults.IconSize)) {
    val corner = Offset(size.width * 0.4f, size.height * 0.72f)
    val width = 2.dp.toPx()
    drawLine(color, Offset(size.width * 0.15f, size.height * 0.48f), corner, width, StrokeCap.Round)
    drawLine(color, corner, Offset(size.width * 0.85f, size.height * 0.28f), width, StrokeCap.Round)
  }
}

/** Stands where an icon would, so that the navigation bar shows its selected indicator. */
@Composable
private fun Dot() {
  val color = LocalContentColor.current
  Canvas(Modifier.size(24.dp)) { drawCircle(color, radius = 6.dp.toPx()) }
}
