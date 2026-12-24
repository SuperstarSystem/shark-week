package dev.alinanova.tidalwatch.tips

import com.anthropic.models.ErrorType
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import okhttp3.Call

/** Where a request is. Whether anything of it was sent is part of this, so both change as one. */
private enum class Stage(val sent: Boolean, val wanted: Boolean) {
  CONNECTING(sent = false, wanted = true),
  SENDING(sent = true, wanted = true),
  GIVEN_UP_UNSENT(sent = false, wanted = false),
  GIVEN_UP_SENT(sent = true, wanted = false),
}

/** What came of one request. Nothing in it holds anything of the key or of the request. */
internal sealed interface Outcome<out T> {
  data class Answered<T>(val value: T) : Outcome<T>

  /**
   * The server answered with a [status] that is not one of success; [type] is what the answer calls
   * the error, if it says.
   */
  data class Refused(val status: Int, val type: ErrorType? = null) : Outcome<Nothing>

  /** The connection broke, or no readable answer came after something was sent. */
  data object Broken : Outcome<Nothing>

  /** Nothing left the phone. */
  data object NotSent : Outcome<Nothing>
}

/**
 * How far one request has got. The request runs on one thread; another may give it up meanwhile.
 * Sending begins once and only if nobody has given up by then, so an ask that was cancelled or ran
 * out of time while still connecting never sends, and nothing is ever sent a second time.
 */
internal class Attempt(private val beforeSending: () -> Unit) {
  private val stage = AtomicReference(Stage.CONNECTING)
  private val reached = CompletableDeferred<Unit>()

  /** Done once connecting is over, however it went. */
  val connected: Deferred<Unit> = reached

  /** The call to cancel, once there is one. */
  @Volatile var call: Call? = null

  /** The status of the answer, once there is one. */
  @Volatile var status: Int? = null

  /** False once the request was given up: nothing more of the answer is wanted. */
  val isWanted: Boolean
    get() = stage.get().wanted

  /** Asked when the server is reached and before any byte of the request: may it be sent? */
  fun beginSending(): Boolean {
    beforeSending()
    val may = stage.compareAndSet(Stage.CONNECTING, Stage.SENDING)
    reached.complete(Unit)
    return may
  }

  /** The request's thread is done with connecting, also if it never got that far. */
  fun connectingOver() {
    reached.complete(Unit)
  }

  /** True if nothing had been sent, and now nothing ever will be. */
  fun giveUpBeforeSending(): Boolean = stage.compareAndSet(Stage.CONNECTING, Stage.GIVEN_UP_UNSENT)

  /** Stops waiting for the answer, and says what that comes to. Asking again changes nothing. */
  fun giveUp(): Outcome<Nothing> {
    val now = stage.updateAndGet {
      when (it) {
        Stage.CONNECTING -> Stage.GIVEN_UP_UNSENT
        Stage.SENDING -> Stage.GIVEN_UP_SENT
        Stage.GIVEN_UP_UNSENT,
        Stage.GIVEN_UP_SENT -> it
      }
    }
    return unanswered(now)
  }

  /** What a request that ended without a usable answer comes to. */
  fun failure(): Outcome<Nothing> = refusal() ?: unanswered(stage.get())

  /** The answer's status, if it says that the request did not succeed. */
  fun refusal(type: ErrorType? = null): Outcome.Refused? =
      status?.takeIf { it !in SUCCESS }?.let { Outcome.Refused(it, type) }

  private fun unanswered(at: Stage): Outcome<Nothing> =
      if (at.sent) Outcome.Broken else Outcome.NotSent

  private companion object {
    val SUCCESS = 200..299
  }
}
