package dev.alinanova.tidalwatch.remind

import androidx.work.Clock
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestDriver
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * A WorkManager of the test's own, so that none is left over for the next one. It runs a job only
 * when [driver] says so. Every test in which the app may come to the front or delete everything
 * needs it.
 */
class TestWorkManager(private val clock: Clock = Clock { System.currentTimeMillis() }) :
    ExternalResource() {
  val workManager: WorkManager
    get() = WorkManager.getInstance(RuntimeEnvironment.getApplication())

  val driver: TestDriver
    get() = WorkManagerTestInitHelper.getTestDriver(RuntimeEnvironment.getApplication())!!

  /** The daily jobs that are there to run. */
  fun jobs(): List<WorkInfo> = known().filterNot { it.state.isFinished }

  /** Every daily job that WorkManager has a record of, a cancelled one too. */
  fun known(): List<WorkInfo> = runBlocking {
    workManager.getWorkInfosForUniqueWorkFlow(REMINDER_WORK_NAME).first()
  }

  override fun before() {
    WorkManagerTestInitHelper.initializeTestWorkManager(
        RuntimeEnvironment.getApplication(),
        Configuration.Builder()
            .setMinimumLoggingLevel(Int.MAX_VALUE)
            .setExecutor(SynchronousExecutor())
            .setClock(clock)
            .build(),
    )
  }

  override fun after() = WorkManagerTestInitHelper.closeWorkDatabase()
}
