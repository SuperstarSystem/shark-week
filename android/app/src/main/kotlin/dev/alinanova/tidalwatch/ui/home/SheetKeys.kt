package dev.alinanova.tidalwatch.ui.home

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.ui.common.startedQuestion
import java.time.LocalDate

/*
 * The open sheet is kept in saved state as a short string, its kind and what it is about, such as
 * "end:2024-03-05". Nothing that is logged goes in it.
 */

private const val START = "start"
private const val END = "end"
private const val ADD = "add"
private const val STARTED = "started"

internal val HomeSheet.key: String
  get() =
      when (this) {
        HomeSheet.Start -> START
        is HomeSheet.End -> "$END:$start"
        is HomeSheet.AddEarlier -> "$ADD:$round"
        is HomeSheet.Started -> startedKey(question.day)
      }

internal fun startedKey(day: LocalDate): String = "$STARTED:$day"

/** The day a "did shark week start?" key is about, or null for another sheet's. */
internal fun askedDay(key: String): LocalDate? =
    key.takeIf { it.substringBefore(':') == STARTED }
        ?.let { LocalDate.parse(it.substringAfter(':')) }

/** The sheet of [key]; null also when there is nothing left to ask about its day. */
internal fun sheetOf(key: String?, history: History): HomeSheet? {
  val about = key?.substringAfter(':').orEmpty()
  return when (key?.substringBefore(':')) {
    START -> HomeSheet.Start
    END -> HomeSheet.End(LocalDate.parse(about))
    ADD -> HomeSheet.AddEarlier(about.toInt())
    STARTED -> startedQuestion(history, LocalDate.parse(about))?.let(HomeSheet::Started)
    else -> null
  }
}
