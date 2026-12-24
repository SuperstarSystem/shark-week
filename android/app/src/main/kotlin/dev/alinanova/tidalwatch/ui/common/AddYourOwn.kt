package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import kotlinx.coroutines.flow.collectLatest

private val GAP = 10.dp

/** Room kept under the row when it is brought into view above the keyboard. */
private val ROOM_BELOW = 16.dp

/** The web app's field takes this many shares of the row, and the button one. */
private const val FIELD_SHARE = 2

/**
 * A field for something of the user's own, with "Add" beside it; [onAdd] gets what was typed. When
 * the field's hint or the button's word would not fit on its line there, the button goes under the
 * field, both the whole width, as the web app's row wraps.
 */
@Composable
internal fun AddYourOwn(look: FieldLook, onAdd: (String) -> Unit, modifier: Modifier = Modifier) {
  // Kept through a rotation and the process being ended.
  val typed = rememberTextFieldState()
  val add = {
    // Spaces alone add nothing, and stay where they were typed.
    if (typed.text.isNotBlank()) {
      onAdd(typed.text.toString())
      typed.clearText()
    }
  }
  val word = stringResource(R.string.button_add)
  val hintWidth = widthOf(look.hint, MaterialTheme.typography.bodyLarge)
  val padding = ButtonDefaults.ContentPadding
  val direction = LocalLayoutDirection.current
  val buttonWidth =
      widthOf(word, MaterialTheme.typography.labelLarge) +
          padding.calculateStartPadding(direction) +
          padding.calculateEndPadding(direction)
  WholeInViewWhenFocused(modifier) { inView ->
    BoxWithConstraints(inView) {
      val share = (maxWidth - GAP) / (FIELD_SHARE + 1)
      val beside = hintWidth + FIELD_PADDING * 2 <= share * FIELD_SHARE && buttonWidth <= share
      val field = @Composable { place: Modifier -> EntryField(typed, look, place, onDone = add) }
      val button =
          @Composable { place: Modifier ->
            TidalOutlinedButton(add, place.heightIn(min = BUTTON_HEIGHT)) { Text(word) }
          }
      if (beside) {
        Row(
            Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalAlignment = Alignment.Bottom,
        ) {
          field(Modifier.weight(FIELD_SHARE.toFloat()))
          // As tall as a field alone; under a label it keeps its own height.
          val tall = if (look.label == null) Modifier.fillMaxHeight() else Modifier
          button(Modifier.weight(1f).then(tall))
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
          field(Modifier.fillMaxWidth())
          button(Modifier.fillMaxWidth())
        }
      }
    }
  }
}

/**
 * The text field only brings its cursor into view, which leaves the lower edge of the field and of
 * the button under the keyboard. This brings the whole row ([content], given the modifier to use),
 * with room below it, when the field is focused and again as the keyboard opens and the space
 * shrinks.
 */
@Composable
private fun WholeInViewWhenFocused(
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
  val requester = remember { BringIntoViewRequester() }
  var focused by remember { mutableStateOf(false) }
  var size by remember { mutableStateOf(IntSize.Zero) }
  // The keyboard's height is read inside the effect, and only while focused: read in composition
  // it would recompose every field on every frame of the keyboard's animation.
  val ime = WindowInsets.ime
  val density = LocalDensity.current
  val room = with(density) { ROOM_BELOW.toPx() }
  LaunchedEffect(focused, size) {
    if (focused && size != IntSize.Zero) {
      snapshotFlow { ime.getBottom(density) }
          .collectLatest {
            requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + room))
          }
    }
  }
  content(
      modifier
          .onFocusChanged { focused = it.hasFocus }
          .onSizeChanged { size = it }
          .bringIntoViewRequester(requester)
  )
}

/** How wide [text] is on one line. */
@Composable
internal fun widthOf(text: String, style: TextStyle): Dp {
  val measured = rememberTextMeasurer().measure(text, style, softWrap = false)
  return with(LocalDensity.current) { measured.size.width.toDp() }
}
