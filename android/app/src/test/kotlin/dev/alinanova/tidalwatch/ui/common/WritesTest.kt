package dev.alinanova.tidalwatch.ui.common

import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

private const val SAVES = 200
private const val LIMIT_MILLIS = 5_000L

class WritesTest {
  private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
  private val writes = Writes(scope)

  @After fun cancel() = scope.cancel()

  @Test
  fun `saves land in the order they were made, on many threads`() = runBlocking {
    val landed = Collections.synchronizedList(mutableListOf<Int>())
    val done = CompletableDeferred<Unit>()

    repeat(SAVES) { number ->
      writes.write {
        // Some take longer than the ones behind them.
        if (number % 7 == 0) delay(1) else yield()
        landed += number
      }
    }
    writes.write { done.complete(Unit) }
    withTimeout(LIMIT_MILLIS) { done.await() }

    assertEquals((0 until SAVES).toList(), landed)
  }

  @Test
  fun `a save that fails stops neither the app nor the queue`() = runBlocking {
    val after = CompletableDeferred<String>()
    var uncaught: Throwable? = null
    val before = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { _, thrown -> uncaught = thrown }
    try {
      val failing = writes.write { throw IOException("made up") }
      writes.write { after.complete("landed") }

      assertEquals("landed", withTimeout(LIMIT_MILLIS) { after.await() })
      failing.join()
      assertFalse(failing.isCancelled)
      assertNull(uncaught)
    } finally {
      Thread.setDefaultUncaughtExceptionHandler(before)
    }
  }

  @Test
  fun `a save outlives the scope of the screen that made it`() = runBlocking {
    val screen = CoroutineScope(Dispatchers.Default + SupervisorJob())
    val disk = CompletableDeferred<Unit>()
    val saved = CompletableDeferred<String>()

    // One save is under way and the next is waiting for it when the screen goes away.
    screen
        .launch {
          writes.write { disk.await() }
          writes.write { saved.complete("kept") }
        }
        .join()
    screen.cancel()
    disk.complete(Unit)

    assertEquals("kept", withTimeout(LIMIT_MILLIS) { saved.await() })
  }
}
