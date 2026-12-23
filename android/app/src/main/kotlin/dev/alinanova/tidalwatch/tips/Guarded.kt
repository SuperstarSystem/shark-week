package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** What [step] failed with, or null. A cancellation of the caller is passed on. */
// Whatever a store fails with, the app goes on. There is no log to write it to.
internal suspend fun failureOf(step: suspend () -> Unit): Exception? =
    try {
      step()
      null
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      expected
    }

/**
 * Runs [block] in the queue, so that every save asked for before this call has landed, and gives
 * back what it made or throws what it threw. The block runs even if the caller is cancelled while
 * waiting, so it has to check for itself whether it is still wanted.
 */
internal suspend fun <R> Writes.await(block: suspend () -> R): R {
  val result = CompletableDeferred<R>()
  write {
    // Nothing may escape into the queue: that would stop the app.
    val failure = failureOf { result.complete(block()) }
    if (failure != null) result.completeExceptionally(failure)
  }
  return result.await()
}
