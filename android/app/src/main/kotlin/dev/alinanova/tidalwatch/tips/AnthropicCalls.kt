package dev.alinanova.tidalwatch.tips

import com.anthropic.backends.AnthropicBackend
import com.anthropic.client.AnthropicClient
import com.anthropic.client.AnthropicClientImpl
import com.anthropic.core.ClientOptions
import com.anthropic.core.LogLevel
import com.anthropic.core.http.HttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.ErrorType
import java.net.URL
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns

private const val HOST = "api.anthropic.com"
internal const val ANTHROPIC_URL = "https://$HOST"
private const val HTTPS_PORT = 443
private const val UNAUTHORIZED = 401
private const val API_VERSION = "2026-10-21"

/** The printable characters of ASCII, which are all a header value may safely hold. */
private val HEADER_SAFE = ' '..'~'

/** [connect] is for finding and reaching the server, [whole] for everything up to the answer. */
internal data class TimeLimits(val connect: Duration = 15.seconds, val whole: Duration = 90.seconds)

/** [address], if it is https to Anthropic's API and nothing else. */
internal fun anthropicOnly(address: String): URL {
  val url = URL(address)
  require(
      url.protocol == "https" &&
          url.host == HOST &&
          (url.port == -1 || url.port == HTTPS_PORT) &&
          url.userInfo == null
  ) {
    "Tips are only asked from https://$HOST"
  }
  return url
}

/**
 * How the library is set up, all of it here: its own defaults retry, read the environment for
 * logging and can trace. The key goes as a Bearer token. Nothing is read from the environment or
 * from system properties; in particular never `fromEnv`.
 */
internal fun clientOptions(backend: AnthropicBackend, transport: HttpClient): ClientOptions =
    ClientOptions.builder()
        .httpClient(transport)
        .backend(backend)
        .baseUrl(backend.baseUrl())
        .maxRetries(0)
        .logLevel(LogLevel.OFF)
        .openTelemetry(false)
        .replaceHeaders("anthropic-version", API_VERSION)
        .build()

/**
 * One request at a time through Anthropic's library, within the overall limits. [beforeSending]
 * runs when the server has been reached and nothing has been sent. [dns] is for tests of a name
 * with several addresses; the app's own client takes the system's, and whatever the addresses, only
 * a server with a certificate for the name in [base] is talked to.
 */
internal class AnthropicCalls(
    val base: URL,
    val limits: TimeLimits,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val beforeSending: () -> Unit = {},
    dns: Dns = Dns.SYSTEM,
) {
  // Not a child of the caller: a name lookup cannot be interrupted, and nobody should wait for it.
  private val requests = CoroutineScope(SupervisorJob() + dispatcher)
  private val http by lazy { appOkHttp(limits, dns) }

  /**
   * Makes the one request that [ask] makes of the client it is given. Nothing is thrown of what
   * goes wrong: the library's exceptions can quote the request and the answer. Cancelling gives the
   * request up. [within] is less than the whole limit when an earlier request used part of it.
   */
  suspend fun <T> call(
      key: String,
      within: Duration = limits.whole,
      ask: (AnthropicClient) -> T,
  ): Outcome<T> {
    // A header cannot hold such a key, and the complaint about it could quote it. With a blank one
    // the library would look for a key of its own.
    if (key.isBlank() || key.any { it !in HEADER_SAFE }) return Outcome.Refused(UNAUTHORIZED)
    val attempt = Attempt(beforeSending)
    val answer = requests.async { run(key, attempt, ask) }
    return try {
      withTimeoutOrNull(within) {
        val reached = withTimeoutOrNull(limits.connect) { attempt.connected.await() }
        if (reached == null && attempt.giveUpBeforeSending()) Outcome.NotSent else answer.await()
      } ?: attempt.giveUp()
    } finally {
      attempt.giveUp()
      // Closing a connection can itself use the network, so it is not done on the caller's thread.
      requests.launch { attempt.call?.cancel() }
    }
  }

  private fun <T> run(key: String, attempt: Attempt, ask: (AnthropicClient) -> T): Outcome<T> =
      try {
        val backend = AnthropicBackend.builder().authToken(key).baseUrl(base.toString()).build()
        val transport = OkHttpTransport(http, backend, attempt)
        val client = AnthropicClientImpl(clientOptions(backend, transport))
        val value = ask(client)
        attempt.refusal() ?: Outcome.Answered(value)
      } catch (refused: AnthropicServiceException) {
        // The type is all that is read of it: the message can quote the request.
        attempt.refusal(typeOf(refused)) ?: attempt.failure()
      } catch (expected: Exception) {
        attempt.failure()
      } finally {
        attempt.connectingOver()
      }

  private fun typeOf(refused: AnthropicServiceException): ErrorType? =
      try {
        refused.type().getOrNull()
      } catch (expected: Exception) {
        null
      }
}
