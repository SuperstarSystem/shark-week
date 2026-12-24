package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WAIT_SECONDS = 5L

/** Time limits and giving up, against a server that is slow or silent. */
class AnthropicTipsClientTimingTest {
  private val short = TimeLimits(connect = 5.seconds, whole = 1.seconds)

  private fun assertGivesUp(server: FakeServer) {
    val start = TimeSource.Monotonic.markNow()

    val answer = AnthropicTipsClient.forTest(server.url, short).ask()

    assertEquals(TipsAnswer.Failed(connection = true), answer)
    assertTrue("${start.elapsedNow()}", start.elapsedNow() < 4.seconds)
    assertEquals(1, server.requests.size)
  }

  @Test
  fun `an answer that trickles in is given up at the overall limit`() {
    FakeServer { socket ->
      // As a server answers a request that asks for the connection to be closed.
      val head = "HTTP/1.1 200 OK\r\nContent-Length: 1000\r\nConnection: close\r\n\r\n"
      socket.send(head.encodeToByteArray())
      // Every byte comes well within the read limit, until the client is gone.
      val gone = runCatching {
        repeat(200) {
          socket.send(" ".encodeToByteArray())
          Thread.sleep(50)
        }
      }
      if (gone.isFailure) closed.countDown()
    }
        .use { server ->
          assertGivesUp(server)
          assertTrue("the connection stayed open", server.sawClose())
        }
  }

  @Test
  fun `a server that never answers is given up and its connection closed`() {
    FakeServer { it.awaitClose() }
        .use { server ->
          assertGivesUp(server)
          assertTrue(server.sawClose())
        }
  }

  @Test
  fun `cancelling while waiting closes the connection`() {
    FakeServer { it.awaitClose() }
        .use { server ->
          val client = AnthropicTipsClient.forTest(server.url, LIMITS)
          val start = TimeSource.Monotonic.markNow()
          runBlocking {
            val asking = async(Dispatchers.IO) { client.ask(MARKER_KEY, DEFAULT_TIPS_MODEL, "x") }
            assertTrue(server.asked.await(WAIT_SECONDS, TimeUnit.SECONDS))
            asking.cancelAndJoin()
          }

          assertTrue(server.sawClose())
          assertTrue("${start.elapsedNow()}", start.elapsedNow() < 4.seconds)
        }
  }

  /**
   * Holds a request just after connecting, lets [giveUp] end the ask, and only then lets the
   * request go on. Returns once its thread is done.
   */
  private fun heldBeforeSending(
      limits: TimeLimits,
      giveUp: suspend (client: AnthropicTipsClient, held: CountDownLatch) -> Unit,
  ) {
    val held = CountDownLatch(1)
    val release = CountDownLatch(1)
    val threads = Executors.newCachedThreadPool()
    FakeServer().use { server ->
      val client =
          AnthropicTipsClient.forTest(server.url, limits, threads.asCoroutineDispatcher()) {
            held.countDown()
            release.await(WAIT_SECONDS, TimeUnit.SECONDS)
          }

      runBlocking { giveUp(client, held) }
      // The ask is over while the request is still held.
      assertEquals(1L, release.count)
      release.countDown()
      threads.shutdown()
      assertTrue(threads.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS))

      assertTrue(server.accepted.await(WAIT_SECONDS, TimeUnit.SECONDS))
      Thread.sleep(200)
      assertEquals(1, server.connections.size)
      assertEquals(0, server.bytesReceived)
    }
  }

  @Test
  fun `cancelling before sending begins sends nothing`() {
    heldBeforeSending(LIMITS) { client, held ->
      coroutineScope {
        val asking = async(Dispatchers.IO) { client.ask(MARKER_KEY, DEFAULT_TIPS_MODEL, "x") }
        assertTrue(held.await(WAIT_SECONDS, TimeUnit.SECONDS))
        asking.cancelAndJoin()
      }
    }
  }

  @Test
  fun `running out of time to connect sends nothing`() {
    heldBeforeSending(TimeLimits(connect = 500.milliseconds, whole = 10.seconds)) { client, _ ->
      assertEquals(TipsAnswer.NotSent, client.ask(MARKER_KEY, DEFAULT_TIPS_MODEL, "x"))
    }
  }

  @Test
  fun `running out of all time before sending sends nothing`() {
    heldBeforeSending(TimeLimits(connect = 10.seconds, whole = 500.milliseconds)) { client, _ ->
      assertEquals(TipsAnswer.NotSent, client.ask(MARKER_KEY, DEFAULT_TIPS_MODEL, "x"))
    }
  }
}
