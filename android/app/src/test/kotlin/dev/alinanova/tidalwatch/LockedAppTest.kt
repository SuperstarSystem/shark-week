package dev.alinanova.tidalwatch

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.result.ActivityResultRegistry
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.lock.LOCK_FILE_NAME
import dev.alinanova.tidalwatch.lock.LockRecord
import dev.alinanova.tidalwatch.lock.LockStore
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import java.io.File
import java.security.Security
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** The store's work waits while [held]. */
internal class GatedDispatcher : CoroutineDispatcher() {
  var held = false
    set(value) {
      field = value
      if (!value) while (waiting.isNotEmpty()) waiting.removeAt(0).let { (c, b) -> run(c, b) }
    }

  private val waiting = mutableListOf<Pair<CoroutineContext, Runnable>>()

  override fun dispatch(context: CoroutineContext, block: Runnable) {
    if (held) waiting += context to block else run(context, block)
  }

  private fun run(context: CoroutineContext, block: Runnable) =
      Dispatchers.IO.dispatch(context, block)
}

/** The app with a lock, as it is put together: what its activity tests share. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
internal abstract class LockedAppTest {
  @get:Rule val work = TestWorkManager()

  @get:Rule val compose = createEmptyComposeRule()

  protected val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  protected val hasher = FakePinHasher()
  protected val gate = FakeBiometricGate()
  protected val client = HandClient()
  protected val secretKeys = SoftwareSecretKeys()
  protected val lockFiles = GatedDispatcher()
  protected val front = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
  protected val lockFile = File(app.noBackupFilesDir, LOCK_FILE_NAME)
  protected var millis = 1_000_000L
  protected var activity: ActivityController<MainActivity>? = null

  protected val container
    get() = app.container

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    runBlocking {
      app.container.close()
      app.container = newContainer()
      container.logs.replaceAll(LOGGED)
    }
  }

  /** What a new process of the app would be made of, over the same phone. */
  protected fun newContainer() =
      AppContainer(
          app,
          secretKeys,
          client,
          modelsClient = HandModelsClient(),
          pinHasher = hasher,
          biometricGate = gate,
          clock = { Moment(1, millis) },
          lockFiles = lockFiles,
      )

  @After
  fun close() {
    activity?.close()
    runBlocking { container.close() }
    Security.removeProvider("AndroidKeyStore")
  }

  protected fun lock(pin: Boolean = true, biometric: Boolean = false, hide: Boolean = false) =
      runBlocking {
        val record = if (pin) hasher.make(PIN) else null
        LockStore(app, Dispatchers.IO).write(LockRecord(record, biometric, hide, Tries()))
      }

  protected fun launch(intent: Intent? = null): ActivityController<MainActivity> {
    container.followTheFront(front.onStart { emit(Unit) })
    return Robolectric.buildActivity(MainActivity::class.java, intent).setup().also {
      activity = it
    }
  }

  protected fun shown(words: String) =
      compose.onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().isNotEmpty()

  protected fun waitFor(words: String) = compose.waitUntil(TIMEOUT_MILLIS) { shown(words) }

  protected fun tap(words: String) = compose.onNodeWithText(words).performScrollTo().performClick()

  protected fun tab(name: String) =
      compose.onNode(
          hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
      )

  protected fun unlock() {
    for (key in PIN.map(Char::toString) + "OK") tap(key)
    waitFor("Home")
  }

  protected fun leaveFor(seconds: Int) {
    checkNotNull(activity).pause().stop()
    millis += seconds * 1000L
    checkNotNull(activity).restart().start().resume()
    front.tryEmit(Unit)
    compose.waitForIdle()
  }

  protected fun wordsOf(node: SemanticsNode): List<Any> =
      listOfNotNull(
          node.config.getOrNull(SemanticsProperties.Text),
          node.config.getOrNull(SemanticsProperties.EditableText),
          node.config.getOrNull(SemanticsProperties.ContentDescription),
          node.config.getOrNull(SemanticsProperties.StateDescription),
          node.config.getOrNull(SemanticsProperties.PaneTitle),
      ) + node.children.flatMap(::wordsOf)

  /** Every word of every window, as it is drawn and as it is read aloud. */
  protected fun words(): String =
      compose
          .onAllNodes(isRoot(), useUnmergedTree = true)
          .fetchSemanticsNodes()
          .flatMap(::wordsOf)
          .joinToString(" ")

  /** The words of the activity's window at this moment, without waiting for anything. */
  protected fun wordsAsTheWindowHoldsThem(): String {
    val content = window().findViewById<ViewGroup>(android.R.id.content)
    val root = (content.getChildAt(0) as ViewGroup).getChildAt(0) as RootForTest
    return wordsOf(root.semanticsOwner.unmergedRootSemanticsNode).joinToString(" ")
  }

  protected fun assertNothingBehind(behind: List<String> = BEHIND) {
    val seen = words()
    assertEquals(seen, emptyList<String>(), behind.filter { it in seen })
  }

  protected fun window() = checkNotNull(activity).get()

  protected fun secure() =
      window().window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

  protected fun answer(registry: ActivityResultRegistry, code: Int, document: Uri) {
    registry.dispatchResult(code, Activity.RESULT_OK, Intent().setData(document))
    compose.waitForIdle()
  }

  /** What a picked place or folder would start is done off the main thread, so give it time. */
  protected fun settle() =
      repeat(10) {
        Thread.sleep(20)
        compose.waitForIdle()
      }

  protected fun openSettings() {
    waitFor("Home")
    tab("Settings").performClick()
    waitFor("App lock")
  }

  companion object {
    const val TIMEOUT_MILLIS = 10_000L
    const val PIN = "1234"
    const val LOCKED = "Enter your PIN"

    private val DAY = LocalDate.now()

    /** Made-up logs, with words that nothing else in the app has. */
    val LOGGED =
        History(
            sharkWeeks = listOf(SharkWeek(DAY, null)),
            logs = mapOf(DAY to DayLog(DAY, FlowLevel.LIGHT, listOf("zanzibar"), "heliotrope")),
        )

    /** Words of the screens behind the lock, and of the data. */
    val BEHIND = listOf("Home", "Log", "History", "Settings", "heliotrope", "zanzibar")
  }
}
