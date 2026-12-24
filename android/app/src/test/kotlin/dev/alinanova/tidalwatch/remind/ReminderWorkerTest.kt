package dev.alinanova.tidalwatch.remind

import android.app.NotificationManager
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.lists.Message
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.di.DELETION_MARKER_NAME
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import java.io.File
import java.security.Security
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private val TODAY = LocalDate.parse("2024-03-20")
private val ZONE = ZoneId.of("Europe/Berlin")

private fun at(text: String): ZonedDateTime = LocalDateTime.parse(text).atZone(ZONE)

/**
 * The daily job, the check on opening and "Delete everything", through the app's container over the
 * real files. Only the time, and what a test breaks, are its own.
 */
@RunWith(RobolectricTestRunner::class)
class ReminderWorkerTest {
  private var time = at("2024-03-20T13:20")

  @get:Rule val work = TestWorkManager { time.toInstant().toEpochMilli() }

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val manager = app.getSystemService(NotificationManager::class.java)
  private val container by lazy { app.container }

  private val models = HandModelsClient()

  /** Every notification handed over, also one that only replaced another. */
  private val alerts = CopyOnWriteArrayList<Part>()

  /** How often WorkManager was asked for. In a run of the job, that is the aim at the next one. */
  @Volatile private var asked = 0
  @Volatile private var broken = false

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    // The application's own one has opened nothing, and gives way to one that the test can set.
    runBlocking { app.container.close() }
    app.container =
        AppContainer(
            app,
            SoftwareSecretKeys(),
            HandClient(),
            ReminderSources(app, { time }, ::workManager, ::watch),
            models,
            pinHasher = FakePinHasher(),
            biometricGate = FakeBiometricGate(),
        )
  }

  @After
  fun close() = runBlocking {
    container.close()
    Security.removeProvider("AndroidKeyStore")
  }

  private fun workManager(): WorkManager {
    asked++
    check(!broken) { "No WorkManager" }
    return work.workManager
  }

  private fun watch(inner: Notifier) =
      object : Notifier by inner {
        override fun show(kind: Part, message: Message) =
            inner.show(kind, message).also { if (it) alerts += kind }
      }

  /** A heads-up is due today, and reminders are on. */
  private suspend fun due() {
    container.logs.addStart(TODAY.minusDays(56))
    container.logs.addStart(TODAY.minusDays(28))
    container.settings.update { it.copy(remindersOn = true) }
  }

  private suspend fun settings(): Settings = container.settings.settings.first()

  private suspend fun until(condition: suspend () -> Boolean) =
      withTimeout(10.seconds) { while (!condition()) delay(10.milliseconds) }

  private suspend fun runWorker(): ListenableWorker.Result =
      TestListenableWorkerBuilder<ReminderWorker>(app).build().doWork()

  /** The job as the app makes it, without the watch that made it going on. */
  private suspend fun enqueued(): WorkInfo {
    val watch = CoroutineScope(Dispatchers.Default + SupervisorJob())
    ReminderScheduler(container.settings, { work.workManager }, { time }, watch).start()
    until { work.jobs().size == 1 }
    watch.coroutineContext.job.cancelAndJoin()
    return work.jobs().single()
  }

  private fun nextRun() = work.jobs().single().nextScheduleTimeMillis

  private fun millis(text: String) = at(text).toInstant().toEpochMilli()

  /** Lets the job run by its own id, and returns when it has aimed the next run at [next]. */
  private suspend fun runJob(first: Boolean, next: String) {
    val id = work.jobs().single().id
    if (first) work.driver.setInitialDelayMet(id) else work.driver.setPeriodDelayMet(id)
    until { work.jobs().single().state == WorkInfo.State.ENQUEUED && nextRun() == millis(next) }
  }

  @Test
  fun `a run checks, records and waits for both`() = runBlocking {
    due()

    assertEquals(ListenableWorker.Result.success(), runWorker())

    assertEquals(listOf(Part.HEADS_UP), alerts.toList())
    assertEquals(TODAY, settings().lastNotified)
  }

  @Test
  fun `a run that fails at every step still reports success`() = runBlocking {
    due()
    broken = true
    container.close()

    assertEquals(ListenableWorker.Result.success(), runWorker())
  }

  @Test
  fun `a run that is stopped ends cancelled and gives no result`() = runBlocking {
    due()
    container.finishCutShortDelete()
    val release = CompletableDeferred<Unit>()
    container.writes.write { release.await() }
    var result: ListenableWorker.Result? = null
    // Up to where the check waits its turn behind the save that is held.
    val run = launch(start = CoroutineStart.UNDISPATCHED) { result = runWorker() }

    run.cancelAndJoin()
    release.complete(Unit)

    assertTrue(run.isCancelled)
    assertNull(result)
  }

  @Test
  fun `a delete that was cut short is finished before the check`() = runBlocking {
    due()
    File(app.noBackupFilesDir, DELETION_MARKER_NAME).createNewFile()

    runWorker()

    assertEquals(History(), container.logs.history.first())
    assertEquals(emptyList<Part>(), alerts.toList())
  }

  @Test
  fun `each run aims the next one at the next 13-00, whenever it really ran`() = runBlocking {
    due()
    enqueued()

    runJob(first = true, next = "2024-03-21T13:00")
    time = at("2024-03-21T22:40")
    runJob(first = false, next = "2024-03-22T13:00")
    time = at("2024-03-23T02:10")
    runJob(first = false, next = "2024-03-23T13:00")
  }

  @Test
  fun `a run whose aim fails leaves the job there, and its next period still runs`() = runBlocking {
    due()
    val job = enqueued()
    broken = true

    work.driver.setInitialDelayMet(job.id)
    until { asked == 1 && work.jobs().single().state == WorkInfo.State.ENQUEUED }
    work.driver.setPeriodDelayMet(job.id)
    until { asked == 2 && work.jobs().single().state == WorkInfo.State.ENQUEUED }

    assertEquals(job.id, work.jobs().single().id)
  }

  @Test
  fun `coming to the front gives the heads-up and schedules the job`() = runBlocking {
    due()

    container.followTheFront(flowOf(Unit))

    until { alerts.isNotEmpty() && work.jobs().size == 1 }
    assertEquals(listOf(Part.HEADS_UP), alerts.toList())
  }

  @Test
  fun `coming to the front does not check in`() = runBlocking {
    container.logs.addStart(TODAY.minusDays(2))
    container.settings.update { it.copy(checkin = CheckinMode.SHARK) }

    container.followTheFront(flowOf(Unit))
    until { work.jobs().size == 1 }
    delay(500.milliseconds)

    assertEquals(emptyList<Part>(), alerts.toList())
    // The same check does check in when the job runs it.
    runWorker()
    assertEquals(listOf(Part.CHECK_IN), alerts.toList())
  }

  @Test
  fun `opening the app and the job at the same moment show one heads-up`() = runBlocking {
    due()

    coroutineScope {
      val job = async { runWorker() }
      container.followTheFront(flowOf(Unit))
      job.await()
    }
    until { container.opened.value }
    delay(500.milliseconds)

    assertEquals(listOf(Part.HEADS_UP), alerts.toList())
  }

  @Test
  fun `a check that started before Delete everything writes nothing after it`() = runBlocking {
    repeat(5) {
      due()
      coroutineScope {
        // It takes its place in the queue before the delete does.
        launch(start = CoroutineStart.UNDISPATCHED) { container.reminders.check.run() }
        assertTrue(container.deleteEverything())
      }

      assertEquals(Settings(), settings())
      assertEquals(History(), container.logs.history.first())
      assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
  }

  // No watch is on the settings here, which would take the job away too: only the delete's own
  // step can.
  @Test
  fun `Delete everything takes away the job and what is shown, also twice`() = runBlocking {
    due()
    enqueued()
    runWorker()
    assertFalse(shadowOf(manager).allNotifications.isEmpty())

    repeat(2) { assertTrue(container.deleteEverything()) }

    assertEquals(emptyList<WorkInfo>(), work.known())
    assertTrue(shadowOf(manager).allNotifications.isEmpty())
  }

  @Test
  fun `Delete everything clears what is shown, also when WorkManager fails`() = runBlocking {
    due()
    runWorker()
    assertFalse(shadowOf(manager).allNotifications.isEmpty())
    broken = true

    assertFalse(container.deleteEverything())

    assertTrue(shadowOf(manager).allNotifications.isEmpty())
  }
}
