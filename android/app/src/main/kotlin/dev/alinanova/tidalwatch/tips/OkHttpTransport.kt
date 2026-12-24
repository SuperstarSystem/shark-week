package dev.alinanova.tidalwatch.tips

import com.anthropic.backends.AnthropicBackend
import com.anthropic.core.RequestOptions
import com.anthropic.core.http.Headers as LibraryHeaders
import com.anthropic.core.http.HttpClient
import com.anthropic.core.http.HttpRequest
import com.anthropic.core.http.HttpResponse
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import okhttp3.Authenticator
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink

private const val MAX_ANSWER_BYTES = 1024 * 1024
private const val CHUNK_BYTES = 8 * 1024

/**
 * The only headers that leave the phone, in lower case: see "The tips request" in
 * android/CONSTRAINTS.md. A header that is not named here is taken out, so that a newer version of
 * the library cannot start telling something about the phone unnoticed.
 */
private val SENT_HEADERS =
    setOf(
        "accept",
        "accept-encoding",
        "anthropic-version",
        "authorization",
        "connection",
        "content-length",
        "content-type",
        "host",
        "user-agent",
        "x-stainless-kotlin-version",
        "x-stainless-lang",
        "x-stainless-package-version",
        "x-stainless-retry-count",
    )

/**
 * OkHttp with everything off that would follow an answer elsewhere or keep something of it.
 *
 * Its retrying of a failed connection is on, because that is also what moves it on to a name's next
 * address when one cannot be reached. It does not make a request go twice: [Attempt] lets sending
 * begin once, and [OkHttpTransport] asks it before the first byte of every try.
 *
 * No connection is kept for a later request: one that the server had closed in the meantime would
 * fail only after sending had begun, which is a different answer from "nothing was sent", and might
 * tempt a resend. Every request connects afresh and says so. Only HTTP/1.1 is spoken: HTTP/2 has
 * resends of its own.
 */
internal fun appOkHttp(limits: TimeLimits, dns: Dns = Dns.SYSTEM): OkHttpClient =
    OkHttpClient.Builder()
        .dns(dns)
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .retryOnConnectionFailure(true)
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .authenticator(Authenticator.NONE)
        .proxyAuthenticator(Authenticator.NONE)
        // Each of these bounds one step only; the overall limits are kept around the call.
        .connectTimeout(limits.connect.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        .readTimeout(limits.whole.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        .writeTimeout(limits.whole.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        .build()

/**
 * The HTTP layer under Anthropic's library, for one request: the library's own cannot say whether
 * anything was sent, and OkHttp by itself would send a request again after some answers. It goes to
 * the backend's address and nowhere else, and reads the whole answer, up to a megabyte, before the
 * library sees it.
 */
internal class OkHttpTransport(
    http: OkHttpClient,
    private val backend: AnthropicBackend,
    private val attempt: Attempt,
) : HttpClient {
  // Below everything the library and OkHttp add, when the server has been reached.
  private val client = http.newBuilder().addNetworkInterceptor(Interceptor(::send)).build()

  override fun execute(request: HttpRequest, requestOptions: RequestOptions): HttpResponse {
    // The library leaves it to its HTTP layer to put the key on a request.
    val call = client.newCall(outgoing(backend.authorizeRequest(backend.prepareRequest(request))))
    attempt.call = call
    return call.execute().use { answer ->
      val body =
          answer.body?.byteStream()?.readAtMost(MAX_ANSWER_BYTES) { attempt.isWanted }
              ?: throw IOException("No answer to read")
      Read(answer.code, answer.headers, body)
    }
  }

  // The app asks only on a thread of its own, one request at a time.
  override fun executeAsync(
      request: HttpRequest,
      requestOptions: RequestOptions,
  ): CompletableFuture<HttpResponse> = throw UnsupportedOperationException()

  override fun close() = Unit

  private fun outgoing(request: HttpRequest): Request {
    val url = request.url()
    require(url.startsWith("${backend.baseUrl()}/")) { "Not the address the app talks to" }
    val builder = Request.Builder().url(url)
    val headers = request.headers
    for (name in headers.names()) {
      for (value in headers.values(name)) builder.addHeader(name, value)
    }
    return builder.method(request.method.name, body(request)).build()
  }

  private fun body(request: HttpRequest): RequestBody? {
    val body = request.body().orElse(null) ?: return null
    val bytes = ByteArrayOutputStream().also(body::writeTo).toByteArray()
    return OnceOnly(bytes.toRequestBody(body.contentType()?.toMediaType()))
  }

  private fun send(chain: Interceptor.Chain): Response {
    if (!attempt.beginSending()) throw IOException("Given up")
    val request = chain.request()
    val kept = Headers.Builder()
    for ((name, value) in request.headers) {
      if (name.lowercase() in SENT_HEADERS) kept.add(name, value)
    }
    // OkHttp's own names OkHttp and its version; these say the same for every phone.
    kept["User-Agent"] = "TidalWatch"
    kept["Accept"] = "application/json"
    kept["Connection"] = "close"
    val answer = chain.proceed(request.newBuilder().headers(kept.build()).build())
    // Noted here, where the answer arrives, so that nothing OkHttp does next can lose it.
    attempt.status = answer.code
    // OkHttp would send the request again by itself after a 408, and after a 503 that says
    // "Retry-After: 0". Told to wait, it leaves both alone.
    return answer.newBuilder().header("Retry-After", "1").build()
  }
}

/** A body that OkHttp may not send a second time, whatever the answer says. */
private class OnceOnly(private val body: RequestBody) : RequestBody() {
  override fun contentType() = body.contentType()

  override fun contentLength() = body.contentLength()

  override fun writeTo(sink: BufferedSink) = body.writeTo(sink)

  override fun isOneShot() = true
}

/** An answer that has been read to its end. */
private class Read(
    private val status: Int,
    private val answered: Headers,
    private val bytes: ByteArray,
) : HttpResponse {
  override fun statusCode(): Int = status

  override fun headers(): LibraryHeaders {
    val headers = LibraryHeaders.builder()
    for ((name, value) in answered) headers.put(name, value)
    return headers.build()
  }

  override fun body(): InputStream = ByteArrayInputStream(bytes)

  override fun close() = Unit
}

/**
 * All of the stream, or null if it holds more than [limit] bytes or [wanted] turns false while it
 * comes in: cancelling from outside does not end a read under way on every platform.
 */
private fun InputStream.readAtMost(limit: Int, wanted: () -> Boolean): ByteArray? {
  val all = ByteArrayOutputStream()
  val chunk = ByteArray(CHUNK_BYTES)
  while (all.size() <= limit && wanted()) {
    val count = read(chunk)
    if (count < 0) return all.toByteArray().takeIf { it.size <= limit }
    all.write(chunk, 0, count)
  }
  return null
}
