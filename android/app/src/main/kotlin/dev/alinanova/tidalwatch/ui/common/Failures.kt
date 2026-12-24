package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update

/** What the app says went wrong. */
enum class Failure {
  SAVE,
  READ,

  /** The settings file (or the small file of the automatic backups) could not be read. */
  SETTINGS_READ,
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

  private val unreadCount = MutableStateFlow(0)

  /**
   * Whether the logs cannot be read at this moment. Unlike [waiting] it is not said and gone: it is
   * true for as long as the read fails, so that the screens can say so in place of what they cannot
   * show.
   */
  val unread: Flow<Boolean> = unreadCount.map { it > 0 }.distinctUntilChanged()

  /** One more reader of the logs has failed (true), or has read again or gone (false). */
  internal fun readFailing(failing: Boolean) {
    unreadCount.update { if (failing) it + 1 else it - 1 }
  }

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
 * nothing more, so that the screen goes on showing what it has. Where nothing has been read yet
 * there is nothing to go on showing, and the screen says so in place of its content, with no
 * snackbar as well. [Failures.unread] is true until it reads again. It is collected again after the
 * next of [saves], and when a screen next starts to watch it: nothing tries in a loop.
 */
fun LogRepository.tellingUnread(failures: Failures, saves: StateFlow<Int>): LogRepository {
  val logs = this
  return object : LogRepository by logs {
    override val history: Flow<History> = flow {
      var told = false
      // Whether a read has worked: before that the screens have nothing to go on showing, and say
      // the sentence in place of their content, so a snackbar would say it twice.
      var shown = false
      var before = saves.value

      fun reading(again: Boolean) {
        if (told == !again) return
        told = !again
        failures.readFailing(told)
      }
      try {
        emitAll(
            logs.history
                .onStart { before = saves.value }
                .onEach {
                  shown = true
                  reading(again = true)
                }
                .retryWhen { cause, _ ->
                  // An Error is not a failed read, and goes on up.
                  if (cause !is Exception) return@retryWhen false
                  if (!told && shown) failures.say(Failure.READ)
                  reading(again = false)
                  saves.first { it != before }
                  true
                }
        )
      } finally {
        // A screen that stops watching does not leave the logs unread.
        reading(again = true)
      }
    }
  }
}

/**
 * These settings, for the screens: a [SettingsRepository.settings] that fails says so, once, and
 * gives the defaults, which is what a damaged file reads as. It is collected again after the next
 * of [saves], and when a screen next starts to watch it. A change is not caught here: it goes to
 * the store, which writes nothing over a file that cannot be read.
 */
fun SettingsRepository.tellingUnread(
    failures: Failures,
    saves: StateFlow<Int>,
): SettingsRepository {
  val settings = this
  return object : SettingsRepository by settings {
    override val settings: Flow<Settings> = flow {
      var told = false
      var before = saves.value
      emitAll(
          settings.settings
              .onStart { before = saves.value }
              .onEach { told = false }
              .retryWhen { cause, _ ->
                if (cause !is Exception) return@retryWhen false
                if (!told) {
                  failures.say(Failure.SETTINGS_READ)
                  emit(Settings())
                }
                told = true
                saves.first { it != before }
                true
              }
      )
    }
  }
}
