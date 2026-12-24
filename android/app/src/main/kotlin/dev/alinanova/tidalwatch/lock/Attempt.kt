package dev.alinanova.tidalwatch.lock

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** False when [step] failed. There is no log to write the failure to. */
internal suspend fun attempt(step: suspend () -> Unit): Boolean =
    orElse(false) {
      step()
      true
    }

/**
 * What [block] gives, or [otherwise] when it throws. The lock fails closed: nothing that goes wrong
 * may end the app or count as a proof, so [otherwise] is always the answer that opens nothing.
 */
internal suspend fun <R> orElse(otherwise: R, block: suspend () -> R): R =
    try {
      block()
    } catch (expected: Exception) {
      // Not caught when it is the caller that is being stopped.
      currentCoroutineContext().ensureActive()
      otherwise
    }
