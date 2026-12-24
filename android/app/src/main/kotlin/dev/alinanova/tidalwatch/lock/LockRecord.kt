package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.PinRecord
import dev.alinanova.tidalwatch.core.lock.Tries

/**
 * What is stored of the lock: the [pin] if one is set, the two switches [biometric] and [hide], and
 * the wrong [tries].
 */
internal data class LockRecord(
    val pin: PinRecord?,
    val biometric: Boolean,
    val hide: Boolean,
    val tries: Tries,
) {
  /** Whether a PIN or fingerprint or face is on. */
  val on: Boolean
    get() = pin != null || biometric
}

/** What reading the lock's file gives. */
internal sealed interface StoredLock {
  /** There is no file, so no lock was ever set. */
  data object Absent : StoredLock

  data class Holds(val record: LockRecord) : StoredLock

  /** There is something, and it cannot be read. The app must stay locked. */
  data object Unreadable : StoredLock
}
