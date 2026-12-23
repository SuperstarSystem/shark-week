package dev.alinanova.tidalwatch

import android.content.Intent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import dev.alinanova.tidalwatch.data.settingsFile
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.remind.TestWorkManager
import java.io.File
import java.security.Security
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * The app from its start to its first screen, with the process coming to the front as on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class OpeningActivityTest {
  // The app schedules its job when it comes to the front, and takes it away on a delete.
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val process = ProcessLifecycleOwner.get().lifecycle as LifecycleRegistry
  private lateinit var activity: ActivityController<MainActivity>

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    // Setting up the test's WorkManager made the folder, which the app must not make before it has
    // opened.
    File(app.dataDir, "databases").deleteRecursively()
  }

  private fun launch(intent: Intent? = null) {
    activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
  }

  @After
  fun close() {
    process.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    activity.close()
    runBlocking { app.container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  private fun homes() = compose.onAllNodes(hasText("Home")).fetchSemanticsNodes().size

  /** Fails if a screen shows, or a file is made, while the app has not come to the front. */
  private fun assertNothingIsRead() {
    // Long enough for the files to be opened, if anything read them. No screen may: what it read
    // could be what a delete that was cut short is about to remove.
    repeat(20) {
      Thread.sleep(50)
      compose.waitForIdle()
      assertEquals(0, homes())
    }

    assertFalse(File(app.dataDir, "databases").exists())
    assertFalse(settingsFile(app).parentFile!!.exists())
  }

  @Test
  fun `nothing is shown before the app has opened, and Home is after it`() {
    launch()
    assertNothingIsRead()

    process.handleLifecycleEvent(Lifecycle.Event.ON_START)

    compose.waitUntil(10_000) { homes() > 0 }
  }

  @Test
  fun `started by a tap on a check-in, nothing is read before the app has opened either`() {
    launch(MainActivity.openLogIntent(app))
    assertNothingIsRead()

    process.handleLifecycleEvent(Lifecycle.Event.ON_START)

    compose.waitUntil(10_000) {
      compose.onAllNodes(hasText("Flow")).fetchSemanticsNodes().isNotEmpty()
    }
  }
}
