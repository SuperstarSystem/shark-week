package dev.alinanova.tidalwatch.core.lock

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

const val PIN_MIN: Int = 4
const val PIN_MAX: Int = 8

/** This many wrong tries bring a wait. */
const val TRIES_PER_ROUND: Int = 5

/** The app locks after more than this away from the screen. */
val AWAY_BEFORE_LOCK: Duration = 1.minutes

private val FIRST_WAIT = 30.seconds
private val LONGEST_WAIT = 15.minutes

/** Past this many doublings the wait is the longest one anyway, so no number overflows. */
private const val MOST_DOUBLINGS = 5

/** The wait after [rounds] rounds of wrong tries: 30 seconds, doubling, at most 15 minutes. */
fun waitAfter(rounds: Int): Duration {
  val doublings = rounds.coerceIn(1, MOST_DOUBLINGS + 1) - 1
  return minOf(FIRST_WAIT * (1 shl doublings), LONGEST_WAIT)
}

/**
 * Whether coming back [now], having gone away at [left], locks the app. Time that cannot be
 * compared, after a restart of the phone or gone backwards, locks it too.
 */
fun locksAfter(left: Moment, now: Moment): Boolean =
    !now.follows(left) || now.millis - left.millis > AWAY_BEFORE_LOCK.inWholeMilliseconds
