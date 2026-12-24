package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.PinAnswer
import dev.alinanova.tidalwatch.core.lock.PinHasher
import dev.alinanova.tidalwatch.core.lock.PinRecord
import kotlinx.coroutines.CompletableDeferred

/** A quick hasher for tests. Its records say nothing about the PIN: it remembers them itself. */
internal class FakePinHasher : PinHasher {
  private val pins = mutableMapOf<PinRecord, String>()
  private var made = 0

  /** As a Keystore that fails: nothing is made and nothing is checked. */
  var broken = false

  /** A check waits for this, when there is one. */
  var held: CompletableDeferred<Unit>? = null

  /** The making of a record waits for this, when there is one. */
  var heldMake: CompletableDeferred<Unit>? = null

  var checks = 0
    private set

  var deleted = 0
    private set

  var deleteFailure: Exception? = null

  override suspend fun make(pin: String): PinRecord? {
    if (broken) return null
    heldMake?.await()
    made++
    return PinRecord("salt-$made", 1, "hash-$made").also { pins[it] = pin }
  }

  override suspend fun check(pin: String, record: PinRecord): PinAnswer {
    checks++
    held?.await()
    val kept = pins[record]
    return when {
      broken || kept == null -> PinAnswer.NOT_CHECKED
      kept == pin -> PinAnswer.RIGHT
      else -> PinAnswer.WRONG
    }
  }

  override suspend fun delete() {
    deleted++
    deleteFailure?.let { throw it }
    pins.clear()
  }
}
