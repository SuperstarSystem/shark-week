package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.tips.TipsSentence
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A sentence and the [day] it was said, after which it is gone. */
internal data class Said(val sentence: TipsSentence, val day: LocalDate)

/** What is known of the tips requests only while the app runs. */
internal data class Progress(val busy: Boolean = false, val said: Said? = null)

/**
 * Room for one request at a time. Each one holds a [Claim], which stops counting when the request
 * is [abandon]ed: whatever it still does then changes nothing.
 *
 * [S] is what is known of the requests while the app runs: [idle] before any and after an abandon,
 * and [ended] makes of it what is left when a request is over.
 */
internal class RequestSlot<S>(
    private val scope: CoroutineScope,
    private val idle: S,
    private val ended: (S) -> S = { it },
) {
  private val lock = Any()
  private var running: Job? = null
  private var generation = 0
  private val state = MutableStateFlow(idle)

  val progress: StateFlow<S> = state.asStateFlow()

  inner class Claim(private val mine: Int) {
    val isCurrent: Boolean
      get() = synchronized(lock) { mine == generation }

    fun show(progress: S) = ifCurrent { state.value = progress }

    fun free() = ifCurrent {
      running = null
      state.value = ended(state.value)
    }

    private fun ifCurrent(change: () -> Unit) =
        synchronized(lock) { if (mine == generation) change() }
  }

  /** Runs [request], unless one is under way. It goes on when the screen is gone. */
  fun start(request: suspend (Claim) -> Unit) {
    val job =
        synchronized(lock) {
          if (running != null) return
          val claim = Claim(generation)
          scope
              .launch(start = CoroutineStart.LAZY) {
                try {
                  request(claim)
                } finally {
                  claim.free()
                }
              }
              .also { running = it }
        }
    job.start()
  }

  /** Cancels the request under way, if any, and takes back what was said. */
  fun abandon() =
      synchronized(lock) {
        generation++
        running?.cancel()
        running = null
        state.value = idle
      }
}
