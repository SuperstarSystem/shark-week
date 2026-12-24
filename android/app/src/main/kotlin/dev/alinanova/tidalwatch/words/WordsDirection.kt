package dev.alinanova.tidalwatch.words

import android.text.TextDirectionHeuristics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import dev.alinanova.tidalwatch.R

/** The direction of the first letter in [words] that has one. */
internal fun directionOf(words: CharSequence): LayoutDirection =
    if (TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(words, 0, words.length)) LayoutDirection.Rtl
    else LayoutDirection.Ltr

/**
 * Lays [content] out in the direction of the words, which is not always the phone's: a phone in a
 * right to left language the app does not ship has English ones. The words themselves are asked,
 * with one that every language translates, because the made-up right to left language keeps the
 * language tag of English (see [wordsLocale]).
 */
@Composable
fun InTheWordsDirection(content: @Composable () -> Unit) {
  val direction = directionOf(stringResource(R.string.tab_home))
  CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
}
