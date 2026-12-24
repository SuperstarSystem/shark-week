package dev.alinanova.tidalwatch.words

import android.content.Context
import java.util.Locale

/**
 * The English name of the language the app's words come from, such as "German", for the tips
 * request; null when the words are English. It goes by the words, not by the phone (see
 * [wordsLocale]).
 */
fun Context.answerLanguage(): String? = englishNameOf(wordsLocale())

/** With the script and region, which can tell two ways of writing apart. */
internal fun englishNameOf(words: Locale): String? =
    words.takeIf { it.language != Locale.ENGLISH.language }?.getDisplayName(Locale.ENGLISH)
