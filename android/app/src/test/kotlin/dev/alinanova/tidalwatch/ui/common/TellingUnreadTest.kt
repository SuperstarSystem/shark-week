package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val DAY = LocalDate.parse("2024-03-20")

/** What the screens are given of logs that cannot be read. */
@OptIn(ExperimentalCoroutinesApi::class)
class TellingUnreadTest {
  private val inner = FakeLogRepository()
  private val logs = FailingLogs(inner)
  private val failures = Failures()
  private val saves = MutableStateFlow(0)
  private val seen = mutableListOf<History>()

  private fun TestScope.watch() =
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        logs.tellingUnread(failures, saves).history.collect { seen += it }
      }

  @Test
  fun `a read that fails is said once, and what was shown stays`() = runTest {
    val watching = watch()

    logs.broken.value = true
    assertEquals(Failure.READ, failures.waiting.value)
    assertEquals(listOf(History()), seen)

    failures.said(Failure.READ)
    saves.value++
    saves.value++
    assertNull(failures.waiting.value)
    assertTrue(watching.isActive)
  }

  @Test
  fun `logs that were never read say it by the sentence in place, not as well as a snackbar`() =
      runTest {
        logs.broken.value = true
        watch()

        assertNull(failures.waiting.value)
        assertEquals(true, failures.unread.first())
        assertEquals(emptyList<History>(), seen)
      }

  @Test
  fun `it is read again after the next save, and a later failure is said again`() = runTest {
    watch()
    logs.broken.value = true
    failures.said(Failure.READ)
    inner.addStart(DAY)

    logs.broken.value = false
    // Not by itself: there is no loop that tries.
    assertEquals(listOf(History()), seen)
    saves.value++
    assertEquals(History(listOf(SharkWeek(DAY, null))), seen.last())

    logs.broken.value = true
    assertEquals(Failure.READ, failures.waiting.value)
  }

  @Test
  fun `the logs are unread for as long as the read fails, and not once it works again`() = runTest {
    val states = mutableListOf<Boolean>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      failures.unread.collect { states += it }
    }
    watch()
    assertEquals(listOf(false), states)

    logs.broken.value = true
    // Said and gone, yet still unread.
    failures.said(Failure.READ)
    assertEquals(listOf(false, true), states)

    logs.broken.value = false
    saves.value++
    assertEquals(listOf(false, true, false), states)
  }

  @Test
  fun `a screen that stops watching leaves the logs read`() = runTest {
    val watching = watch()
    logs.broken.value = true
    assertEquals(true, failures.unread.first())

    watching.cancel()

    assertEquals(false, failures.unread.first())
  }

  @Test
  fun `several screens that cannot read the logs are one unread, until all read again`() = runTest {
    val first = watch()
    watch()
    logs.broken.value = true
    assertEquals(true, failures.unread.first())

    first.cancel()
    assertEquals(true, failures.unread.first())
  }
}
