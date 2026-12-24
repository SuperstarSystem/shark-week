package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.tips.ModelChoice
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

/** A model as the list gives one, with what the app reads of it. */
private fun model(
    id: String,
    name: String = "Name of $id",
    effort: Boolean = true,
    low: Boolean = true,
    lifecycle: String = "active",
) =
    """{"type":"model","id":"$id","display_name":"$name","lifecycle":"$lifecycle",
    "capabilities":{"effort":{"supported":$effort,"low":{"supported":$low}}}}"""

private fun page(vararg models: String, more: Boolean = false, last: String? = null): ByteArray =
    response(
        200,
        """{"data":[${models.joinToString(",")}],"has_more":$more,
        "last_id":${last?.let { "\"$it\"" }}}""",
    )

private fun choice(id: String) = ModelChoice(id, "Name of $id")

private fun FakeServer.list(limits: TimeLimits = LIMITS, key: String = MARKER_KEY) = runBlocking {
  AnthropicModelsClient.forTest(url, limits).list(key)
}

/** A server that gives the [answers] in turn, the last one over and over. */
private fun serving(vararg answers: ByteArray): FakeServer {
  var next = 0
  return FakeServer { it.send(answers[minOf(next++, answers.lastIndex)]) }
}

@RunWith(RobolectricTestRunner::class)
class AnthropicModelsClientTest {
  private fun answerTo(vararg answers: ByteArray) = serving(*answers).use { it.list() }

  @Test
  fun `one GET with the key, nothing about the user and no body`() {
    serving(page(model("claude-a-1"))).use { server ->
      assertEquals(ModelsAnswer.Models(listOf(choice("claude-a-1"))), server.list())

      val request = server.requests.single()
      assertEquals("GET", request.method)
      assertEquals("/v1/models?limit=1000", request.path)
      assertEquals("", request.body)
      assertEquals("Bearer $MARKER_KEY", request.headers.toMap()["authorization"])
    }
  }

  @Test
  fun `every page is read, one request for each, in the order given`() {
    serving(
            page(model("claude-c-3"), more = true, last = "claude-c-3"),
            page(model("claude-b-2"), more = true, last = "claude-b-2"),
            page(model("claude-a-1"), last = "claude-a-1"),
        )
        .use { server ->
          val answer = server.list()

          assertEquals(
              ModelsAnswer.Models(listOf("claude-c-3", "claude-b-2", "claude-a-1").map(::choice)),
              answer,
          )
          assertEquals(
              listOf(
                  "/v1/models?limit=1000",
                  "/v1/models?after_id=claude-c-3&limit=1000",
                  "/v1/models?after_id=claude-b-2&limit=1000",
              ),
              server.requests.map { sortedQuery(it.path) },
          )
        }
  }

  @Test
  fun `a cursor that does not move on ends the list as failed`() {
    val stuck = page(model("claude-a-1"), more = true, last = "claude-a-1")

    serving(stuck).use { server ->
      assertEquals(ModelsAnswer.Failed, server.list())
      assertEquals(2, server.requests.size)
    }
    serving(page(model("claude-a-1"), more = true)).use { server ->
      assertEquals(ModelsAnswer.Failed, server.list())
      assertEquals(1, server.requests.size)
    }
  }

  @Test
  fun `pages without end are given up`() {
    var next = 0
    FakeServer { it.send(page(model("claude-a-1"), more = true, last = "cursor-${next++}")) }
        .use { server ->
          assertEquals(ModelsAnswer.Failed, server.list())
          assertEquals(10, server.requests.size)
        }
  }

  @Test
  fun `only models that take the low effort are offered`() {
    val answer =
        answerTo(
            page(
                model("claude-fits-1"),
                model("claude-no-effort", effort = false),
                model("claude-no-low", low = false),
                model("claude-retired", lifecycle = "retired"),
                model("claude-leaving", lifecycle = "deprecated"),
                model("Claude Odd Id"),
                """{"id":"claude-bare","display_name":"Bare","lifecycle":"active"}""",
                """{"id":"claude-empty","capabilities":{}}""",
                model("claude-fits-1"),
            )
        )

    assertEquals(
        ModelsAnswer.Models(listOf(choice("claude-fits-1"), choice("claude-leaving"))),
        answer,
    )
  }

  @Test
  fun `a name is trimmed, made up from the id when blank and cut when very long`() {
    val long = "n".repeat(99) + "🌊tail"

    val answer =
        answerTo(
            page(
                model("claude-a-1", name = "  Claude A  "),
                model("claude-b-2", name = "   "),
                model("claude-c-3", name = long),
            )
        )

    assertEquals(
        ModelsAnswer.Models(
            listOf(
                ModelChoice("claude-a-1", "Claude A"),
                ModelChoice("claude-b-2", "claude-b-2"),
                ModelChoice("claude-c-3", "n".repeat(99)),
            )
        ),
        answer,
    )
  }

  @Test
  fun `nothing unseen in a name is shown, and its lines become one`() {
    // As JSON escapes: overrides and isolates of the writing direction, characters of no width,
    // a bell, a delete, a tag character beyond the first plane, and every kind of line break.
    val hidden = """\u202E\u2066\u200B\u200D\uFEFF\u0007\u007F\uDB40\uDC41"""
    val answer =
        answerTo(
            page(
                model("claude-a-1", name = """${hidden}Claude${hidden} A${hidden}"""),
                model("claude-b-2", name = """Claude\tB\r\nnew\u2028and\u2029more"""),
                model("claude-c-3", name = hidden),
                model("claude-d-4", name = "\\u200B".repeat(200) + "Claude D"),
            )
        )

    assertEquals(
        ModelsAnswer.Models(
            listOf(
                ModelChoice("claude-a-1", "Claude A"),
                ModelChoice("claude-b-2", "Claude B  new and more"),
                ModelChoice("claude-c-3", "claude-c-3"),
                ModelChoice("claude-d-4", "Claude D"),
            )
        ),
        answer,
    )
  }

  @Test
  fun `of more models than are believed the first are kept`() {
    val ids = List(250) { "claude-many-$it" }

    val answer = answerTo(page(*ids.map { model(it) }.toTypedArray()))

    assertEquals(ModelsAnswer.Models(ids.take(200).map(::choice)), answer)
  }

  @Test
  fun `a cursor that is not shaped like an id is not sent`() {
    for (cursor in listOf("c".repeat(101), "claude a&limit=1", "Claude-A", "   ")) {
      serving(page(model("claude-a-1"), more = true, last = cursor)).use { server ->
        assertEquals(cursor, ModelsAnswer.Failed, server.list())
        assertEquals(cursor, 1, server.requests.size)
      }
    }
  }

  @Test
  fun `an answer with no model to use is a failure`() {
    assertEquals(ModelsAnswer.Failed, answerTo(page()))
    assertEquals(ModelsAnswer.Failed, answerTo(page(model("claude-a-1", low = false))))
    for (body in listOf("", "null", "{}", "[]", "not json", """{"data":7}""")) {
      assertEquals(body, ModelsAnswer.Failed, answerTo(response(200, body)))
    }
  }

  @Test
  fun `each status has its answer, after one request`() {
    val expected =
        mapOf(
            401 to ModelsAnswer.WrongKey,
            429 to ModelsAnswer.Busy,
            301 to ModelsAnswer.Failed,
            404 to ModelsAnswer.Failed,
            408 to ModelsAnswer.Failed,
            500 to ModelsAnswer.Failed,
            503 to ModelsAnswer.Failed,
            529 to ModelsAnswer.Failed,
        )
    for ((status, answer) in expected) {
      serving(response(status, "", "Retry-After: 0\r\n")).use { server ->
        assertEquals("$status", answer, server.list())
        assertEquals("$status", 1, server.requests.size)
      }
    }
  }

  @Test
  fun `a dropped connection is a failure and is not tried again`() {
    FakeServer {}
        .use { server ->
          assertEquals(ModelsAnswer.Failed, server.list())
          assertEquals(1, server.requests.size)
        }
  }

  @Test
  fun `nothing is sent only when no page was asked`() {
    val port = ServerSocket(0).use { it.localPort }
    val closed = AnthropicModelsClient.forTest(URL("http://127.0.0.1:$port"), LIMITS)
    assertEquals(ModelsAnswer.NotSent, runBlocking { closed.list(MARKER_KEY) })

    // The server goes after the first page, so the second cannot connect.
    lateinit var server: FakeServer
    server = FakeServer { socket: Socket ->
      server.stopListening()
      socket.send(page(model("claude-a-1"), more = true, last = "claude-a-1"))
    }
    server.use { assertEquals(ModelsAnswer.Failed, it.list()) }
  }

  @Test
  fun `the time limit is for the whole list`() {
    var next = 0
    FakeServer {
      Thread.sleep(400)
      it.send(page(model("claude-a-1"), more = true, last = "cursor-${next++}"))
    }
        .use { server ->
          val limits = TimeLimits(connect = 5.seconds, whole = 1000.milliseconds)

          assertEquals(ModelsAnswer.Failed, server.list(limits))
          assertTrue("${server.requests.size}", server.requests.size in 1..3)
        }
  }

  @Test
  fun `the key is in no answer, log line or toString`() {
    val out = System.out
    val err = System.err
    val printed = ByteArrayOutputStream()
    val seen = mutableListOf<Any>()
    try {
      System.setOut(PrintStream(printed, true))
      System.setErr(PrintStream(printed, true))
      ShadowLog.stream = System.out
      val echo = """{"type":"error","error":{"type":"api_error","message":"$MARKER_KEY"}}"""
      for (answer in listOf(response(401, echo), response(500, echo), response(200, echo))) {
        serving(answer).use { server ->
          val client = AnthropicModelsClient.forTest(server.url, LIMITS)
          seen += runBlocking { client.list(MARKER_KEY) }
          seen += client
        }
      }
      // A key that cannot be a header must not come back in a complaint about it.
      serving(page()).use { seen += it.list(key = "$MARKER_KEY\n") }
    } finally {
      ShadowLog.stream = null
      System.setOut(out)
      System.setErr(err)
    }

    assertFalse(MARKER_KEY in seen.toString())
    assertFalse(printed.toString(), MARKER_KEY in printed.toString())
  }

  private fun sortedQuery(path: String): String =
      path.substringBefore('?') +
          "?" +
          path.substringAfter('?').split('&').sorted().joinToString("&")
}
