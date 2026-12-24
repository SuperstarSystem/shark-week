package dev.alinanova.tidalwatch.tips

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val WAIT_SECONDS = 5L
private const val SOCKET_TIMEOUT_MILLIS = 5000

/** A request as it arrived. Header names are in lower case. */
internal class Received(
    val method: String,
    val path: String,
    val headers: List<Pair<String, String>>,
    val body: String,
)

/** An HTTP answer with its Content-Length. */
internal fun response(status: Int, body: String, extra: String = ""): ByteArray {
  val bytes = body.encodeToByteArray()
  val head = "HTTP/1.1 $status Made up\r\nContent-Length: ${bytes.size}\r\n$extra\r\n"
  return head.encodeToByteArray() + bytes
}

/**
 * A plain socket server on this machine. [behaviour] is run for each request read, and the
 * connection is closed when it returns. Everything stays in memory.
 */
internal class FakeServer(
    private val behaviour: FakeServer.(Socket) -> Unit = { it.send(response(200, "{}")) }
) : AutoCloseable {
  private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
  private val open = CopyOnWriteArrayList<Socket>()

  val url = URL("http://127.0.0.1:${socket.localPort}/v1/messages")
  val requests = CopyOnWriteArrayList<Received>()
  val connections = CopyOnWriteArrayList<Socket>()
  /** How many bytes arrived on all connections. */
  @Volatile var bytesReceived = 0
  val asked = CountDownLatch(1)
  val accepted = CountDownLatch(1)
  /** Counted down when a behaviour finds that the client has closed the connection. */
  val closed = CountDownLatch(1)

  init {
    thread(isDaemon = true) {
      while (!socket.isClosed) {
        val connection = runCatching { socket.accept() }.getOrNull() ?: break
        open += connection
        connections += connection
        accepted.countDown()
        thread(isDaemon = true) { runCatching { connection.use(::serve) } }
      }
    }
  }

  private fun serve(connection: Socket) {
    connection.soTimeout = SOCKET_TIMEOUT_MILLIS
    val request = read(connection.getInputStream()) ?: return
    requests += request
    asked.countDown()
    behaviour(connection)
  }

  private fun read(input: InputStream): Received? {
    val head = ByteArrayOutputStream()
    while (!head.toString("ISO-8859-1").endsWith("\r\n\r\n")) {
      val next = input.read()
      if (next < 0) return null
      synchronized(this) { bytesReceived++ }
      head.write(next)
    }
    val lines = head.toString("ISO-8859-1").trimEnd().split("\r\n")
    val (method, path) = lines.first().split(' ')
    val headers =
        lines.drop(1).map { line ->
          line.substringBefore(':').lowercase() to line.substringAfter(':').trim()
        }
    val length = headers.firstOrNull { it.first == "content-length" }?.second?.toInt() ?: 0
    val body = ByteArray(length)
    var done = 0
    while (done < length) {
      val count = input.read(body, done, length - done)
      if (count < 0) break
      done += count
    }
    synchronized(this) { bytesReceived += done }
    return Received(method, path, headers, body.decodeToString(0, done))
  }

  fun Socket.send(bytes: ByteArray) {
    getOutputStream().write(bytes)
    getOutputStream().flush()
  }

  /** Says nothing until the client closes the connection, or for a few seconds. */
  fun Socket.awaitClose() {
    val end = runCatching { getInputStream().read() }
    // A reset is a close too; only running out of patience is not.
    if (end.getOrNull() == -1 || end.exceptionOrNull() is SocketException) {
      closed.countDown()
    }
  }

  fun sawClose(): Boolean = closed.await(WAIT_SECONDS, TimeUnit.SECONDS)

  /** Refuses every connection from now on; those open stay. */
  fun stopListening() = socket.close()

  override fun close() {
    socket.close()
    open.forEach { it.close() }
  }
}
