package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.themeSwatches
import dev.alinanova.tidalwatch.words.themeLabel

private val GAP = 10.dp
private val TILE_SHAPE = RoundedCornerShape(14.dp)
private val SWATCH_SHAPE = RoundedCornerShape(8.dp)

/** The web app's half-clear grey around the preview colours, which shows on any of them. */
private val SWATCH_LINE = Color(0x80808080)

/** The web app's "Colour theme" card: two themes to a row. Tapping one applies it at once. */
@Composable
internal fun ThemeCard(
    selected: ThemeName,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  SettingsCard(stringResource(R.string.settings_theme_title), modifier) {
    Layout(
        content = {
          for (theme in ThemeName.entries) {
            ThemeTile(
                theme,
                theme == selected,
                { onEvent(SettingsEvent.ThemeTapped(theme)) },
            )
          }
        },
        modifier = Modifier.selectableGroup(),
        measurePolicy = TilePolicy,
    )
  }
}

/**
 * Two tiles to a row, both as tall as the taller one, as the web app's grid. When a word of a name
 * would not fit on its line there, as with the largest font on a narrow phone, one to a row.
 */
private object TilePolicy : MeasurePolicy {
  override fun MeasureScope.measure(
      measurables: List<Measurable>,
      constraints: Constraints,
  ): MeasureResult {
    val gap = GAP.roundToPx()
    val half = (constraints.maxWidth - gap) / 2
    // The narrowest a tile can be is as wide as the longest word of its name.
    val two = measurables.all { it.minIntrinsicWidth(Constraints.Infinity) <= half }
    val width = if (two) half else constraints.maxWidth
    val rows =
        measurables.chunked(if (two) 2 else 1).map { row ->
          val height = row.maxOf { it.maxIntrinsicHeight(width) }
          row.map { it.measure(Constraints.fixed(width, height)) }
        }
    val height = rows.sumOf { it.first().height } + gap * (rows.size - 1)
    return layout(constraints.maxWidth, height) {
      var y = 0
      for (row in rows) {
        row.forEachIndexed { column, tile -> tile.placeRelative(column * (width + gap), y) }
        y += row.first().height + gap
      }
    }
  }
}

/** The preview colours over the name. The selected one has a thick border and a heavier name. */
@Composable
private fun ThemeTile(
    theme: ThemeName,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val border =
      if (selected) BorderStroke(3.dp, colors.primary)
      else BorderStroke(1.dp, colors.outlineVariant)
  Column(
      modifier
          .clip(TILE_SHAPE)
          .selectable(selected, role = Role.RadioButton, onClick = onClick)
          .border(border, TILE_SHAPE)
          .heightIn(min = 84.dp)
          // Room for the thick border, so that selecting moves nothing.
          .padding(11.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Swatches(themeSwatches(theme))
    Text(themeLabel(theme), fontWeight = if (selected) FontWeight.SemiBold else null)
  }
}

/**
 * Decoration: the name beside it is what is read. It is a picture, and some are flags, so it keeps
 * its order in a right to left language.
 */
@Composable
private fun Swatches(swatches: List<Color>, modifier: Modifier = Modifier) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(SWATCH_SHAPE)
            .border(1.dp, SWATCH_LINE, SWATCH_SHAPE)
    ) {
      for (color in swatches) Box(Modifier.weight(1f).fillMaxHeight().background(color))
    }
  }
}
