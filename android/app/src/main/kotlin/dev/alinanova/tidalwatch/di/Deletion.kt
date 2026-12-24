package dev.alinanova.tidalwatch.di

import dev.alinanova.tidalwatch.ui.common.Writes
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * "Delete everything": [first] and then each step that is [add]ed, in that order, each one tried
 * even if one before it failed.
 *
 * It takes its place in [writes], so that every save asked for before it has landed when it starts,
 * and cannot bring anything back. It runs there, not in its caller: it goes on when the screen that
 * asked for it is gone. So a step must not wait for a save of its own, which would be behind it.
 *
 * While it runs, an empty [marker] file is there. It is removed at the end, whether every step
 * worked or not, so only the process dying leaves it, and then [finishCutShort] runs the delete
 * again. A step that merely failed must leave none: the question is shown again, and the user may
 * choose to keep what they have. The file is reached on [io].
 *
 * [last] runs only when every step worked, while the marker is still there. It takes away the lock,
 * which must not go while anything it guards is left.
 */
internal class Deletion(
    private val writes: Writes,
    first: List<suspend () -> Unit>,
    private val marker: () -> File,
    private val io: CoroutineContext = Dispatchers.IO,
    private val last: suspend () -> Unit = {},
) {
  private val steps = CopyOnWriteArrayList(first)

  fun add(step: suspend () -> Unit) {
    steps += step
  }

  /** True when every step and [last] worked, and the marker is gone. */
  suspend fun run(): Boolean = queued { runSteps() }

  /** Runs the delete again if the process died during one. False when that failed. */
  suspend fun finishCutShort(): Boolean = queued {
    !withContext(io) { marker().exists() } || runSteps()
  }

  private suspend fun queued(block: suspend () -> Boolean): Boolean {
    val worked = CompletableDeferred<Boolean>()
    writes.write { worked.complete(block()) }
    return worked.await()
  }

  private suspend fun runSteps(): Boolean {
    // A marker that cannot be written must not stop the delete.
    attempt { withContext(io) { marker().createNewFile() } }
    var all = true
    // The step first, so that it runs whatever came before.
    for (step in steps) all = attempt(step) && all
    all = all && attempt(last)
    // One left behind would delete what is logged from here on, so that counts as a failure.
    // Not in a "finally": a run that is cut short has to leave it.
    return attempt { withContext(io) { Files.deleteIfExists(marker().toPath()) } } && all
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
