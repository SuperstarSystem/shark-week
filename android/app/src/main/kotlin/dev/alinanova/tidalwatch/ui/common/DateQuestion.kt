package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.alinanova.tidalwatch.R
import java.time.LocalDate

/** A question answered by one day: no day after [today], and none before [earliest] if given. */
data class DateQuestion(
    val title: String,
    val intro: String,
    val today: LocalDate,
    val earliest: LocalDate? = null,
)

/** "When did it start?" */
@Composable
fun startDateQuestion(today: LocalDate): DateQuestion =
    DateQuestion(
        stringResource(R.string.ask_start_title),
        stringResource(R.string.ask_start_intro),
        today,
    )

/** "When did it end?" for the shark week that started on [start]. */
@Composable
fun endDateQuestion(today: LocalDate, start: LocalDate): DateQuestion =
    DateQuestion(
        stringResource(R.string.ask_end_title),
        stringResource(R.string.ask_end_intro),
        today,
        earliest = start,
    )
