package dev.alinanova.tidalwatch.ui.home

import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.predict.SymptomHint
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import java.time.LocalDate

/** What Home shows. Values, not sentences: the screen has the words. */
data class HomeState(
    val today: LocalDate,
    val status: HomeStatus,
    /** A symptom often logged before a shark week; only with a guess to be before. */
    val hintBefore: SymptomHint?,
    /** A symptom often logged after a shark week. */
    val hintAfter: String?,
    /** Whether the heads-up banner shows. The screen picks its words, and the fact, by [today]. */
    val headsUp: Boolean,
    /** The "did shark week start?" card. */
    val startCard: StartCard?,
    val loggedToday: Boolean,
    val quick: QuickCard,
    val sheet: HomeSheet?,
    /** The logs could not be opened and were set aside, and the user has not said "OK" yet. */
    val logsSetAside: Boolean = false,
    /** The logs came back without the app lock, and the user has not said "OK" yet. */
    val lockNotRestored: Boolean = false,
)

/** The web app's status lines, in the order it tries them. */
sealed interface HomeStatus {
  data class Active(val day: Int, val started: LocalDate) : HomeStatus

  /** [days] to the guess, which may be anything from [low] to [high] days off. */
  data class Ahead(val days: Int, val low: Int, val high: Int) : HomeStatus

  data object MaybeToday : HomeStatus

  data object Late : HomeStatus

  /** So long past the guess that there is none to give. */
  data object LongAgo : HomeStatus

  /** There are starts, but no gap between them that counts. */
  data object NeedMore : HomeStatus

  data object NoStart : HomeStatus
}

/** The latest of the last days with flow that no shark week covers. */
data class StartCard(val day: LocalDate, val flow: FlowLevel)

/** The quick card. [flows] says whether the flow chips are shown. */
data class QuickCard(
    val flows: Boolean,
    val flow: FlowLevel?,
    val symptoms: List<String>,
    val selected: Set<String>,
)

/** The sheet that is open over Home. */
sealed interface HomeSheet {
  data object Start : HomeSheet

  /** [start] is the shark week that was active when the sheet was opened. */
  data class End(val start: LocalDate) : HomeSheet

  /** Each [round] is a fresh sheet: it opens again after each one added. */
  data class AddEarlier(val round: Int) : HomeSheet

  data class Started(val question: StartedQuestion) : HomeSheet
}
