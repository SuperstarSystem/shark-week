package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate

private val HEADS_UP_DAYS = 1..7
private const val DEFAULT_HEADS_UP_DAYS = 3

/**
 * The choices that go in a backup; `Settings()` gives the defaults. What is bound to one phone,
 * such as the API key and the lock, is kept elsewhere. Building one with [headsUpDays] outside 1 to
 * 7 fails.
 */
data class Settings(
    val headsUpDays: Int = DEFAULT_HEADS_UP_DAYS,
    val remindersOn: Boolean = false,
    /** The guessed start that the last heads-up was about. */
    val lastNotified: LocalDate? = null,
    val checkin: CheckinMode = CheckinMode.OFF,
    /** The day of the last check-in. */
    val lastCheckin: LocalDate? = null,
    /** The things the user wears or uses, of the suggested ones and their own. */
    val gear: List<String> = emptyList(),
    /** The things the user added to the suggested ones. */
    val customGear: List<String> = emptyList(),
    val customSymptoms: List<String> = emptyList(),
    /** A model id, such as the list of models gives. */
    val tipsModel: String = DEFAULT_TIPS_MODEL,
    val includeNotes: Boolean = false,
    val tipsOnOpen: Boolean = false,
    val theme: ThemeName = ThemeName.CLASSIC,
    /** Whether the tide background is shown. */
    val tide: Boolean = true,
) {
  init {
    require(headsUpDays in HEADS_UP_DAYS) { "Heads-up days must be from 1 to 7" }
  }

  /** A copy with [days] heads-up days, pulled into the range from 1 to 7. */
  fun withHeadsUpDays(days: Int): Settings = copy(headsUpDays = days.coerceIn(HEADS_UP_DAYS))
}
