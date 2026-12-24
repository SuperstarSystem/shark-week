package dev.alinanova.tidalwatch.tips

import com.anthropic.backends.AnthropicBackend
import com.anthropic.core.LogLevel
import com.anthropic.core.opentelemetry.OpenTelemetryOptions
import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

private const val SUMMARY = "made-up summary 7c1e"

/** A row of the table: the header, and its value if the table gives it in code type alone. */
private val ROW = Regex("""\| `([A-Za-z-]+)` \| (`([^`]*)`)?([^|]*)\|.*""")

/** The header table under [heading] in android/CONSTRAINTS.md, names in lower case. */
private fun documented(heading: String = "The tips request"): Map<String, String?> =
    File("../CONSTRAINTS.md")
        .readText()
        .substringAfter("## $heading\n")
        .substringBefore("\n## ")
        .lines()
        .mapNotNull(ROW::matchEntire)
        .associate { row ->
          val name = row.groupValues[1]
          val code = row.groupValues[2]
          val value = row.groupValues[3]
          val rest = row.groupValues[4]
          name.lowercase() to value.takeIf { code.isNotEmpty() && rest.isBlank() }
        }

/**
 * What the library is told and what it cannot be told: the headers that leave, its logging, its
 * tracing and the settings it might find around it.
 */
@RunWith(RobolectricTestRunner::class)
class SettingsOfTheLibraryTest {
  private fun sent(): Received =
      FakeServer().use { server ->
        runBlocking {
          AnthropicTipsClient.forTest(server.url, LIMITS)
              .ask(MARKER_KEY, DEFAULT_TIPS_MODEL, SUMMARY)
        }
        server.requests.single()
      }

  @Test
  fun `exactly the documented headers leave`() {
    val table = documented()
    val sent = sent()
    val headers = sent.headers.toMap()

    assertEquals("${sent.headers}", table.keys.sorted(), sent.headers.map { it.first }.sorted())
    for ((name, value) in table) if (value != null) assertEquals(name, value, headers[name])
    assertEquals("Bearer $MARKER_KEY", headers["authorization"])
  }

  private fun sentForTheList(): Received =
      FakeServer().use { server ->
        runBlocking { AnthropicModelsClient.forTest(server.url, LIMITS).list(MARKER_KEY) }
        server.requests.single()
      }

  @Test
  fun `exactly the documented headers leave for the list, none for a body`() {
    val table = documented("The list of models")
    val sent = sentForTheList()
    val headers = sent.headers.toMap()

    assertEquals("${sent.headers}", table.keys.sorted(), sent.headers.map { it.first }.sorted())
    for ((name, value) in table) if (value != null) assertEquals(name, value, headers[name])
    assertEquals("Bearer $MARKER_KEY", headers["authorization"])
    assertFalse(headers.keys.any { it.startsWith("content-") })
  }

  @Test
  fun `no header describes the phone`() {
    val described =
        listOf("os.name", "os.version", "os.arch", "java.version", "user.language")
            .mapNotNull(System::getProperty)

    for ((name, value) in sent().headers + sentForTheList().headers) {
      assertFalse(name, name.startsWith("x-stainless-os") || "runtime" in name || "arch" in name)
      assertFalse("$name: $value", value in described)
    }
  }

  // The test task sets ANTHROPIC_LOG=debug, which the library takes its logging from by default.
  @Test
  fun `nothing is logged, also when the environment asks for it`() {
    assertEquals("debug", System.getenv("ANTHROPIC_LOG"))
    val out = System.out
    val err = System.err
    val printed = ByteArrayOutputStream()
    try {
      System.setOut(PrintStream(printed, true))
      System.setErr(PrintStream(printed, true))
      // Android's own log too.
      ShadowLog.stream = System.out
      sent()
    } finally {
      ShadowLog.stream = null
      System.setOut(out)
      System.setErr(err)
    }

    val logged = printed.toString()
    for (secret in listOf(MARKER_KEY, SUMMARY, "/v1/messages")) assertFalse(
        logged,
        secret in logged,
    )
  }

  @Test
  fun `logging, tracing and retries are off where the client is built`() {
    val backend = AnthropicBackend.builder().authToken(MARKER_KEY).baseUrl("https://a.test").build()
    val http = appOkHttp(LIMITS)
    val transport = OkHttpTransport(http, backend, Attempt {})

    val options = clientOptions(backend, transport)

    assertEquals(LogLevel.OFF, options.logLevel)
    assertEquals(OpenTelemetryOptions.ofEnabled(false), options.openTelemetry)
    assertEquals(0, options.maxRetries)
    // On, to reach a name's other addresses; AddressesTest holds that nothing is sent twice.
    assertTrue(http.retryOnConnectionFailure)
    assertFalse(http.followRedirects)
    assertFalse(http.followSslRedirects)
    assertEquals(null, http.cache)
  }

  @Test
  fun `a key or an address in the system properties is not used`() {
    val names = listOf("anthropic.apiKey", "anthropic.authToken", "anthropic.baseUrl")
    try {
      for (name in names) System.setProperty(name, "http://127.0.0.1:9/not-this")

      val headers = sent().headers.toMap()

      assertEquals("Bearer $MARKER_KEY", headers["authorization"])
      assertFalse("x-api-key" in headers)
    } finally {
      names.forEach(System::clearProperty)
    }
  }
}
