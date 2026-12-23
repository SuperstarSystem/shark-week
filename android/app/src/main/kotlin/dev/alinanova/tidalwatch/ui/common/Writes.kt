package dev.alinanova.tidalwatch.ui.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The queue that every save goes through, one for the app. Saves run one at a time, in the order
 * they were made. They run in [scope], which outlives the screens, so that leaving one does not
 * lose a save.
 */
class Writes(private val scope: CoroutineScope) {
  private val mutex = Mutex()

  /**
   * Puts [block] at the end of the queue. The job ends when the block has, and also if the queue is
   * stopped before the block's turn, so that a caller who waits for it is never left hanging.
   */
  fun write(block: suspend () -> Unit): Job =
      // Undispatched, so that the place in the queue is taken before this returns. The mutex serves
      // its queue first come, first served.
      scope.launch(start = CoroutineStart.UNDISPATCHED) { mutex.withLock { block() } }
}
