package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.core.lock.PadKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/**
 * What is going on on the lock screen: the pad, the questions about starting over and the prompt
 * for fingerprint or face. It is kept here and not in the screen, so that a turned phone changes
 * nothing. All of it is used on the main thread, which is [scope]'s. [opens] is called with true
 * when fingerprint or face was the proof.
 */
internal class LockPad(
    private val keeper: LockKeeper,
    private val door: LockDoor,
    private val scope: CoroutineScope,
    private val deleteEverything: suspend () -> Boolean,
    private val opens: (byBiometric: Boolean) -> Unit,
) {
  private val pin = PinPad(keeper, door::pin, scope, ::publish) { open(byBiometric = false) }
  private var deleting = false
  private var prompting = false
  private var forgot: ForgotQuestion? = null

  /** Goes up each time the app is locked, so that a late answer to an earlier lock is dropped. */
  private var locks = 0

  private val published = MutableStateFlow(current())
  val state: StateFlow<LockState> = published.asStateFlow()

  /** How often "start over" has been confirmed. */
  var startedOver = 0
    private set

  /** The app is locked anew. [asking] is the question to show at once, if any. */
  fun locked(asking: ForgotQuestion?) {
    locks++
    pin.reset()
    forgot = asking
    publish()
  }

  /** The locked app has come to the front: the wait runs on, and the prompt opens by itself. */
  fun shown() {
    pin.countDown()
    publish()
    if (forgot == null) prompt()
  }

  fun dropDigits() {
    pin.dropDigits()
    publish()
  }

  fun onEvent(event: LockEvent) {
    if (deleting) return
    when (event) {
      is PadKey -> if (forgot == null) pin.press(event)
      LockEvent.BiometricTapped -> prompt()
      LockEvent.ForgotTapped -> forgot = ForgotQuestion.EXPLAIN
      LockEvent.KeepTrying,
      LockEvent.DeleteCancelled -> forgot = null
      LockEvent.DeleteTapped -> if (forgot == ForgotQuestion.EXPLAIN) forgot = ForgotQuestion.SURE
      LockEvent.DeleteConfirmed -> if (forgot == ForgotQuestion.SURE) startOver()
      LockEvent.NoticeRead -> noticeRead()
    }
    publish()
  }

  private fun prompt() {
    val restored = keeper.asksScreenLock
    val asks = keeper.record.biometric || restored
    if (prompting || deleting || !asks) return
    prompting = true
    val lock = locks
    scope.launch {
      val answer =
          try {
            // Not from inside the activity's start, which Android may not take for being in front.
            yield()
            door.biometric()
          } finally {
            prompting = false
          }
      if (lock != locks || deleting) return@launch
      when (answer) {
        GateAnswer.PROVEN -> open(byBiometric = true)
        GateAnswer.NOT_PROVEN -> pin.says = LockSentence.PromptFailed
        // After a restore there is nothing to ask for then, and Home says so.
        GateAnswer.NO_SCREEN_LOCK ->
            if (restored) open(byBiometric = false) else pin.says = LockSentence.NoScreenLock
      }
      publish()
    }
  }

  private fun startOver() {
    startedOver++
    deleting = true
    forgot = null
    pin.reset()
    scope.launch {
      val done = orElse(false) { deleteEverything() }
      deleting = false
      // Only when everything is gone. Else the lock stays, and the question comes again.
      if (done) open(byBiometric = false) else forgot = ForgotQuestion.SURE
      publish()
    }
  }

  private fun noticeRead() {
    if (pin.says != LockSentence.NoScreenLock) return
    pin.says = null
    // With no PIN there is nothing left to ask for.
    if (!keeper.lockOn) open(byBiometric = false)
  }

  /** Also for a lock that was removed while the app was locked: nothing is left to ask for. */
  fun open(byBiometric: Boolean) {
    pin.reset()
    forgot = null
    opens(byBiometric)
    publish()
  }

  private fun publish() {
    published.value = current()
  }

  private fun current() =
      LockState(
          pin = keeper.record.pin != null,
          biometric = keeper.record.biometric,
          typed = pin.typed,
          busy = pin.checking || deleting,
          says = if (keeper.readable) pin.says else LockSentence.Unreadable,
          forgot = forgot,
          readable = keeper.readable,
          restored = keeper.asksScreenLock,
      )
}
