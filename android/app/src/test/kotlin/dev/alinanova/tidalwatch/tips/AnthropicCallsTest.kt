package dev.alinanova.tidalwatch.tips

import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The name the library gives the timer thread of each client. */
private const val TIMER_THREAD = "DefaultSleeper"
private const val SMALL_STACK = 160L * 1024

/** What one call does with errors, and what it leaves behind. */
@RunWith(RobolectricTestRunner::class)
class AnthropicCallsTest {
  private fun calls(server: FakeServer) = AnthropicCalls(server.url, LIMITS)

  @Test
  fun `an error that is only this request's is a failure`() {
    val errors =
        listOf(
            StackOverflowError(),
            NoClassDefFoundError(),
            ExceptionInInitializerError(),
        )

    FakeServer().use { server ->
      for (error in errors) {
        val outcome = runBlocking { calls(server).call<Unit>(MARKER_KEY) { throw error } }

        assertEquals("$error", Outcome.NotSent, outcome)
      }
    }
  }

  // Jackson reads no more than 1,000 levels, so this is as deep as an answer can get.
  @Test
  fun `an answer nested as deep as is read, on a small stack, ends nothing`() {
    val deep = "[".repeat(990) + "]".repeat(990)
    val bodies = listOf(deep, """{"content":$deep}""", """{"id":$deep,"content":[]}""")
    Executors.newSingleThreadExecutor { Thread(null, it, "small", SMALL_STACK) }
        .asCoroutineDispatcher()
        .use { small ->
          for (body in bodies) {
            FakeServer { it.send(response(200, body)) }
                .use { server ->
                  val client = AnthropicTipsClient.forTest(server.url, LIMITS, small)

                  val answer = client.ask()

                  assertTrue(
                      "$answer for ${body.take(20)}",
                      answer is TipsAnswer.Failed || answer == TipsAnswer.Declined,
                  )
                }
          }
        }
  }

  @Test
  fun `no timer thread is left after a call`() {
    val before = timers()

    FakeServer().use { server ->
      repeat(3) { runBlocking { calls(server).call(MARKER_KEY) { it.models().list() } } }
      runBlocking { calls(server).call<Unit>(MARKER_KEY) { error("made up") } }
    }

    // A cancelled timer's thread ends by itself, a moment later.
    val end = System.nanoTime() + LIMITS.connect.inWholeNanoseconds
    while ((timers() - before).isNotEmpty() && System.nanoTime() < end) Thread.sleep(10)
    assertEquals(emptySet<Thread>(), timers() - before)
  }

  private fun timers(): Set<Thread> =
      Thread.getAllStackTraces().keys.filter { it.name == TIMER_THREAD && it.isAlive }.toSet()
}
