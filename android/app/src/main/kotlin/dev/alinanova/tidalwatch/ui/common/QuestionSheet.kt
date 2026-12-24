package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy

/** The colour of a sheet, which is the web app's card colour. */
internal val sheetColor
  @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow

/**
 * A question from the bottom of the screen: the web app's `ask`. Swiping it away, tapping outside
 * it and going back all call [onDismiss], which answers nothing. A sheet is a window of its own: a
 * [secure] one is left out of screenshots, whatever the window under it says.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    secure: Boolean = false,
    content: @Composable () -> Unit,
) {
  ModalBottomSheet(
      properties =
          if (secure) ModalBottomSheetProperties(securePolicy = SecureFlagPolicy.SecureOn)
          else ModalBottomSheetDefaults.properties,
      onDismissRequest = onDismiss,
      modifier = modifier,
      // All of it at once: half a question is no use.
      sheetState =
          rememberBottomSheetState(
              SheetValue.Hidden,
              setOf(SheetValue.Hidden, SheetValue.Expanded),
          ),
      containerColor = sheetColor,
  ) {
    content()
  }
}

/** What a [QuestionSheet] shows: the title, the intro, [content] and the buttons under it. */
@Composable
fun QuestionContent(
    title: String,
    intro: String,
    buttons: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
  Column(
      modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(start = 18.dp, top = 4.dp, end = 18.dp, bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
        title,
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        intro,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
    content()
    ButtonRow(Modifier.padding(top = 4.dp), buttons)
  }
}
