package dev.alinanova.tidalwatch.di

import dev.alinanova.tidalwatch.ui.common.Writes
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * "Delete everything": [first] and then each step that is [add]ed, in that order, each one tried
 * even if one before it failed.
 *
 * It takes its place in [writes], so that every save asked for before it has landed when it starts,
 * and cannot bring anything back. It runs there, not in its caller: it goes on when the screen that
 * asked for it is gone. So a step must not wait for a save of its own, which would be behind it.
 */
internal class Deletion(private val writes: Writes, first: List<suspend () -> Unit>) {
  private val steps = CopyOnWriteArrayList(first)

  fun add(step: suspend () -> Unit) {
    steps += step
  }

  /** True when every step worked. */
  suspend fun run(): Boolean {
    val worked = CompletableDeferred<Boolean>()
    writes.write {
      var all = true
      // The step first, so that it runs whatever came before.
      for (step in steps) all = attempt(step) && all
      worked.complete(all)
    }
    return worked.await()
  }
}

/** False when [step] failed. */
// Whatever a step fails with, the steps after it must still run. There is no log to write it to.
private suspend fun attempt(step: suspend () -> Unit): Boolean =
    try {
      step()
      true
    } catch (expected: Exception) {
      // Not caught when it is the queue itself that is being stopped.
      currentCoroutineContext().ensureActive()
      false
    }
