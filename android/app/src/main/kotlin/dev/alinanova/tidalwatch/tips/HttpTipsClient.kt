package dev.alinanova.tidalwatch.tips

import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.core.tips.tipsRequestBody
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val MESSAGES_URL = "https://api.anthropic.com/v1/messages"
private const val HOST = "api.anthropic.com"
private const val HTTPS_PORT = 443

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
 * Asks over the platform's own HTTP, with no library.
 *
 * Headers sent on purpose: content-type, authorization, anthropic-version, and a constant
 * User-Agent, Accept and Connection, because the platform's own would name the phone or keep the
 * connection. The platform adds Host and Content-Length by itself, and Android also Accept-Encoding
 * (gzip), which says nothing about the phone. No Accept-Language is sent, and not the web app's
 * browser-only header.
 *
 * Exactly one request: redirects are not followed, and a body of fixed length cannot be sent again
 * behind our back. Nothing is logged, and what goes wrong is told by the answer alone, never by the
 * platform's exception.
 */
internal class HttpTipsClient
private constructor(
    val address: URL,
    private val limits: TimeLimits,
    dispatcher: CoroutineDispatcher,
    private val beforeSending: () -> Unit,
) : TipsClient {
  constructor() : this(anthropicOnly(MESSAGES_URL), TimeLimits(), Dispatchers.IO, {})

  // Not a child of the caller: a name lookup cannot be interrupted, and nobody should wait for it.
  private val requests = CoroutineScope(SupervisorJob() + dispatcher)

  override suspend fun ask(key: String, model: TipsModel, text: String): TipsAnswer =
      // A header cannot hold such a key, and the platform's complaint about it would quote it.
      if (key.any { it !in HEADER_SAFE }) TipsAnswer.WrongKey
      else post(key, tipsRequestBody(model, text).encodeToByteArray())

  private suspend fun post(key: String, body: ByteArray): TipsAnswer {
    val exchange = prepared(key, body) ?: return TipsAnswer.NotSent
    val answer = requests.async { exchange.run() }
    return try {
      withTimeoutOrNull(limits.whole) {
        val reached = withTimeoutOrNull(limits.connect) { exchange.connected.await() }
        if (reached == null && exchange.giveUpBeforeSending()) TipsAnswer.NotSent
        else answer.await()
      } ?: exchange.giveUp()
    } finally {
      exchange.giveUp()
      // Closing a connection can itself use the network, so it is not done on the caller's thread.
      requests.launch { exchange.close() }
    }
  }

  /** The request, not yet sent: nothing here touches the network. */
  private fun prepared(key: String, body: ByteArray): Exchange? =
      try {
        val connection = address.openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setFixedLengthStreamingMode(body.size)
        // Each of these bounds one step only; the overall limits are kept by ask.
        connection.connectTimeout = limits.connect.inWholeMilliseconds.toInt()
        connection.readTimeout = limits.whole.inWholeMilliseconds.toInt()
        connection.setRequestProperty("content-type", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $key")
        connection.setRequestProperty("anthropic-version", "2026-10-21")
        connection.setRequestProperty("User-Agent", "TidalWatch")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Connection", "close")
        Exchange(connection, body, beforeSending)
      } catch (expected: Exception) {
        null
      }

  companion object {
    /** For tests only: another [address], shorter [limits] and a step before anything is sent. */
    fun forTest(
        address: URL,
        limits: TimeLimits,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        beforeSending: () -> Unit = {},
    ): HttpTipsClient = HttpTipsClient(address, limits, dispatcher, beforeSending)
  }
}
