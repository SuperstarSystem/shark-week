package dev.alinanova.tidalwatch.remind

import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.words.Message
import dev.alinanova.tidalwatch.words.ReminderTexts
import java.io.IOException
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val TODAY = LocalDate.parse("2024-03-20")

/** Two shark weeks 28 days apart, so that the next one is guessed for [TODAY]. */
private val DUE = History(listOf(week(56), week(28)))

/** A shark week that is under way, and no other to guess from. */
private val ACTIVE = History(listOf(week(2)))

private val REMINDERS = Settings(remindersOn = true)
private val SOMETIMES = Settings(checkin = CheckinMode.SHARK)
private val BOTH = Settings(remindersOn = true, checkin = CheckinMode.MORE)

/** Made-up lists of two, so that what was picked says from which list and from where in it. */
private val ARRAYS =
    listOf(
            "heads-up title" to R.array.heads_up_titles,
            "heads-up body" to R.array.heads_up_bodies,
            "shark title" to R.array.checkin_shark_titles,
            "shark body" to R.array.checkin_shark_bodies,
            "other title" to R.array.checkin_other_titles,
            "other body" to R.array.checkin_other_bodies,
        )
        .associate { (words, id) -> id to arrayOf("first $words", "last $words") }

private val TEXTS = ReminderTexts(ARRAYS::getValue)

private val HEADS_UP = Message("first heads-up title", "first heads-up body")
private val CHECKIN_SHARK = Message("first shark title", "first shark body")
private val CHECKIN_OTHER = Message("first other title", "first other body")
private val CHECKIN_OTHER_LAST = Message("last other title", "last other body")

private fun week(daysAgo: Long) = SharkWeek(TODAY.minusDays(daysAgo), null)

/** A change that takes a second, so that it is still going when the next thing is asked for. */
private class SlowSettings(private val inner: SettingsRepository) : SettingsRepository by inner {
  override suspend fun update(change: (Settings) -> Settings) {
    delay(1.seconds)
    inner.update(change)
  }
}

/** Fails the first change, as a full disk would. */
private class FailingOnce(private val inner: SettingsRepository) : SettingsRepository by inner {
  private var failed = false

  override suspend fun update(change: (Settings) -> Settings) {
    if (!failed) {
      failed = true
      throw IOException("No room")
    }
    inner.update(change)
  }
}

private class UnreadableLogs(inner: LogRepository) : LogRepository by inner {
  override val history: Flow<History> = flow { throw IOException("Unreadable") }

  override suspend fun read(): History = throw IOException("Unreadable")
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderCheckTest {
  private val notifier = FakeNotifier()
  private var time = TODAY.atTime(13, 0)
  private var clockReadings = 0
  private val numbers = ArrayDeque<Double>()

  private var logs: LogRepository = FakeLogRepository()
  private var settings: SettingsRepository = FakeSettingsRepository()

  private fun given(history: History, chosen: Settings) {
    logs = FakeLogRepository(history)
    settings = FakeSettingsRepository(chosen)
  }

  private fun TestScope.queueScope() = CoroutineScope(StandardTestDispatcher(testScheduler))

  private fun TestScope.check(writes: Writes = Writes(queueScope())) =
      ReminderCheck(
          ReminderData(logs, settings),
          notifier,
          TEXTS,
          writes,
          now = {
            clockReadings++
            time
          },
          random = { numbers.removeFirstOrNull() ?: 0.0 },
      )

  private suspend fun kept() = settings.settings.first()

  private fun kinds() = notifier.shown.map { it.first }

  @Test
  fun `a heads-up is shown once for a guess and recorded as its start`() = runTest {
    given(DUE, REMINDERS)
    val check = check()

    check.run()
    time = time.plusDays(1)
    check.run()

    assertEquals(listOf(Part.HEADS_UP to HEADS_UP), notifier.shown)
    assertEquals(REMINDERS.copy(lastNotified = TODAY), kept())
  }

  @Test
  fun `a new guess gets a heads-up of its own`() = runTest {
    given(DUE, REMINDERS)
    val check = check()
    check.run()

    logs.addStart(TODAY)
    time = time.plusDays(25)
    check.run()

    assertEquals(listOf(Part.HEADS_UP, Part.HEADS_UP), kinds())
    assertEquals(TODAY.plusDays(28), kept().lastNotified)
  }

  @Test
  fun `there is no heads-up in a shark week, with reminders off or outside the window`() = runTest {
    given(History(DUE.sharkWeeks + week(1)), REMINDERS)
    check().run()
    given(DUE, Settings(remindersOn = false))
    check().run()
    given(DUE, REMINDERS)
    for (day in listOf(-4L, 4L)) {
      time = TODAY.plusDays(day).atTime(13, 0)
      check().run()
    }

    assertEquals(emptyList<Part>(), kinds())
    assertEquals(REMINDERS, kept())
  }

  @Test
  fun `a check-in is shown only from 9 in the morning to before 9 at night`() = runTest {
    for ((hour, minute, due) in
        listOf(
            Triple(8, 59, false),
            Triple(9, 0, true),
            Triple(20, 59, true),
            Triple(21, 0, false),
        )) {
      given(ACTIVE, SOMETIMES)
      notifier.clearAll()
      time = TODAY.atTime(hour, minute)

      check().run()

      assertEquals("at $hour:$minute", due, notifier.shown.isNotEmpty())
    }
  }

  @Test
  fun `a check-in is shown once a day and recorded as today`() = runTest {
    given(ACTIVE, SOMETIMES)
    val check = check()

    check.run()
    check.run()

    assertEquals(listOf(Part.CHECK_IN), kinds())
    assertEquals(SOMETIMES.copy(lastCheckin = TODAY), kept())

    time = time.plusDays(1)
    check.run()

    assertEquals(listOf(Part.CHECK_IN, Part.CHECK_IN), kinds())
  }

  @Test
  fun `there is no check-in on a day already logged`() = runTest {
    val logged = DayLog(TODAY, FlowLevel.entries.first(), emptyList(), "")
    given(History(ACTIVE.sharkWeeks, mapOf(TODAY to logged)), SOMETIMES)

    check().run()

    assertEquals(emptyList<Part>(), kinds())
    assertEquals(SOMETIMES, kept())
  }

  @Test
  fun `a check-in takes its words from the list for in or out of shark week`() = runTest {
    given(ACTIVE, SOMETIMES)
    check().run()
    given(History(), Settings(checkin = CheckinMode.MORE))
    check().run()

    assertEquals(
        listOf(Part.CHECK_IN to CHECKIN_SHARK, Part.CHECK_IN to CHECKIN_OTHER),
        notifier.shown,
    )
  }

  @Test
  fun `now and then goes by one random number and the words by another`() = runTest {
    val often = Settings(checkin = CheckinMode.MORE)
    given(History(), often)

    numbers += 0.5
    check().run()

    assertEquals(emptyList<Part>(), kinds())

    numbers += listOf(0.49, 0.99)
    check().run()

    assertEquals(listOf(Part.CHECK_IN to CHECKIN_OTHER_LAST), notifier.shown)
  }

  @Test
  fun `one run can show both, the heads-up first, by one reading of the clock`() = runTest {
    given(DUE, BOTH)

    check().run()

    assertEquals(listOf(Part.HEADS_UP, Part.CHECK_IN), kinds())
    assertEquals(BOTH.copy(lastNotified = TODAY, lastCheckin = TODAY), kept())
    assertEquals(1, clockReadings)
  }

  @Test
  fun `nothing is recorded for what could not be shown`() = runTest {
    given(DUE, BOTH)
    notifier.allowed.clear()

    check().run()

    assertEquals(BOTH, kept())
  }

  @Test
  fun `a heads-up that fails to show leaves the check-in working`() = runTest {
    given(DUE, BOTH)
    notifier.failing += Part.HEADS_UP

    check().run()

    assertEquals(listOf(Part.CHECK_IN), kinds())
    assertEquals(BOTH.copy(lastCheckin = TODAY), kept())
  }

  @Test
  fun `a check-in that fails to show leaves the heads-up working`() = runTest {
    given(DUE, BOTH)
    notifier.failing += Part.CHECK_IN

    check().run()

    assertEquals(listOf(Part.HEADS_UP), kinds())
    assertEquals(BOTH.copy(lastNotified = TODAY), kept())
  }

  @Test
  fun `a record that cannot be written leaves the other half working`() = runTest {
    given(DUE, BOTH)
    settings = FailingOnce(settings)

    check().run()

    assertEquals(listOf(Part.HEADS_UP, Part.CHECK_IN), kinds())
    assertEquals(BOTH.copy(lastCheckin = TODAY), kept())
  }

  @Test
  fun `a history that cannot be read ends the check quietly and frees the queue`() = runTest {
    given(DUE, BOTH)
    logs = UnreadableLogs(logs)
    val writes = Writes(queueScope())

    check(writes).run()
    var next = false
    writes.write { next = true }.join()

    assertEquals(emptyList<Part>(), kinds())
    assertTrue(next)
  }

  @Test
  fun `the run on opening does not check in`() = runTest {
    given(DUE, BOTH)

    check().run(setOf(Part.HEADS_UP))

    assertEquals(listOf(Part.HEADS_UP), kinds())
    assertEquals(BOTH.copy(lastNotified = TODAY), kept())
  }

  @Test
  fun `two checks at the same moment show one heads-up`() = runTest {
    given(DUE, REMINDERS)
    settings = SlowSettings(settings)
    val check = check()

    launch { check.run(setOf(Part.HEADS_UP)) }
    check.run()

    assertEquals(listOf(Part.HEADS_UP), kinds())
  }

  @Test
  fun `a check asked for before a delete writes nothing after it`() = runTest {
    given(DUE, BOTH)
    settings = SlowSettings(settings)
    val writes = Writes(queueScope())
    val check = check(writes)

    launch { check.run() }
    runCurrent()
    writes
        .write {
          logs.deleteEverything()
          settings.reset()
        }
        .join()
    testScheduler.advanceUntilIdle()

    assertEquals(Settings(), kept())
  }

  @Test
  fun `a run returns only when its check is done`() = runTest {
    given(DUE, REMINDERS)
    val writes = Writes(queueScope())
    val disk = CompletableDeferred<Unit>()
    writes.write { disk.await() }
    val run = launch { check(writes).run() }
    runCurrent()

    assertFalse(run.isCompleted)
    disk.complete(Unit)
    run.join()

    assertEquals(listOf(Part.HEADS_UP), kinds())
  }

  @Test
  fun `a run does not hang when the queue is stopped before its turn`() = runTest {
    given(DUE, REMINDERS)
    val scope = queueScope()
    val writes = Writes(scope)
    writes.write { CompletableDeferred<Unit>().await() }
    val run = launch { check(writes).run() }
    runCurrent()

    scope.cancel()
    run.join()

    assertEquals(emptyList<Part>(), kinds())
    assertEquals(REMINDERS, kept())
  }
}
