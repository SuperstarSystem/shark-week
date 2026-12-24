package dev.alinanova.tidalwatch.backup

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.di.DELETION_MARKER_NAME
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.di.loadBackup
import dev.alinanova.tidalwatch.di.lookAtBackup
import dev.alinanova.tidalwatch.di.saveBackup
import dev.alinanova.tidalwatch.di.toBack
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import java.io.File
import java.security.Security
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val LOGGED = History(sharkWeeks = listOf(SharkWeek(LocalDate.of(2024, 2, 12), null)))

/** Automatic backups as the app wires them: leaving the screen, a load and "Delete everything". */
@RunWith(RobolectricTestRunner::class)
class AutomaticInAppTest {
  @get:Rule val work = TestWorkManager()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val container =
      AppContainer(
          app,
          SoftwareSecretKeys(),
          HandClient(),
          modelsClient = HandModelsClient(),
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
      )
  private val provider = FakeDocumentsProvider.install()
  private val automatic = container.automaticBackups

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
    runBlocking {
      container.logs.replaceAll(LOGGED)
      check(automatic.choose(provider.tree))
    }
  }

  @After
  fun close() = runBlocking {
    container.close()
    app.container.close()
    Security.removeProvider("AndroidKeyStore")
  }

  private suspend fun until(condition: suspend () -> Boolean) =
      withTimeout(10.seconds) { while (!condition()) delay(10.milliseconds) }

  private fun autoFiles() = provider.names.filter { it.startsWith("tidal-watch-auto-") }

  private suspend fun card() = automatic.card.first()

  private fun permissions() = app.contentResolver.persistedUriPermissions.size

  @Test
  fun `leaving the screen writes the backup`() = runBlocking {
    container.followTheBack(flowOf(Unit))

    until { (card() as BackupCardState.On).lastOn != null }
    assertEquals(1, autoFiles().size)
  }

  @Test
  fun `only going from on the screen to off it counts as leaving`() = runBlocking {
    val owner =
        object : LifecycleOwner {
          override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
    var left = 0
    val watching =
        launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
          owner.lifecycle.toBack().collect { left++ }
        }

    owner.lifecycle.currentState = Lifecycle.State.CREATED
    assertEquals(0, left)
    owner.lifecycle.currentState = Lifecycle.State.RESUMED
    assertEquals(0, left)
    owner.lifecycle.currentState = Lifecycle.State.CREATED
    assertEquals(1, left)
    watching.cancel()
  }

  @Test
  fun `a load stops a write under way, without waiting for the provider`() = runBlocking {
    val saved = provider.put("by hand.json")
    check(container.saveBackup(saved))
    val looked = container.lookAtBackup(saved) as BackupLooked.Holds
    val latch = Latch()
    provider.onWrite = latch::hold
    val job = container.backups.automatic()
    latch.awaitReached()

    withTimeout(5.seconds) { container.loadBackup(looked) }
    latch.release()
    job.join()

    assertEquals(emptyList<String>(), autoFiles())
    assertEquals(BackupCardState.On("Backups", null), card())
  }

  @Test
  fun `Delete everything stops a write under way, then forgets the folder`() = runBlocking {
    val latch = Latch()
    provider.onWrite = latch::hold
    val job = container.backups.automatic()
    latch.awaitReached()

    val deleted = async(Dispatchers.IO) { container.deleteEverything() }
    until { job.isCancelled }
    latch.release()

    assertEquals(true, deleted.await())
    assertEquals(emptyList<String>(), autoFiles())
    assertEquals(BackupCardState.Off, card())
    assertEquals(0, permissions())
  }

  @Test
  fun `Delete everything keeps the backup files`() = runBlocking {
    container.backups.automatic().join()

    assertEquals(true, container.deleteEverything())

    assertEquals(1, autoFiles().size)
    assertEquals(BackupCardState.Off, card())
    assertEquals(0, permissions())
  }

  @Test
  fun `a delete finished after the process died forgets the folder too`() = runBlocking {
    File(app.noBackupFilesDir, DELETION_MARKER_NAME).createNewFile()

    container.finishCutShortDelete()

    assertEquals(BackupCardState.Off, card())
    assertEquals(0, permissions())
  }
}
