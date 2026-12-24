package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.repo.LogRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen

/** What the app says went wrong. */
enum class Failure {
  SAVE,
  READ,
}

/**
 * The failure that is still to be said, one for the app: the newest, so that a run of them never
 * piles up. Nothing is kept for later from while the app is away: what has gone wrong then is not
 * said on coming back, when it is old news.
 */
class Failures {
  private val state = MutableStateFlow<Failure?>(null)
  private var away = false

  /**
   * How often the app has come back to the screen after leaving it. What was said before the last
   * time may never have been seen.
   */
  @get:Synchronized
  var returns = 0
    private set

  val waiting: StateFlow<Failure?> = state.asStateFlow()

  @Synchronized
  fun say(failure: Failure) {
    if (!away) state.value = failure
  }

  /** [failure] has been on the screen. A newer one stays. */
  fun said(failure: Failure) {
    state.compareAndSet(failure, null)
  }

  /** The app left the screen. */
  @Synchronized
  fun wentAway() {
    away = true
    state.value = null
  }

  /** The app is on the screen again. */
  @Synchronized
  fun cameBack() {
    if (away) returns++
    away = false
  }
}

/** A read that failed inside a save, so that it is not told as a save that failed. */
class ReadFailed(cause: Exception) : Exception(cause)

/** As [LogRepository.read], where a save has just been made. */
suspend fun LogRepository.readAfterSave(): History =
    try {
      read()
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      throw ReadFailed(expected)
    }

/**
 * As [LogRepository.read], or null when that fails: for what can be left as it is, where the
 * screen's history says what is wrong.
 */
suspend fun LogRepository.readOrNull(): History? =
    try {
      read()
    } catch (expected: Exception) {
      currentCoroutineContext().ensureActive()
      null
    }

/**
 * These logs, for the screens: a [LogRepository.history] that fails says so, once, and gives
 * nothing more, so that the screen goes on showing what it has. It is collected again after the
 * next of [saves], and when a screen next starts to watch it: nothing tries in a loop.
 */
fun LogRepository.tellingUnread(failures: Failures, saves: StateFlow<Int>): LogRepository {
  val logs = this
  return object : LogRepository by logs {
    override val history: Flow<History> = flow {
      var told = false
      var before = saves.value
      emitAll(
          logs.history
              .onStart { before = saves.value }
              .onEach { told = false }
              .retryWhen { cause, _ ->
                // An Error is not a failed read, and goes on up.
                if (cause !is Exception) return@retryWhen false
                if (!told) failures.say(Failure.READ)
                told = true
                saves.first { it != before }
                true
              }
      )
    }
  }
}
