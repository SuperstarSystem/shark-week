package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** The web app's buttons are at least this tall. */
internal val BUTTON_HEIGHT = 54.dp

private val GAP = 10.dp
private const val DISABLED_ALPHA = 0.5f

/**
 * The app's outlined button. Material would write its label in the accent, which is hard to read in
 * some themes. A [danger] one, which removes something, is in the error colour.
 */
@Composable
fun TidalOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val label = if (danger) colors.error else colors.onSurface
  OutlinedButton(
      onClick = onClick,
      modifier = modifier,
      enabled = enabled,
      contentPadding = contentPadding,
      // Filled like a card, as in the web app, so that the tide does not run through the button.
      colors =
          ButtonDefaults.outlinedButtonColors(
              containerColor = colors.surfaceContainerLow,
              contentColor = label,
              disabledContainerColor = colors.surfaceContainerLow,
              // The web app's half-faded look: Material's own is lost on a card.
              disabledContentColor = label.copy(alpha = DISABLED_ALPHA),
          ),
      border =
          if (danger) {
            // Fades with the label.
            BorderStroke(1.dp, colors.error.copy(alpha = if (enabled) 1f else DISABLED_ALPHA))
          } else {
            ButtonDefaults.outlinedButtonBorder()
          },
      content = content,
  )
}

/**
 * Buttons side by side, each as wide as the others and at least [BUTTON_HEIGHT] tall. When a label
 * would not fit on its line, as with a large font, they stack, each the whole width.
 */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  Layout(content, modifier, ButtonRowPolicy)
}

private object ButtonRowPolicy : MeasurePolicy {
  override fun MeasureScope.measure(
      measurables: List<Measurable>,
      constraints: Constraints,
  ): MeasureResult {
    val gap = GAP.roundToPx()
    val width = constraints.maxWidth
    val share = (width - gap * (measurables.size - 1)) / measurables.size.coerceAtLeast(1)
    val side = measurables.all { it.widest() <= share }
    val wide = if (side) share else width
    val each = Constraints(minWidth = wide, maxWidth = wide, minHeight = BUTTON_HEIGHT.roundToPx())
    val placeables = measurables.map { it.measure(each) }
    val height =
        if (side) placeables.maxOfOrNull { it.height } ?: 0
        else placeables.sumOf { it.height } + gap * (placeables.size - 1)
    return layout(width, height) {
      var at = 0
      for (placeable in placeables) {
        if (side) placeable.placeRelative(at, 0) else placeable.placeRelative(0, at)
        at += gap + if (side) placeable.width else placeable.height
      }
    }
  }

  private fun IntrinsicMeasurable.widest() = maxIntrinsicWidth(Constraints.Infinity)
}
