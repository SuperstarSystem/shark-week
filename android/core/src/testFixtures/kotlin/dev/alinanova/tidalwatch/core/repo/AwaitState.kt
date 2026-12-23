package dev.alinanova.tidalwatch.core.repo

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** How long a case waits, in real time, for a state to be reached. */
private val LIMIT = 5.seconds

/**
 * Waits until this flow emits [expected]. What it emits before that does not matter, as a
 * repository may merge or repeat its emissions. The states in the message are made-up test data.
 */
internal suspend fun <T : Any> Flow<T>.await(expected: T, show: (T) -> String = { it.toString() }) {
  var last: T? = null
  val reached =
      withTimeoutOrNull(LIMIT) {
        first {
          last = it
          it == expected
        }
      }
  checkNotNull(reached) {
    "Expected ${show(expected)}, last seen ${last?.let(show) ?: "nothing"}"
  }
}
