package dev.alinanova.tidalwatch.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import java.time.LocalDate

private val GAP = 10.dp

/** The web app's field takes this many shares of the row, and the button one. */
private const val FIELD_SHARE = 2

/**
 * A field for a symptom of the user's own, with "Add" beside it. When the field's hint or the
 * button's word would not fit on its line there, the button goes under the field, both the whole
 * width, as the web app's row wraps.
 */
@Composable
internal fun AddYourOwn(
    day: LocalDate,
    onEvent: (LogEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  // Kept through a rotation and the process being ended.
  val typed = rememberTextFieldState()
  val add = {
    // Spaces alone add nothing, and stay where they were typed.
    if (typed.text.isNotBlank()) {
      onEvent(LogEvent.SymptomAdded(day, typed.text.toString()))
      typed.clearText()
    }
  }
  val look = FieldLook(stringResource(R.string.log_add_own), stringResource(R.string.log_add_hint))
  val word = stringResource(R.string.button_add)
  val hintWidth = widthOf(look.hint, MaterialTheme.typography.bodyLarge)
  val padding = ButtonDefaults.ContentPadding
  val direction = LocalLayoutDirection.current
  val buttonWidth =
      widthOf(word, MaterialTheme.typography.labelLarge) +
          padding.calculateLeftPadding(direction) +
          padding.calculateRightPadding(direction)
  BoxWithConstraints(modifier) {
    val share = (maxWidth - GAP) / (FIELD_SHARE + 1)
    val beside = hintWidth + FIELD_PADDING * 2 <= share * FIELD_SHARE && buttonWidth <= share
    val field = @Composable { place: Modifier -> LogField(typed, look, place, onDone = add) }
    val button =
        @Composable { place: Modifier ->
          TidalOutlinedButton(add, place.heightIn(min = BUTTON_HEIGHT)) { Text(word) }
        }
    if (beside) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(GAP),
          verticalAlignment = Alignment.Bottom,
      ) {
        field(Modifier.weight(FIELD_SHARE.toFloat()))
        button(Modifier.weight(1f))
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
        field(Modifier.fillMaxWidth())
        button(Modifier.fillMaxWidth())
      }
    }
  }
}

/** How wide [text] is on one line. */
@Composable
private fun widthOf(text: String, style: TextStyle): Dp {
  val measured = rememberTextMeasurer().measure(text, style, softWrap = false)
  return with(LocalDensity.current) { measured.size.width.toDp() }
}
