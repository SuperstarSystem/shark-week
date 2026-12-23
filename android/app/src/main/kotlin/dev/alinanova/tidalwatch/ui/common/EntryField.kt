package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The space inside a field's border. */
internal val FIELD_PADDING = 12.dp

/** The web app's fields are at least this tall. */
internal val FIELD_HEIGHT = 50.dp

/** The label over a field or a row of chips. */
@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
  Text(
      text,
      modifier,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodyMedium,
  )
}

/**
 * What an [EntryField] says when it is empty, and its height. A field with no [label] has the hint
 * alone, as the web app draws one.
 */
internal data class FieldLook(val label: String?, val hint: String, val height: Dp = FIELD_HEIGHT)

/**
 * A field to type in, as the web app draws one. Its label, if it has one, is a part of it, so that
 * a screen reader says it with the field. With [onDone] it is one line, and the keyboard has "Done"
 * to call it; without, it takes as many lines as are typed.
 */
@Composable
internal fun EntryField(
    state: TextFieldState,
    look: FieldLook,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null,
) {
  var focused by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  val text = MaterialTheme.typography.bodyLarge
  val keyboard = LocalSoftwareKeyboardController.current
  BasicTextField(
      state,
      modifier.onFocusChanged { focused = it.isFocused },
      textStyle = text.copy(color = colors.onSurface),
      cursorBrush = SolidColor(colors.primary),
      lineLimits =
          if (onDone != null) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
      keyboardOptions =
          KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
          ),
      onKeyboardAction =
          onDone?.let { done ->
            KeyboardActionHandler {
              done()
              keyboard?.hide()
            }
          },
      decorator = { field ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          if (look.label != null) FieldLabel(look.label)
          Box(
              Modifier.fillMaxWidth()
                  .heightIn(min = look.height)
                  .border(
                      if (focused) 2.dp else 1.dp,
                      if (focused) colors.primary else colors.outline,
                      RoundedCornerShape(12.dp),
                  )
                  .padding(FIELD_PADDING),
              contentAlignment = if (onDone != null) Alignment.CenterStart else Alignment.TopStart,
          ) {
            if (state.text.isEmpty()) {
              Text(
                  look.hint,
                  color = colors.onSurfaceVariant,
                  style = text,
                  // A one-line field stays one line tall.
                  maxLines = if (onDone != null) 1 else Int.MAX_VALUE,
                  overflow = TextOverflow.Ellipsis,
              )
            }
            field()
          }
        }
      },
  )
}
