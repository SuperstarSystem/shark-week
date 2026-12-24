package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.BiometricGate
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.PinAnswer
import dev.alinanova.tidalwatch.core.lock.PinEntry
import dev.alinanova.tidalwatch.core.lock.PinHasher
import dev.alinanova.tidalwatch.core.lock.PinRecord
import dev.alinanova.tidalwatch.core.lock.Tries
import kotlin.time.Duration

private const val MILLIS_PER_SECOND = 1000

/** Rounded up, so that no sentence asks to wait for no time. */
internal fun Duration.inWholeSecondsUp(): Int =
    ((inWholeMilliseconds + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()

/**
 * The two ways of proving who is there, for the lock screen and for Settings alike, with one count
 * of wrong tries.
 */
internal class LockDoor(
    private val keeper: LockKeeper,
    private val hasher: PinHasher,
    private val gate: BiometricGate,
) {
  /** Null when the PIN is right, else what to say. */
  suspend fun pin(entry: PinEntry): LockSentence? = keeper.alone { check(entry) }

  /**
   * Asks for fingerprint or face, or the screen lock when there is no PIN, and keeps what the
   * answer means for the lock.
   */
  suspend fun biometric(): GateAnswer {
    val orScreenLock = keeper.record.pin == null
    val answer = orElse(GateAnswer.NOT_PROVEN) { gate.ask(orScreenLock) }
    when (answer) {
      GateAnswer.PROVEN -> {
        keeper.clearTries()
        keeper.stopAsking(given = true)
      }
      GateAnswer.NO_SCREEN_LOCK -> {
        keeper.stopAsking(given = false)
        keeper.switchBiometricOff()
      }
      GateAnswer.NOT_PROVEN -> Unit
    }
    return answer
  }

  private suspend fun check(entry: PinEntry): LockSentence? {
    keeper.settle()
    val record = keeper.record
    val pin = record.pin ?: return LockSentence.NotChecked
    return waiting() ?: counted(entry, record, pin)
  }

  /** The try is written down first, so that ending the app during the check gives no free one. */
  private suspend fun counted(entry: PinEntry, record: LockRecord, pin: PinRecord): LockSentence? {
    val tried = record.copy(tries = record.tries.tried(keeper.clock()))
    val answer =
        if (keeper.write(tried)) {
          orElse(PinAnswer.NOT_CHECKED) { hasher.check(entry.read(), pin) }
        } else {
          PinAnswer.NOT_CHECKED
        }
    return when (answer) {
      PinAnswer.RIGHT -> {
        // Should this fail, a try too many stays counted, which opens nothing.
        keeper.write(record.copy(tries = Tries()))
        null
      }
      PinAnswer.WRONG -> waiting() ?: LockSentence.DidNotMatch
      PinAnswer.NOT_CHECKED -> {
        keeper.write(record)
        LockSentence.NotChecked
      }
    }
  }

  private fun waiting(): LockSentence? {
    val left = keeper.left()
    return if (left > Duration.ZERO) LockSentence.TooManyTries(left.inWholeSecondsUp()) else null
  }
}
