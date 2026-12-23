package dev.alinanova.tidalwatch.ui.common

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * The words of [id] for [count]. Android picks the form by the phone's language, but the words are
 * English on every phone: one in Japanese, which has a single form, would say "1 days".
 */
fun Context.englishPlural(id: Int, count: Int, vararg args: Any): String {
  val english = Configuration().apply { setLocale(Locale.US) }
  return createConfigurationContext(english).resources.getQuantityString(id, count, *args)
}

@Composable
internal fun englishPluralResource(id: Int, count: Int, vararg args: Any): String =
    LocalContext.current.englishPlural(id, count, *args)
