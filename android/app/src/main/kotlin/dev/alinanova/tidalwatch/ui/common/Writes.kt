package dev.alinanova.tidalwatch.ui.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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

  fun write(block: suspend () -> Unit) {
    // Undispatched, so that the place in the queue is taken before this returns. The mutex serves
    // its queue first come, first served.
    scope.launch(start = CoroutineStart.UNDISPATCHED) { mutex.withLock { block() } }
  }
}
