package dev.alinanova.tidalwatch.core.lock

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** A wait of [millis] that began [from]. */
data class Wait(val millis: Long, val from: Moment)

/**
 * The wrong tries of the PIN: [wrong] in the round under way, [rounds] already filled, and the wait
 * the last full round brought. It is stored, so closing the app gives no free try.
 */
data class Tries(val wrong: Int = 0, val rounds: Int = 0, val wait: Wait? = null) {
  /**
   * These tries with one more wrong one. It is stored before the slow check of the PIN, so that a
   * try is used even if the app is closed during it.
   */
  fun tried(now: Moment): Tries {
    if (wrong + 1 < TRIES_PER_ROUND) {
      // A wait that is over is dropped, or a restart of the phone would bring it back.
      return copy(wrong = wrong + 1, wait = wait.takeIf { leftAt(now) > Duration.ZERO })
    }
    val filled = if (rounds < Int.MAX_VALUE) rounds + 1 else rounds
    return Tries(
        wrong = 0,
        rounds = filled,
        wait = Wait(waitAfter(filled).inWholeMilliseconds, now),
    )
  }

  /**
   * What is left of the wait, zero when there is none. After a restart of the phone, or with time
   * gone backwards, the whole wait is left.
   */
  fun leftAt(now: Moment): Duration {
    val running = wait ?: return Duration.ZERO
    val gone = if (now.follows(running.from)) now.millis - running.from.millis else 0
    return (running.millis - gone).coerceAtLeast(0).milliseconds
  }

  /**
   * These tries with the wait counted from [now], if it cannot be counted from where it began.
   * Keeping the result lets such a wait run down.
   */
  fun startedAgainAt(now: Moment): Tries {
    val running = wait
    return if (running == null || now.follows(running.from)) this
    else copy(wait = running.copy(from = now))
  }
}
