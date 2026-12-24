package dev.alinanova.tidalwatch

import android.os.Looper
import dev.alinanova.tidalwatch.backup.BACKUP_PREFS_FILE_NAME
import dev.alinanova.tidalwatch.backup.FakeDocumentsProvider
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.data.DATABASE_NAME
import dev.alinanova.tidalwatch.data.RUBBISH
import dev.alinanova.tidalwatch.data.SET_ASIDE_FOLDER
import dev.alinanova.tidalwatch.data.SET_ASIDE_NOTE
import dev.alinanova.tidalwatch.data.databaseFile
import dev.alinanova.tidalwatch.data.writeRubbishDatabase
import dev.alinanova.tidalwatch.di.AppContainer
import dev.alinanova.tidalwatch.di.DELETION_MARKER_NAME
import dev.alinanova.tidalwatch.di.EmptyAndroidKeyStore
import dev.alinanova.tidalwatch.keys.KEY_FILE_NAME
import dev.alinanova.tidalwatch.keys.SoftwareSecretKeys
import dev.alinanova.tidalwatch.lock.FakeBiometricGate
import dev.alinanova.tidalwatch.lock.FakePinHasher
import dev.alinanova.tidalwatch.lock.LOCK_FILE_NAME
import dev.alinanova.tidalwatch.lock.LOCK_MARK_FILE_NAME
import dev.alinanova.tidalwatch.lock.LOCK_NOTE_FILE_NAME
import dev.alinanova.tidalwatch.lock.LockRecord
import dev.alinanova.tidalwatch.lock.LockStore
import dev.alinanova.tidalwatch.remind.TestWorkManager
import dev.alinanova.tidalwatch.tips.HandClient
import dev.alinanova.tidalwatch.tips.HandModelsClient
import dev.alinanova.tidalwatch.tips.MARKER_KEY
import dev.alinanova.tidalwatch.tips.TIPS_FILE_NAME
import dev.alinanova.tidalwatch.tips.TipsAnswer
import java.io.File
import java.security.Security
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * What belongs to this phone alone is in the no-backup folder, which neither the backup to the
 * cloud nor the transfer to a new phone ever takes.
 */
@RunWith(RobolectricTestRunner::class)
class PhoneBoundFilesTest {
  @get:Rule val work = TestWorkManager()

  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val client = HandClient()
  private val container =
      AppContainer(
          app,
          SoftwareSecretKeys(),
          client,
          modelsClient = HandModelsClient(),
          pinHasher = FakePinHasher(),
          biometricGate = FakeBiometricGate(),
      )

  @Before
  fun start() {
    Security.addProvider(EmptyAndroidKeyStore())
  }

  @After
  fun close() = runBlocking {
    container.close()
    app.container.close()
    Security.removeProvider("AndroidKeyStore")
  }

  private suspend fun until(condition: suspend () -> Boolean) =
      withTimeout(10.seconds) {
        while (!condition()) {
          // The lock works on the main thread, which this test holds.
          shadowOf(Looper.getMainLooper()).idle()
          delay(10.milliseconds)
        }
      }

  private fun phoneBound() = app.noBackupFilesDir.list().orEmpty().toSet()

  /** The names of every file of the app's that a backup would take. */
  private fun backedUp(): List<String> =
      File(app.applicationInfo.dataDir)
          .walk()
          .onEnter { it != app.noBackupFilesDir && it != app.cacheDir }
          .filter { it.isFile }
          .map { it.name }
          .toList()

  @Test
  fun `a database that was set aside, and the note of it, are kept out of backups`() = runBlocking {
    writeRubbishDatabase()

    container.logs.history.first()

    assertTrue("${phoneBound()}", phoneBound().containsAll(setOf(SET_ASIDE_FOLDER, SET_ASIDE_NOTE)))
    assertTrue(SET_ASIDE_NOTE !in backedUp())
    // The one database a backup takes is the fresh one.
    val taken = File(app.applicationInfo.dataDir).walk().onEnter { it != app.noBackupFilesDir }
    assertEquals(1, taken.count { it.name == DATABASE_NAME })
    assertTrue(!databaseFile().readBytes().contentEquals(RUBBISH))
  }

  @Test
  fun `the choice of the backup folder is kept out of backups`() = runBlocking {
    val provider = FakeDocumentsProvider.install()

    assertTrue(container.automaticBackups.choose(provider.tree))

    assertTrue("${phoneBound()}", BACKUP_PREFS_FILE_NAME in phoneBound())
    assertTrue(BACKUP_PREFS_FILE_NAME !in backedUp())
  }

  @Test
  fun `the lock is kept out of backups`() = runBlocking {
    val store = LockStore(app, Dispatchers.IO)

    store.write(LockRecord(pin = null, biometric = false, hide = true, tries = Tries()))

    assertTrue("${phoneBound()}", LOCK_FILE_NAME in phoneBound())
    assertTrue(LOCK_FILE_NAME !in backedUp())
  }

  @Test
  fun `the mark of a lock is backed up, and the sentence that it did not come back is not`() =
      runBlocking {
        val store = LockStore(app, Dispatchers.IO)

        store.mark()
        store.noteNotRestored()

        assertTrue(LOCK_MARK_FILE_NAME in backedUp())
        assertTrue("${phoneBound()}", LOCK_NOTE_FILE_NAME in phoneBound())
        assertTrue(LOCK_NOTE_FILE_NAME !in backedUp())
      }

  @Test
  fun `the key, the tips and the mark of a delete are kept out of backups`() = runBlocking {
    container.settings.update { it.copy(tipsOnOpen = true) }
    container.saveKey(MARKER_KEY)
    until { container.hasKey.first() }
    container.followTheFront(flowOf(Unit))
    until { client.asked.size == 1 }
    client.asked.single().answer.complete(TipsAnswer.Tips("Rest a little."))
    until { container.tipsState.first().run { tips.isNotEmpty() && !busy } }

    val kept = setOf(KEY_FILE_NAME, TIPS_FILE_NAME)
    assertTrue("${phoneBound()}", phoneBound().containsAll(kept))
    assertEquals(emptyList<String>(), backedUp().filter { it in kept })

    // The mark is there only while a delete runs.
    var during = emptySet<String>()
    var taken = emptyList<String>()
    container.onDeleteEverything {
      during = phoneBound()
      taken = backedUp()
    }
    assertTrue(container.deleteEverything())

    assertTrue("$during", DELETION_MARKER_NAME in during)
    assertTrue("$taken", DELETION_MARKER_NAME !in taken)
  }
}
