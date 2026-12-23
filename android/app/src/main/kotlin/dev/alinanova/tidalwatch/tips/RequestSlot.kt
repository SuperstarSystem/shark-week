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

/** What is known of the requests only while the app runs. */
internal data class Progress(val busy: Boolean = false, val said: Said? = null)

/**
 * Room for one request at a time. Each one holds a [Claim], which stops counting when the request
 * is [abandon]ed: whatever it still does then changes nothing.
 */
internal class RequestSlot(private val scope: CoroutineScope) {
  private val lock = Any()
  private var running: Job? = null
  private var generation = 0
  private val state = MutableStateFlow(Progress())

  val progress: StateFlow<Progress> = state.asStateFlow()

  inner class Claim(private val mine: Int) {
    val isCurrent: Boolean
      get() = synchronized(lock) { mine == generation }

    fun show(progress: Progress) = ifCurrent { state.value = progress }

    fun free() = ifCurrent {
      running = null
      state.value = state.value.copy(busy = false)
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
        state.value = Progress()
      }
}
