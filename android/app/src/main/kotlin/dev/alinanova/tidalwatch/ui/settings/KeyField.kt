package dev.alinanova.tidalwatch.ui.settings

import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.autofill.FillableData
import androidx.compose.ui.autofill.createFromText
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.fillableData
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.inputText
import androidx.compose.ui.semantics.onAutofillText
import androidx.compose.ui.semantics.onFillData
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.FieldLabel
import dev.alinanova.tidalwatch.ui.common.widthOf

/** What is read in place of each character of the key. */
private const val MASK = "•"

/** What Material leaves free at both sides of a label on the border. */
private val LABEL_INSETS = 32.dp

/**
 * The field the key is typed into. It hides every character, the last typed one too, and Material's
 * secure field lets nothing be copied or cut out of it. The keyboard is told that it is a password
 * (no suggestions, no correcting) and not to learn from it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun KeyField(
    state: TextFieldState,
    hint: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
  NoAutofill()
  val label = stringResource(R.string.settings_key_label)
  // Material puts the label on the field's top border, which has room for one line: a longer one
  // goes above the field, as the app's other labels do.
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val room = maxWidth - LABEL_INSETS
    val onBorder = widthOf(label, MaterialTheme.typography.bodySmall) <= room
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      // Seen here, read out as the field's name below.
      if (!onBorder) FieldLabel(label, Modifier.semantics { hideFromAccessibility() })
      SecureField(state, label, onBorder, hint, onDone)
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SecureField(
    state: TextFieldState,
    label: String,
    onBorder: Boolean,
    hint: String,
    onDone: () -> Unit,
) {
  val keyboard = LocalSoftwareKeyboardController.current
  val named = if (onBorder) Modifier else Modifier.semantics { text = AnnotatedString(label) }
  val onTheBorder: @Composable TextFieldLabelScope.() -> Unit = { Text(label) }
  InterceptPlatformTextInput(NotLearned) {
    OutlinedSecureTextField(
        state,
        Modifier.fillMaxWidth().maskedAndNotFillable(state.text.length).then(named),
        label = onTheBorder.takeIf { onBorder },
        // Always small and above, so that the hint shows also when the field is not in use.
        labelPosition = TextFieldLabelPosition.Attached(alwaysMinimize = true),
        placeholder = { Text(hint) },
        textObfuscationMode = TextObfuscationMode.Hidden,
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        onKeyboardAction = {
          onDone()
          keyboard?.hide()
        },
    )
  }
}

/**
 * What Material's field hides only on screen, and what it would offer to password managers.
 *
 * Compose gives screen readers and other services the typed text as it is, so they get a dot for
 * each of the [length] characters instead. A password field also offers itself to be saved and
 * filled: this one says it holds nothing to fill, hands over no text and takes none.
 */
private fun Modifier.maskedAndNotFillable(length: Int) = semantics {
  editableText = AnnotatedString(MASK.repeat(length))
  inputText = AnnotatedString("")
  contentDataType = ContentDataType.None
  FillableData.createFromText("")?.let { fillableData = it }
  onAutofillText { false }
  onFillData { false }
}

/**
 * The same for Android's autofill: while the field is there, everything Compose draws is left out.
 * Nothing else on Settings is for filling in. It is set on the parent, because Compose's own view
 * always answers that it is to be filled.
 */
@Composable
private fun NoAutofill() {
  val host = LocalView.current.parent as? View ?: return
  DisposableEffect(host) {
    val before = host.importantForAutofill
    host.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    onDispose { host.importantForAutofill = before }
  }
}

/** Compose has no option for this flag, so it is added to what the keyboard is told. */
@OptIn(ExperimentalComposeUiApi::class)
private object NotLearned : PlatformTextInputInterceptor {
  override suspend fun interceptStartInputMethod(
      request: PlatformTextInputMethodRequest,
      nextHandler: PlatformTextInputSession,
  ): Nothing =
      nextHandler.startInputMethod(
          object : PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: EditorInfo): InputConnection =
                request.createInputConnection(outAttributes).also {
                  outAttributes.imeOptions =
                      outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
          }
      )
}
