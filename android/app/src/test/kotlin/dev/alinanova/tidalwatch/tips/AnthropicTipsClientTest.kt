package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val MEGABYTE = 1024 * 1024

internal val LIMITS = TimeLimits(connect = 5.seconds, whole = 10.seconds)

internal fun AnthropicTipsClient.ask(key: String = MARKER_KEY) = runBlocking {
  ask(key, DEFAULT_TIPS_MODEL, "made up")
}

/** The sentence the web app has for each answer. */
private fun TipsAnswer.webText(): String =
    when (this) {
      is TipsAnswer.Tips -> text
      TipsAnswer.WrongKey -> "That key is not working. Check it in Settings."
      TipsAnswer.Busy -> "Claude is busy right now. Try again in a little while."
      TipsAnswer.Declined -> "Couldn't get tips this time."
      // The app's own: see the test of the answers.
      TipsAnswer.NoSuchModel -> "That model is no longer available. Pick another in Settings."
      TipsAnswer.NotSent -> "Could not reach Claude. Check your connection and try again."
      is TipsAnswer.Failed ->
          if (connection) "Could not reach Claude. Check your connection and try again."
          else "Something went wrong. Try again later."
    }

/** JSON as maps and lists, which can be compared. */
internal fun plain(json: Any): Any =
    when (json) {
      is JSONObject -> json.keys().asSequence().associateWith { plain(json.get(it)) }
      is JSONArray -> List(json.length()) { plain(json.get(it)) }
      else -> json
    }

/** What goes out and what each kind of answer is taken for, against request.json. */
@RunWith(RobolectricTestRunner::class)
class AnthropicTipsClientTest {
  private val golden =
      JSONObject(checkNotNull(javaClass.getResource("/golden/request.json")).readText())

  private fun answerTo(response: ByteArray): TipsAnswer = FakeServer {
    it.send(response)
  }
      .use { server ->
        val answer = AnthropicTipsClient.forTest(server.url, LIMITS).ask()
        assertEquals(1, server.requests.size)
        assertFalse(answer.toString(), MARKER_KEY in answer.toString())
        answer
      }

  @Test
  fun `one POST with these headers and the web app's body`() {
    val expected = golden.getJSONObject("request")
    val case = golden.getJSONArray("cases").getJSONObject(0)
    val model = case.getString("model")

    FakeServer().use { server ->
      runBlocking {
        AnthropicTipsClient.forTest(server.url, LIMITS)
            .ask(MARKER_KEY, model, case.getString("userMessage"))
      }

      val sent = server.requests.single()
      assertEquals(expected.getString("method"), sent.method)
      assertEquals("/v1/messages", sent.path)
      val web = expected.getJSONObject("headers")
      val wanted =
          mapOf(
              "content-type" to "application/json",
              // Not the web app's x-api-key, which the documentation now calls a legacy header.
              "authorization" to "Bearer $MARKER_KEY",
              "anthropic-version" to web.getString("anthropic-version"),
              "user-agent" to "TidalWatch",
              "accept" to "application/json",
              "connection" to "close",
              "host" to "127.0.0.1:${server.url.port}",
              "content-length" to sent.body.encodeToByteArray().size.toString(),
          )
      val got = sent.headers.toMap()
      for ((name, value) in wanted) assertEquals(name, value, got[name])
      assertEquals("a header sent twice: ${sent.headers}", got.size, sent.headers.size)
      assertEquals(plain(case.getJSONObject("body")), plain(JSONObject(sent.body)))
    }
  }

  @Test
  fun `every answer gives the web app's sentence`() {
    val answers = golden.getJSONArray("answers")
    for (index in 0 until answers.length()) {
      val case = answers.getJSONObject(index)
      val answer =
          if (case.optBoolean("throws")) askNobody()
          else answerTo(response(case.getInt("status"), case.getString("body")))

      // The one difference: of a model that is gone the web app only says that something went
      // wrong, and it has no chooser to send anybody to.
      val gone = answer == TipsAnswer.NoSuchModel
      assertEquals(case.getString("name"), case.getString("name") == "404", gone)
      if (!gone) assertEquals(case.getString("name"), case.getString("text"), answer.webText())
      assertEquals(case.getString("name"), case.getBoolean("ok"), answer is TipsAnswer.Tips)
    }
  }

  private fun askNobody(): TipsAnswer {
    val server = FakeServer()
    server.close()
    return AnthropicTipsClient.forTest(server.url, LIMITS).ask()
  }

  @Test
  fun `a closed port sends nothing`() {
    assertEquals(TipsAnswer.NotSent, askNobody())
  }

  @Test
  fun `a connection dropped after the request is a failure, and is not tried again`() {
    FakeServer {}
        .use { server ->
          val answer = AnthropicTipsClient.forTest(server.url, LIMITS).ask()

          assertEquals(TipsAnswer.Failed(connection = true), answer)
          Thread.sleep(300)
          assertEquals(1, server.connections.size)
        }
  }

  @Test
  fun `a redirect is not followed`() {
    for (status in listOf(301, 302, 303, 307, 308)) {
      FakeServer().use { other ->
        val moved = response(status, "", "Location: ${other.url}\r\n")
        val answer = answerTo(moved)

        assertEquals(TipsAnswer.Failed(connection = false), answer)
        assertEquals("$status", 0, other.connections.size)
      }
    }
  }

  @Test
  fun `only a 404 that says the thing was not found is a model that is gone`() {
    fun error(type: String) = """{"type":"error","error":{"type":"$type","message":"made up"}}"""

    assertEquals(TipsAnswer.NoSuchModel, answerTo(response(404, error("not_found_error"))))
    for (answer in
        listOf(
            response(404, ""),
            response(404, "<html>Not found</html>"),
            response(404, error("api_error")),
            response(400, error("invalid_request_error")),
            response(403, error("permission_error")),
            response(500, error("not_found_error")),
        )) {
      assertEquals(TipsAnswer.Failed(connection = false), answerTo(answer))
    }
  }

  @Test
  fun `a server error is not tried again`() {
    for (status in listOf(408, 500, 503)) {
      assertEquals(
          TipsAnswer.Failed(connection = false),
          answerTo(response(status, "", "Retry-After: 0\r\n")),
      )
    }
  }

  @Test
  fun `an answer over a megabyte is not read`() {
    val text = """{"content":[{"type":"text","text":"Rest."}]}"""

    assertEquals(TipsAnswer.Tips("Rest."), answerTo(response(200, text.padEnd(MEGABYTE))))
    assertEquals(
        TipsAnswer.Failed(connection = true),
        answerTo(response(200, text.padEnd(MEGABYTE + 1))),
    )
  }

  @Test
  fun `an answer cut short is a failure`() {
    val whole = response(200, """{"content":[{"type":"text","text":"Rest a little."}]}""")

    assertEquals(
        TipsAnswer.Failed(connection = true),
        answerTo(whole.copyOf(whole.size - 10)),
    )
  }

  @Test
  fun `a key that cannot be a header is refused without sending`() {
    FakeServer().use { server ->
      val client = AnthropicTipsClient.forTest(server.url, LIMITS)

      for (bad in listOf("$MARKER_KEY\nx: y", "$MARKER_KEY\r", "${MARKER_KEY}é", "a" + Char(0))) {
        assertEquals(TipsAnswer.WrongKey, client.ask(bad))
      }

      assertFalse(server.accepted.await(200, TimeUnit.MILLISECONDS))
      assertFalse(MARKER_KEY in client.toString())
    }
  }

  @Test
  fun `the app's own client goes to Anthropic over https only`() {
    assertEquals("https://api.anthropic.com/v1/messages", AnthropicTipsClient().address.toString())
    anthropicOnly("https://api.anthropic.com:443/v1/messages")
    val refused =
        listOf(
            "http://api.anthropic.com/v1/messages",
            "https://example.com/v1/messages",
            "https://api.anthropic.com.example.com/v1/messages",
            "https://someone@api.anthropic.com/v1/messages",
            "https://api.anthropic.com:8443/v1/messages",
        )
    for (address in refused) {
      assertThrows(IllegalArgumentException::class.java) { anthropicOnly(address) }
    }
  }
}
