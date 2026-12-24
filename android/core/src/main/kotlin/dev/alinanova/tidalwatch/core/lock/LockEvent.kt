package dev.alinanova.tidalwatch.core.lock

/** What can be done on the lock screen. */
sealed interface LockEvent {
  data class Digit(val digit: Int) : LockEvent, PadKey

  data object Delete : LockEvent, PadKey

  data object Ok : LockEvent, PadKey

  data object BiometricTapped : LockEvent

  data object ForgotTapped : LockEvent

  data object KeepTrying : LockEvent

  data object DeleteTapped : LockEvent

  data object DeleteConfirmed : LockEvent

  data object DeleteCancelled : LockEvent

  /** The "OK" under the sentence that the phone has no screen lock. */
  data object NoticeRead : LockEvent
}
