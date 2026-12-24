package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Everything [flow] emits while [changes] run, the value it had before them included. */
fun <T> emissions(flow: Flow<T>, changes: suspend () -> Unit): List<T> = runBlocking {
  val seen = mutableListOf<T>()
  // Unconfined: each value is taken in as soon as it is set, so none is skipped.
  val collecting = launch(Dispatchers.Unconfined) { flow.collect { seen.add(it) } }
  changes()
  collecting.cancel()
  seen
}
