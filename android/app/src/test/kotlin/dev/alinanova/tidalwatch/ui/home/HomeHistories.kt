package dev.alinanova.tidalwatch.ui.home

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate

/** A day long past, so that no picture changes with the calendar. */
internal val HOME_TODAY: LocalDate = LocalDate.parse("2024-03-20")

private fun day(days: Long) = HOME_TODAY.plusDays(days)

private fun log(days: Long, flow: FlowLevel? = null, vararg symptoms: String) =
    day(days) to DayLog(day(days), flow, symptoms.toList(), "")

private fun week(start: Long, length: Long = 4) = SharkWeek(day(start), day(start + length))

/** Made-up histories for the screen's tests. */
internal object HomeHistories {
  val none = History()

  val oneStart = History(listOf(week(-19)))

  /** A guess six days off, with a symptom before and one after. */
  val hints =
      History(
          listOf(week(-50), week(-22)),
          mapOf(
              log(-52, null, "headache"),
              log(-24, null, "headache"),
              log(-45, null, "tiredness"),
              log(-17, null, "tiredness"),
          ),
      )

  /** A guess two days off, inside the heads-up window. */
  val headsUp = History(listOf(week(-54), week(-26)))

  /** Day 3 of a shark week. */
  val active =
      History(
          listOf(week(-58), week(-30), SharkWeek(day(-2), null)),
          mapOf(
              log(-2, FlowLevel.LIGHT, "cramps"),
              log(-1, FlowLevel.MEDIUM, "tiredness"),
              log(0, FlowLevel.MEDIUM, "cramps", "tiredness"),
          ),
      )

  val startCard = History(listOf(week(-50)), mapOf(log(-1, FlowLevel.SPOTTING)))

  /** A full day: everything at once, with symptoms as long as they can be. */
  val busy =
      History(
          listOf(week(-54), week(-26)),
          mapOf(
              log(
                  0,
                  FlowLevel.NONE,
                  "sore knees after a long walk",
                  "a very tired and heavy feeling today",
                  "headache",
                  "cold hands and cold feet all afternoon!!",
                  "nausea",
              ),
              log(-1, FlowLevel.SPOTTING, "back pain"),
          ),
      )
}

/** The state of [history] on [HOME_TODAY], with no sheet. */
internal fun homeStateOf(history: History) = homeState(history, Settings(), HOME_TODAY, null)
