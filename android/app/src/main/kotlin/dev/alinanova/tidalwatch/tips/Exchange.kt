package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.tips.TipsReply
import dev.alinanova.tidalwatch.core.tips.readTipsReply
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpRetryException
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred

private const val MAX_ANSWER_BYTES = 1024 * 1024
private const val CHUNK_BYTES = 8 * 1024
private const val OK = 200
private const val LAST_OK = 299
private const val UNAUTHORIZED = 401
private const val TOO_MANY_REQUESTS = 429

private enum class Stage {
  CONNECTING,
  SENDING,
  GIVEN_UP,
}

/**
 * One request and its answer. [run] blocks; the rest may be called from another thread meanwhile.
 * Sending begins only if nobody has given up by then, so an ask that was cancelled or ran out of
 * time while still connecting never sends.
 */
internal class Exchange(
    private val connection: HttpURLConnection,
    private val body: ByteArray,
    private val beforeSending: () -> Unit,
) {
  private val stage = AtomicReference(Stage.CONNECTING)
  private val reached = CompletableDeferred<Unit>()

  /** Done once connecting is over, however it went. */
  val connected: Deferred<Unit> = reached

  fun run(): TipsAnswer =
      try {
        if (connect()) send() else TipsAnswer.NotSent
      } finally {
        close()
      }

  /** True if nothing had been sent, and now nothing ever will be. */
  fun giveUpBeforeSending(): Boolean = stage.compareAndSet(Stage.CONNECTING, Stage.GIVEN_UP)

  /** Stops waiting for the answer, and says what that comes to. */
  fun giveUp(): TipsAnswer =
      if (stage.getAndSet(Stage.GIVEN_UP) == Stage.CONNECTING) TipsAnswer.NotSent
      else TipsAnswer.Failed(connection = true)

  /** Closes the connection, which also ends a read that [run] is blocked in. */
  fun close() {
    try {
      connection.disconnect()
    } catch (expected: Exception) {
      // There is nothing left to do with a connection that will not close.
    }
  }

  /** Connecting, with the TLS handshake, on its own: if it fails, nothing was sent. */
  private fun connect(): Boolean =
      try {
        connection.connect()
        beforeSending()
        stage.compareAndSet(Stage.CONNECTING, Stage.SENDING)
      } catch (expected: Exception) {
        false
      } finally {
        reached.complete(Unit)
      }

  private fun send(): TipsAnswer =
      try {
        connection.outputStream.use { it.write(body) }
        when (val status = status()) {
          in OK..LAST_OK -> connection.inputStream.use(::read)
          UNAUTHORIZED -> TipsAnswer.WrongKey
          TOO_MANY_REQUESTS -> TipsAnswer.Busy
          else -> TipsAnswer.Failed(connection = status < 0)
        }
      } catch (expected: Exception) {
        TipsAnswer.Failed(connection = true)
      }

  // A refused key is thrown, not returned, for a body that cannot be sent a second time.
  private fun status(): Int =
      try {
        connection.responseCode
      } catch (expected: HttpRetryException) {
        expected.responseCode()
      }

  private fun read(answer: InputStream): TipsAnswer {
    val bytes =
        answer.readAtMost(MAX_ANSWER_BYTES) { stage.get() == Stage.SENDING }
            ?: return TipsAnswer.Failed(connection = true)
    return when (val reply = readTipsReply(bytes.decodeToString())) {
      is TipsReply.Words -> TipsAnswer.Tips(reply.text)
      TipsReply.NoWords -> TipsAnswer.Declined
      TipsReply.Unreadable -> TipsAnswer.Failed(connection = true)
    }
  }
}

/**
 * All of the stream, or null if it holds more than [limit] bytes or [wanted] turns false while it
 * comes in: closing from outside does not end a read under way on every platform.
 */
private fun InputStream.readAtMost(limit: Int, wanted: () -> Boolean): ByteArray? {
  val all = ByteArrayOutputStream()
  val chunk = ByteArray(CHUNK_BYTES)
  while (all.size() <= limit && wanted()) {
    val count = read(chunk)
    if (count < 0) return all.toByteArray()
    all.write(chunk, 0, count)
  }
  return null
}
