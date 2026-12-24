package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R

/** The widest the pad and the buttons beside it grow, as in the web app. */
internal val PAD_WIDTH = 320.dp

/** The web app's pad keys. */
internal val KEY_HEIGHT = 68.dp

private val DIGIT_ROWS = listOf(1..3, 4..6, 7..9)
private val KEY_GAP = 12.dp
private val DOT_SIZE = 14.dp
private val DOT_GAP = 10.dp
private val DOTS_HEIGHT = 24.dp

/** Room for two lines, so that the keys do not move when a sentence comes or goes. */
private val STATUS_HEIGHT = 48.dp
private val PROGRESS_SIZE = 24.dp

/** What the keys of a [NumberPad] do. */
class PadKeys(
    val onDigit: (Int) -> Unit,
    val onDelete: () -> Unit,
    val onOk: () -> Unit,
)

/**
 * The app's own number pad for a PIN, so that no keyboard learns it: the dots, the status line and
 * the keys. It is told only how many digits are [typed], never which. [busy] and [counting] are as
 * for [StatusLine].
 */
@Composable
fun NumberPad(
    typed: Int,
    enabled: Boolean,
    sentence: String,
    keys: PadKeys,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    counting: Boolean = false,
) {
  Column(
      modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(KEY_GAP),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Dots(typed)
    StatusLine(sentence, busy = busy, counting = counting)
    // The keys stay where they are in a right to left language too, as on Android's own lock
    // screen: the hand knows them by place.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Keys(enabled, keys)
    }
  }
}

@Composable
private fun ColumnScope.Keys(enabled: Boolean, keys: PadKeys) {
  for (row in DIGIT_ROWS) {
    KeyRow { for (digit in row) Digit(digit, enabled, keys.onDigit, Modifier.weight(1f)) }
  }
  KeyRow {
    Key(keys.onDelete, enabled, Modifier.weight(1f)) {
      Icon(
          painterResource(R.drawable.ic_backspace),
          stringResource(R.string.button_delete_digit),
          Modifier.size(32.dp),
      )
    }
    Digit(0, enabled, keys.onDigit, Modifier.weight(1f))
    Key(keys.onOk, enabled, Modifier.weight(1f)) {
      Text(stringResource(R.string.button_ok), style = MaterialTheme.typography.titleLarge)
    }
  }
}

/**
 * The sentence under the dots, read out when it changes. While it is [counting] down a wait, it is
 * read out as the wait starts and not at each second after; the sentence that ends the wait is read
 * out again. While [busy] with no sentence, a small ring shows that something is going on.
 */
@Composable
fun StatusLine(
    sentence: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    counting: Boolean = false,
) {
  // The sentence the wait began with.
  val first = remember(counting) { sentence }
  val announced = !counting || sentence == first
  Box(modifier.fillMaxWidth().heightIn(min = STATUS_HEIGHT), Alignment.Center) {
    Text(
        sentence,
        Modifier.semantics { if (announced) liveRegion = LiveRegionMode.Polite },
        textAlign = TextAlign.Center,
    )
    if (busy && sentence.isEmpty()) {
      CircularProgressIndicator(Modifier.size(PROGRESS_SIZE), strokeWidth = 3.dp)
    }
  }
}

/** A dot for each digit typed. Read aloud, they say how many. */
@Composable
private fun Dots(typed: Int) {
  val spoken = pluralWords(R.plurals.lock_digits_typed, typed, typed)
  Row(
      Modifier.fillMaxWidth().height(DOTS_HEIGHT).semantics {
        contentDescription = spoken
        liveRegion = LiveRegionMode.Polite
      },
      Arrangement.spacedBy(DOT_GAP, Alignment.CenterHorizontally),
      Alignment.CenterVertically,
  ) {
    repeat(typed) {
      Box(Modifier.size(DOT_SIZE).background(MaterialTheme.colorScheme.primary, CircleShape))
    }
  }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) {
  // Only the keys are held to the pad's width: a sentence reads better with more.
  Row(
      Modifier.widthIn(max = PAD_WIDTH).fillMaxWidth(),
      Arrangement.spacedBy(KEY_GAP),
      content = content,
  )
}

@Composable
private fun Digit(
    digit: Int,
    enabled: Boolean,
    onDigit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
  Key({ onDigit(digit) }, enabled, modifier) {
    Text(localNumber(digit), style = MaterialTheme.typography.headlineMedium)
  }
}

@Composable
private fun Key(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
  TidalOutlinedButton(
      onClick,
      modifier.heightIn(min = KEY_HEIGHT),
      enabled = enabled,
      // The label has the whole key, which a large font needs.
      contentPadding = PaddingValues(4.dp),
      content = content,
  )
}
