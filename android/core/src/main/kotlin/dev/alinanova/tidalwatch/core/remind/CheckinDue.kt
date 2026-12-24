package dev.alinanova.tidalwatch.core.remind

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Check-ins are shown from 9:00 to 20:59. */
private val CHECKIN_HOURS = 9..20

/** A start with no end is active for check-ins this many days after it. */
private val OPEN_DAYS = 0L..10L

/** Outside an active shark week: the days between two check-ins, and the chance of one. */
private const val QUIET_DAYS = 3
private const val CHANCE = 0.5

/**
 * The web app's `shouldCheckin` and the list choice of `checkInMaybe`: null when no check-in should
 * be shown now. [hour] is from 0 to 23 and [random] from 0 up to 1.
 */
fun checkinDue(
    history: History,
    settings: Settings,
    today: LocalDate,
    hour: Int,
    random: Double,
): Checkin? {
  val latest = history.sharkWeeks.lastOrNull()
  val due =
      mayCheckIn(history, settings, today, hour) &&
          (isActive(latest, today) ||
              settings.checkin == CheckinMode.MORE &&
                  nowAndThen(settings.lastCheckin, today, random))
  return if (due) listFor(latest, today) else null
}

/** Whether a check-in could be shown at all: on, in the daytime and with nothing yet today. */
private fun mayCheckIn(history: History, settings: Settings, today: LocalDate, hour: Int): Boolean =
    settings.checkin != CheckinMode.OFF &&
        hour in CHECKIN_HOURS &&
        settings.lastCheckin != today &&
        // As in the web app, a day logged ahead hides that today is logged.
        history.logs.keys.maxOrNull() != today

/** Not the same as `activeStart`: an end keeps its shark week active up to that day. */
private fun isActive(latest: SharkWeek?, today: LocalDate): Boolean {
  if (latest == null) return false
  return if (latest.end != null) today >= latest.start && today <= latest.end
  else ChronoUnit.DAYS.between(latest.start, today) in OPEN_DAYS
}

private fun nowAndThen(lastCheckin: LocalDate?, today: LocalDate, random: Double): Boolean =
    (lastCheckin == null || ChronoUnit.DAYS.between(lastCheckin, today) >= QUIET_DAYS) &&
        random < CHANCE

/** Wider than "active": a start with no end counts however old it is. */
private fun listFor(latest: SharkWeek?, today: LocalDate): Checkin {
  val inWeek =
      latest != null && today >= latest.start && (latest.end == null || today <= latest.end)
  return if (inWeek) Checkin.SHARK else Checkin.OTHER
}
