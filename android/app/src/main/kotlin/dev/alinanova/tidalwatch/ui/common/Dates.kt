package dev.alinanova.tidalwatch.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

private const val MILLIS_A_DAY = 86_400_000L

/**
 * A date as the web app's `nice` writes it: the weekday, the day and the month, short, in the order
 * [locale] uses.
 */
fun niceDate(date: LocalDate, locale: Locale): String = localDate(date, "EEEdMMM", locale)

/**
 * What a date field shows: [niceDate], and the year too when it is not that of [today], so that a
 * day picked in the wrong year does not look right.
 */
fun fieldDate(date: LocalDate, today: LocalDate, locale: Locale): String =
    if (date.year == today.year) niceDate(date, locale) else localDate(date, "EEEdMMMy", locale)

/**
 * The day, the month and the year, short, in the order [locale] uses: for a date that may be long
 * past, such as the day a backup was saved.
 */
fun dateWithYear(date: LocalDate, locale: Locale): String = localDate(date, "dMMMy", locale)

/** [date] with the parts that [skeleton] names, in the order and the digits [locale] uses. */
private fun localDate(date: LocalDate, skeleton: String, locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
        .format(date)

/** [niceDate] in the phone's language. */
@Composable
fun niceDate(date: LocalDate): String = niceDate(date, LocalConfiguration.current.locales[0])

/** Material's date picker counts in milliseconds, with each day at midnight UTC. */
internal fun pickerMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerDate(millis: Long): LocalDate =
    LocalDate.ofEpochDay(Math.floorDiv(millis, MILLIS_A_DAY))
