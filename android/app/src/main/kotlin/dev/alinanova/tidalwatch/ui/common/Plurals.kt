package dev.alinanova.tidalwatch.ui.common

import android.content.Context
import android.content.res.Configuration
import android.icu.text.PluralRules
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import dev.alinanova.tidalwatch.R
import java.util.Locale

/** The counts tried for one with a wanted form. Every form but those of huge numbers has one. */
private val PROBES = 0..200

/**
 * The words of [id] for [count], in the form that the language of the words has for it. Android
 * picks the form by the phone's language, and on a phone in a language the app does not ship the
 * words are English: one in Japanese, which has a single form, would say "1 days". Numbers are
 * written as the phone's locale writes them.
 */
fun Context.plural(@PluralsRes id: Int, count: Int, vararg args: Any): String {
  val phone = resources.configuration.locales[0]
  val wordsLocale = Locale.forLanguageTag(getString(R.string.words_language))
  val wanted = PluralRules.forLocale(wordsLocale).select(count.toDouble())
  val phoneRules = PluralRules.forLocale(phone)
  // Resources give a form for a count, by the phone's rules: ask with a count that has the form.
  // That reads the words that are in use, also a pseudo-language's, which has no tag of its own.
  val probe =
      (sequenceOf(count) + PROBES.asSequence()).firstOrNull {
        phoneRules.select(it.toDouble()) == wanted
      }
  val words =
      if (probe != null) {
        resources.getQuantityText(id, probe)
      } else {
        // The phone's language has no such form at all: read the words as their own language.
        val own = Configuration(resources.configuration).apply { setLocale(wordsLocale) }
        createConfigurationContext(own).resources.getQuantityText(id, count)
      }
  return String.format(phone, words.toString(), *args)
}

/** [plural] in a composable. */
@Composable
internal fun pluralWords(@PluralsRes id: Int, count: Int, vararg args: Any): String {
  // Read so that a change of language draws the words again.
  LocalConfiguration.current
  return LocalContext.current.plural(id, count, *args)
}
