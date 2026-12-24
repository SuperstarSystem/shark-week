package dev.alinanova.tidalwatch.words

import android.content.Context
import dev.alinanova.tidalwatch.R
import java.util.Locale

/**
 * The language the app's words come from, which is not always the phone's: a phone in a language
 * the app does not ship has English ones.
 */
fun Context.wordsLocale(): Locale = Locale.forLanguageTag(getString(R.string.words_language))
