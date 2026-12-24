package dev.alinanova.tidalwatch.words

import android.content.Context
import dev.alinanova.tidalwatch.R
import java.util.Locale

/**
 * The English name of the language the app's words come from, such as "German", for the tips
 * request; null when the words are English. It goes by the words, not by the phone: a phone in a
 * language the app does not ship has English ones.
 */
fun Context.answerLanguage(): String? {
  val words = Locale.forLanguageTag(getString(R.string.words_language))
  return words.takeIf { it.language != Locale.ENGLISH.language }?.getDisplayLanguage(Locale.ENGLISH)
}
