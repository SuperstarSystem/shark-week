package dev.alinanova.tidalwatch.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The order of things when the app comes to the front: first [finish], once for the process, then
 * [show] starts the lock, [opened] turns true and screens may show, then [onOpened]. The last two
 * are called again each later time.
 */
internal class Opening(
    scope: CoroutineScope,
    finish: suspend () -> Unit,
    private val show: () -> Unit = {},
    private val onOpened: () -> Unit,
) {
  private val finishing = scope.async(start = CoroutineStart.LAZY) { finish() }
  private val state = MutableStateFlow(false)

  /** False until what has to happen before any screen has happened. */
  val opened: StateFlow<Boolean> = state.asStateFlow()

  /** For work that needs no screen, such as a reminder job: it calls this before its own. */
  suspend fun finishFirst() = finishing.await()

  /** [onOpened] does not wait for the lock: what must, waits for it itself. */
  suspend fun follow(toFront: Flow<Unit>) = toFront.collect {
    finishFirst()
    show()
    state.value = true
    onOpened()
  }
}
