package dev.alinanova.tidalwatch.remind

import androidx.work.Constraints
import androidx.work.WorkManager
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val ZONE = ZoneId.of("Europe/Berlin")

private fun at(text: String): ZonedDateTime = LocalDateTime.parse(text).atZone(ZONE)

/** Fails the first time it is read, as a disk may. */
private class UnreadableOnce(private val inner: SettingsRepository) : SettingsRepository by inner {
  private var read = false

  override val settings: Flow<Settings> = flow {
    if (!read) {
      read = true
      throw IOException("Unreadable")
    }
    inner.settings.collect { emit(it) }
  }
}

@RunWith(RobolectricTestRunner::class)
class ReminderSchedulerTest {
  private var time = at("2024-03-20T12:59")

  @get:Rule val work = TestWorkManager { time.toInstant().toEpochMilli() }

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val settings = FakeSettingsRepository()
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private var broken = false

  private fun workManager(): WorkManager {
    check(!broken) { "No WorkManager" }
    return work.workManager
  }

  private fun scheduler(from: SettingsRepository = settings) =
      ReminderScheduler(from, ::workManager, { time }, scope)

  @After
  fun close() = runBlocking {
    scope.coroutineContext.job.cancelAndJoin()
    app.container.close()
  }

  private suspend fun until(condition: () -> Boolean) =
      withTimeout(10.seconds) { while (!condition()) delay(10.milliseconds) }

  /** For what must not happen: long enough for the watch to have done it. */
  private suspend fun aMoment() = delay(300.milliseconds)

  private suspend fun change(change: (Settings) -> Settings) {
    settings.update(change)
  }

  @Test
  fun `with both off there is no job`() = runBlocking {
    scheduler().start()

    aMoment()

    assertEquals(0, work.jobs().size)
  }

  @Test
  fun `either switch makes one daily job with no constraints`() = runBlocking {
    scheduler().start()
    for (on in listOf(Settings(remindersOn = true), Settings(checkin = CheckinMode.SHARK))) {
      change { on }
      until { work.jobs().size == 1 }

      val job = work.jobs().single()
      assertEquals(24.hours.inWholeMilliseconds, job.periodicityInfo!!.repeatIntervalMillis)
      assertEquals(Constraints.NONE, job.constraints)

      change { Settings() }
      until { work.jobs().isEmpty() }
    }
  }

  private fun firstDelayAt(clock: String): Long = runBlocking {
    time = at(clock)
    change { it.copy(remindersOn = true) }
    scheduler().start()
    until { work.jobs().size == 1 }
    work.jobs().single().initialDelayMillis
  }

  @Test
  fun `switched on at 12-59, the first run is a minute away`() {
    assertEquals(1.minutes.inWholeMilliseconds, firstDelayAt("2024-03-20T12:59"))
  }

  @Test
  fun `switched on at 13-00, the first run is tomorrow's`() {
    assertEquals(24.hours.inWholeMilliseconds, firstDelayAt("2024-03-20T13:00"))
  }

  @Test
  fun `switched on at 13-01, the first run is tomorrow's`() {
    assertEquals((24.hours - 1.minutes).inWholeMilliseconds, firstDelayAt("2024-03-20T13:01"))
  }

  @Test
  fun `13-00 stays 13-00 when the clocks change`() {
    assertEquals(at("2024-03-31T13:00"), nextAim(at("2024-03-30T13:00")))
    assertEquals(at("2024-10-27T13:00"), nextAim(at("2024-10-26T13:00")))
    // 23 and 25 hours later.
    assertEquals(at("2024-03-30T13:00").plusHours(23), nextAim(at("2024-03-30T13:00")))
    assertEquals(at("2024-10-26T13:00").plusHours(25), nextAim(at("2024-10-26T13:00")))
  }

  @Test
  fun `switching back and forth leaves one job or none, and one more start changes nothing`() =
      runBlocking {
        val scheduler = scheduler()
        scheduler.start()
        repeat(3) {
          change { it.copy(remindersOn = true) }
          until { work.jobs().size == 1 }
          change { it.copy(remindersOn = false) }
          until { work.jobs().isEmpty() }
        }
        change { it.copy(remindersOn = true) }
        until { work.jobs().size == 1 }

        scheduler.start()
        change { it.copy(checkin = CheckinMode.MORE) }
        aMoment()

        assertEquals(1, work.jobs().size)
      }

  @Test
  fun `a second start of the app keeps the job that is there`() = runBlocking {
    change { it.copy(remindersOn = true) }
    scheduler().start()
    until { work.jobs().size == 1 }
    val first = work.jobs().single()

    time = at("2024-03-20T18:00")
    scheduler().start()
    aMoment()

    val second = work.jobs().single()
    assertEquals(first.id, second.id)
    assertEquals(first.initialDelayMillis, second.initialDelayMillis)
  }

  @Test
  fun `settings that cannot be read end the watch, and the next start tries again`() = runBlocking {
    change { it.copy(remindersOn = true) }
    val scheduler = scheduler(UnreadableOnce(settings))
    scheduler.start()
    aMoment()
    assertEquals(0, work.jobs().size)

    scheduler.start()

    until { work.jobs().size == 1 }
  }

  @Test
  fun `a WorkManager that fails once is asked again at the next start`() = runBlocking {
    change { it.copy(remindersOn = true) }
    val scheduler = scheduler()
    broken = true
    scheduler.start()
    // The failure ends the watch, which a second start needs.
    until { scope.coroutineContext.job.children.none() }
    broken = false
    assertEquals(0, work.jobs().size)

    scheduler.start()

    until { work.jobs().size == 1 }
  }

  @Test
  fun `aiming a job that was cancelled does not bring it back`() = runBlocking {
    change { it.copy(remindersOn = true) }
    val scheduler = scheduler()
    scheduler.start()
    until { work.jobs().size == 1 }
    val id = work.jobs().single().id
    scope.coroutineContext.job.children.forEach { it.cancelAndJoin() }
    scheduler.cancel()

    scheduler.aimNextRun(id)

    assertEquals(0, work.jobs().size)
  }

  @Test
  fun `aiming a job that is not there makes none`() {
    assertThrows(Exception::class.java) {
      runBlocking { scheduler().aimNextRun(UUID.randomUUID()) }
    }

    assertTrue(work.jobs().isEmpty())
  }
}
