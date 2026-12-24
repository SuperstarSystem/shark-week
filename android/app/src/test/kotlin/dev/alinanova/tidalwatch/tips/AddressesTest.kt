package dev.alinanova.tidalwatch.tips

import com.anthropic.client.AnthropicClient
import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The fake server listens here. */
private const val WORKING = "127.0.0.1"

/** Nothing listens at these, so connecting is refused. */
private const val REFUSING = "127.0.0.2"
private const val ALSO_REFUSING = "127.0.0.3"

private const val SETTLE_MILLIS = 300L
private const val WAIT_SECONDS = 5L

/**
 * A name with several addresses, and the answers after which OkHttp would send again by itself: the
 * next address is tried when connecting fails, and nothing is ever sent twice. Both a POST with a
 * body and a GET without one, which OkHttp is freer to repeat.
 */
@RunWith(RobolectricTestRunner::class)
class AddressesTest {
  private val reached = AtomicInteger()

  private val post: (AnthropicClient) -> Unit = { client ->
    client.messages().create(tipsParams(DEFAULT_TIPS_MODEL, "made up"))
  }
  private val get: (AnthropicClient) -> Unit = { client -> client.models().list() }

  private fun ask(
      server: FakeServer,
      vararg addresses: String,
      limits: TimeLimits = LIMITS,
      held: () -> Unit = {},
      request: (AnthropicClient) -> Unit,
  ): Outcome<Unit> {
    val dns =
        object : Dns {
          override fun lookup(hostname: String) = addresses.map(InetAddress::getByName)
        }
    val base = URL("http", "several.test", server.url.port, "")
    val calls =
        AnthropicCalls(
            base,
            limits,
            beforeSending = {
              reached.incrementAndGet()
              held()
            },
            dns = dns,
        )
    return runBlocking { calls.call(MARKER_KEY, ask = request) }
  }

  @Test
  fun `the next address is tried when one refuses, and the request goes once`() {
    for (request in listOf(post, get)) {
      reached.set(0)
      FakeServer().use { server ->
        val outcome = ask(server, REFUSING, WORKING, request = request)

        assertEquals(Outcome.Answered(Unit), outcome)
        assertEquals(1, server.requests.size)
        assertEquals(1, server.connections.size)
        assertEquals("asked before sending", 1, reached.get())
      }
    }
  }

  // Held at the second address until the time to connect has run out.
  @Test
  fun `giving up after the first address refused still sends nothing`() {
    val release = CountDownLatch(1)
    FakeServer().use { server ->
      val outcome =
          ask(
              server,
              REFUSING,
              WORKING,
              limits = TimeLimits(connect = 500.milliseconds, whole = 10.seconds),
              held = { release.await(WAIT_SECONDS, TimeUnit.SECONDS) },
              request = post,
          )

      assertEquals(Outcome.NotSent, outcome)
      release.countDown()
      Thread.sleep(SETTLE_MILLIS)
      assertEquals(1, server.connections.size)
      assertEquals(0, server.bytesReceived)
    }
  }

  @Test
  fun `when every address refuses nothing is sent`() {
    for (request in listOf(post, get)) {
      FakeServer().use { server ->
        assertEquals(Outcome.NotSent, ask(server, REFUSING, ALSO_REFUSING, request = request))
        assertEquals(0, server.connections.size)
        assertEquals(0, reached.get())
      }
    }
  }

  // The working address is named twice, so that OkHttp has another one left to try.
  @Test
  fun `a connection that breaks after sending began is not tried again`() {
    for (request in listOf(post, get)) {
      FakeServer {}
          .use { server ->
            assertEquals(Outcome.Broken, ask(server, WORKING, WORKING, request = request))
            Thread.sleep(SETTLE_MILLIS)
            assertEquals(1, server.requests.size)
          }
    }
  }

  @Test
  fun `408 and a 503 that asks for it at once give one request and their status`() {
    for (status in listOf(408, 503)) {
      for (request in listOf(post, get)) {
        FakeServer { it.send(response(status, "", "Retry-After: 0\r\n")) }
            .use { server ->
              val outcome = ask(server, WORKING, WORKING, request = request)

              assertEquals(Outcome.Refused(status), outcome)
              Thread.sleep(SETTLE_MILLIS)
              assertEquals("$status", 1, server.requests.size)
              assertEquals("$status", 1, server.connections.size)
            }
      }
    }
  }
}
