package dev.alinanova.tidalwatch.ui.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The queue that every save goes through, one for the app. Saves run one at a time, in the order
 * they were made. They run in [scope], which outlives the screens, so that leaving one does not
 * lose a save.
 *
 * A save that fails is dropped: the screens show what is stored, so the change is seen not to have
 * been made, and [failures] has it to say. It does not stop the app, and it is not tried again. One
 * that fails as it finds the database damaged, which [setAsides] counts, is not said: Home tells of
 * that, in words of its own. Work that nobody asked for, or that has its own words for a failure,
 * catches what it fails with before the queue does.
 */
class Writes(
    private val scope: CoroutineScope,
    private val failures: Failures = Failures(),
    private val setAsides: () -> Int = { 0 },
) {
  private val mutex = Mutex()

  private val turns = MutableStateFlow(0)

  /** Goes up each time a block has had its turn. */
  val done: StateFlow<Int> = turns.asStateFlow()

  /**
   * Puts [block] at the end of the queue. The job ends when the block has, and also if the queue is
   * stopped before the block's turn, so that a caller who waits for it is never left hanging.
   */
  // Whatever a save fails with, the app goes on. There is no log to write it to.
  fun write(block: suspend () -> Unit): Job =
      // Undispatched, so that the place in the queue is taken before this returns. The mutex serves
      // its queue first come, first served.
      scope.launch(start = CoroutineStart.UNDISPATCHED) {
        mutex.withLock {
          val before = setAsides()
          try {
            block()
          } catch (expected: Exception) {
            // Not caught when it is the queue itself that is being stopped.
            currentCoroutineContext().ensureActive()
            say(expected, before)
          } finally {
            turns.update { it + 1 }
          }
        }
      }

  /**
   * For a block of this queue that has a place of its own to say that [save] failed, and may find
   * that place gone. Runs [save]: null when it worked, or else what says the failure after all, by
   * the queue's rule, and returns whether it was taken to be said.
   */
  // As in [write].
  suspend fun attempt(save: suspend () -> Unit): (() -> Boolean)? {
    val before = setAsides()
    return try {
      save()
      null
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      // Looked at now: the database may be set aside again by the time this is said.
      val after = setAsides()
      ({ say(expected, before, after) })
    }
  }

  /** False when [failure] is not said: see the class, and [Failures.say]. */
  private fun say(
      failure: Exception,
      setAsidesBefore: Int,
      setAsidesAfter: Int = setAsides(),
  ): Boolean =
      when {
        failure is ReadFailed -> failures.say(Failure.READ)
        setAsidesAfter == setAsidesBefore -> failures.say(Failure.SAVE)
        else -> false
      }
}
