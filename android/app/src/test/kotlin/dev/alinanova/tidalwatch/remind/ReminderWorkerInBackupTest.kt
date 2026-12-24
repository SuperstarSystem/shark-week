package dev.alinanova.tidalwatch.remind

import android.app.Application
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The daily job in a process as the phone's own backup starts it: with no `TidalWatchApp`. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ReminderWorkerInBackupTest {
  @Test
  fun `with Android's plain Application the job asks to be run again, and does not crash`() =
      runBlocking {
        val app = RuntimeEnvironment.getApplication()

        val result = TestListenableWorkerBuilder<ReminderWorker>(app).build().doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
      }
}
