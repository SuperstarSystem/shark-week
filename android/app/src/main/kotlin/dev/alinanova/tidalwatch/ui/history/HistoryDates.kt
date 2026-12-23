package dev.alinanova.tidalwatch.ui.history

import android.text.format.DateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Locale

/** The month over the grid, such as "March 2024", as the web app writes it for [locale]. */
internal fun monthLabel(month: YearMonth, locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMy"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
        .format(month)

/** A day in full, for a screen reader, such as "Wednesday, March 20, 2024". */
internal fun fullDate(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
        .withLocale(locale)
        .withDecimalStyle(DecimalStyle.of(locale))
        .format(date)
