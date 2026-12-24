package dev.alinanova.tidalwatch.ui.common

import android.app.LocaleManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/** Android's mark on a locale for the user's own first day of the week. */
private const val FIRST_DAY = "fw"

/**
 * The locale a calendar goes by: the [app]'s language, in its region or, when it has none, the
 * [phone]'s. A first day of the week that the user chose in the phone's regional preferences is on
 * the phone's locales, not the app's, and wins.
 */
internal fun calendarLocale(app: Locale, phone: Locale): Locale {
  val own = phone.getUnicodeLocaleType(FIRST_DAY) ?: app.getUnicodeLocaleType(FIRST_DAY)
  val locale = Locale.Builder().setLocale(app).setRegion(app.country.ifEmpty { phone.country })
  if (own != null) locale.setUnicodeLocaleKeyword(FIRST_DAY, own)
  return locale.build()
}

/** The day a week starts on for [locale], one of [calendarLocale]. */
internal fun firstDayOfWeek(locale: Locale): DayOfWeek = WeekFields.of(locale).firstDayOfWeek

/** [calendarLocale] of the app's language and the phone's own settings. */
internal fun Context.calendarLocale(app: Locale): Locale {
  // The phone's own list: the app's can be another, chosen for this app alone.
  val phone = getSystemService(LocaleManager::class.java).systemLocales
  return calendarLocale(app, if (phone.isEmpty) app else phone[0])
}

@Composable
internal fun calendarLocale(): Locale =
    LocalContext.current.calendarLocale(LocalConfiguration.current.locales[0])
