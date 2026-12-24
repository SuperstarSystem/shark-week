package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.PinEntry

/** A change of the lock that asks who is there first. */
internal sealed interface LockChange {
  /** Opens the sheet for a new PIN. */
  data object NewPin : LockChange

  /** Stores the PIN that was typed twice. */
  class SavePin(val entry: PinEntry) : LockChange

  data object RemovePin : LockChange

  data class Biometric(val on: Boolean) : LockChange
}
