package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.saveable.Saver
import java.time.LocalDate

/** Keeps a date through a rotation and the process being ended. */
internal val LocalDateSaver =
    Saver<LocalDate, String>(save = { it.toString() }, restore = { LocalDate.parse(it) })

/** The same for the two days of a range. No end is kept as an empty string. */
internal val RangeDaysSaver =
    Saver<RangeDays, List<String>>(
        save = { listOf(it.start.toString(), it.end?.toString().orEmpty()) },
        restore = { (start, end) ->
          RangeDays(LocalDate.parse(start), end.takeIf { it.isNotEmpty() }?.let(LocalDate::parse))
        },
    )
