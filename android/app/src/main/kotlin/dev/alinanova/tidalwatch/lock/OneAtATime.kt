package dev.alinanova.tidalwatch.lock

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Runs one thing at a time for the card of Settings, and knows whether what it began is still
 * wanted. [done] is called when something that is still wanted has ended. Used on the main thread,
 * which is [scope]'s.
 */
internal class OneAtATime(private val scope: CoroutineScope, private val done: () -> Unit) {
  var busy = false
    private set

  /** Goes up each time everything is dropped, so that a late answer to it is dropped too. */
  private var turn = 0

  /** [block] is told whether what it began is still wanted. */
  fun run(block: suspend (still: () -> Boolean) -> Unit) {
    busy = true
    val mine = turn
    scope.launch {
      try {
        block { mine == turn }
      } finally {
        if (mine == turn) {
          busy = false
          done()
        }
      }
    }
  }

  fun drop() {
    turn++
    busy = false
  }
}
