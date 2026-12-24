package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.repo.ApiKeyReader
import dev.alinanova.tidalwatch.core.repo.ApiKeyStore
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tips.buildSummary
import dev.alinanova.tidalwatch.core.tips.tipsRequestText
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** The stores that tips are made from and kept in. */
internal class TipsStores(
    val keys: ApiKeyStore,
    val reader: ApiKeyReader,
    val tips: TipsStore,
    val logs: LogRepository,
    val settings: SettingsRepository,
    /** The language to ask for, read as each request is put together. */
    val answerIn: () -> String? = { null },
)

/**
 * A request ready to be sent; [mark] is there when it is the one made on opening. Not a data class:
 * printing it must not show the key or the text.
 */
internal class Question(
    val key: String,
    val model: String,
    val text: String,
    val mark: OpeningMark? = null,
)

/** What a tap sends, or null when there is no key. More tips are asked for with those showing. */
internal suspend fun TipsStores.tapQuestion(today: LocalDate): Question? {
  val key = reader.read() ?: return null
  return question(key, today, tips.kept.first().tipsOn(today))
}

/** A first look at whether opening the app is to send anything. [openingQuestion] decides. */
internal suspend fun TipsStores.mayAskOnOpening(today: LocalDate): Boolean =
    settings.settings.first().tipsOnOpen && tips.kept.first().openedOn != today

/**
 * What opening the app sends, or null when nothing is to be sent. [today] is marked by the time
 * this returns, so that whatever happens next there is no second request today.
 */
internal suspend fun TipsStores.openingQuestion(today: LocalDate): Question? {
  val on = settings.settings.first().tipsOnOpen
  val key = if (on) reader.read() else null
  val ready = key?.let { question(it, today, alreadyGiven = "") }
  // Marked last, so that a failure to put the text together does not use up the day.
  return ready?.let {
    tips.markOpened(today)?.let { mark -> Question(ready.key, ready.model, ready.text, mark) }
  }
}

/** New tips go under the ones showing, so that nothing on screen disappears. */
internal suspend fun TipsStores.addTips(today: LocalDate, text: String) {
  val showing = tips.kept.first().tipsOn(today)
  tips.keep(today, if (showing.isEmpty()) text else "$showing\n\n$text")
}

private suspend fun TipsStores.question(
    key: String,
    today: LocalDate,
    alreadyGiven: String,
): Question {
  val chosen = settings.settings.first()
  val summary = buildSummary(logs.history.first(), chosen, today)
  return Question(key, chosen.tipsModel, tipsRequestText(summary, alreadyGiven, answerIn()))
}
