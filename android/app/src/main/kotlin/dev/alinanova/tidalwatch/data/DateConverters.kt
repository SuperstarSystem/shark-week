package dev.alinanova.tidalwatch.data

import androidx.room3.ColumnTypeConverter
import java.time.LocalDate

/** Dates are stored as text, `YYYY-MM-DD`, never as a time (HANDOFF.md section 10). */
internal class DateConverters {
  @ColumnTypeConverter fun toText(date: LocalDate?): String? = date?.toString()

  /** The parser's own error quotes the text, which is the user's date, so it is not passed on. */
  @ColumnTypeConverter
  fun toDate(text: String?): LocalDate? = text?.let {
    checkNotNull(runCatching { LocalDate.parse(it) }.getOrNull()) {
      "A stored date is not YYYY-MM-DD"
    }
  }
}
