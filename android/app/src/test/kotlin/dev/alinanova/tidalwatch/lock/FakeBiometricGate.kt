package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.BiometricGate
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import kotlinx.coroutines.CompletableDeferred

/** The fingerprint or face of a test. */
internal class FakeBiometricGate : BiometricGate {
  var offered = true
  var answer = GateAnswer.PROVEN

  /** Whether the phone has a screen lock. */
  var screenLock = true

  var screenLockFailure: Exception? = null

  /** The `orScreenLock` of every time it was asked. */
  val asked = mutableListOf<Boolean>()

  /** An answer waits for this, when there is one. */
  var held: CompletableDeferred<Unit>? = null

  /** The removal of the key waits for this, when there is one. */
  var heldDelete: CompletableDeferred<Unit>? = null

  var deleted = 0
    private set

  var deleteFailure: Exception? = null

  var offerFailure: Exception? = null

  override fun canOffer(): Boolean {
    offerFailure?.let { throw it }
    return offered
  }

  override fun hasScreenLock(): Boolean {
    screenLockFailure?.let { throw it }
    return screenLock
  }

  override suspend fun ask(orScreenLock: Boolean): GateAnswer {
    asked += orScreenLock
    held?.await()
    return answer
  }

  override suspend fun delete() {
    heldDelete?.await()
    deleted++
    deleteFailure?.let { throw it }
  }
}
