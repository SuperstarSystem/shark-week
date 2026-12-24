package dev.alinanova.tidalwatch.di

import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.backup.FakeDocumentsProvider
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.data.DATABASE_NAME
import dev.alinanova.tidalwatch.data.LONG_HISTORY
import dev.alinanova.tidalwatch.data.SET_ASIDE_COMING
import dev.alinanova.tidalwatch.data.SET_ASIDE_FOLDER
import dev.alinanova.tidalwatch.data.SET_ASIDE_NOTE
import dev.alinanova.tidalwatch.data.SET_ASIDE_UNDER_WAY
import dev.alinanova.tidalwatch.data.inNoBackup
import dev.alinanova.tidalwatch.data.setAsideFiles
import dev.alinanova.tidalwatch.data.writeDatabaseWithADamagedPage
import dev.alinanova.tidalwatch.data.writeRubbishDatabase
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

private val LOGGED = History(sharkWeeks = listOf(SharkWeek(LocalDate.of(2024, 2, 12), null)))

/** A damaged database in the app as it is wired: the sentence, delete, load and backups. */
@RunWith(RobolectricTestRunner::class)
class DamagedDatabaseInAppTest {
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

  private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(60.seconds) { block() } }

  private suspend fun history() = container.logs.history.first()

  private suspend fun said() = container.logsSetAside.first()

  private suspend fun until(condition: suspend () -> Boolean) =
      withTimeout(10.seconds) { while (!condition()) delay(10.milliseconds) }

  private fun autoFiles() = provider.names.filter { it.startsWith("tidal-watch-auto-") }

  @Test
  fun `the sentence is heard of when the damage is found after the screen asked`() = test {
    writeDatabaseWithADamagedPage()
    var seen: Boolean? = null
    val watching =
        CoroutineScope(Dispatchers.Default).launch {
          container.logsSetAside.collect { seen = it }
        }
    until { seen == false }

    history()

    until { seen == true }
    watching.cancel()
  }

  @Test
  fun `a save that meets the damage is not told as a full disk`() = test {
    writeDatabaseWithADamagedPage()

    // Day by day until one of them meets the damaged pages.
    container.writes
        .write { LONG_HISTORY.logs.keys.forEach { day -> container.logs.updateDay(day) { it } } }
        .join()

    assertTrue(said())
    assertNull(container.failures.waiting.value)
  }

  @Test
  fun `OK takes the sentence away for good`() = test {
    writeRubbishDatabase()
    history()
    assertTrue(said())

    container.dismissLogsSetAside()

    until { !said() }
    assertFalse(inNoBackup(SET_ASIDE_NOTE).exists())
  }

  @Test
  fun `loading a backup works beside a set-aside database, and answers the sentence`() = test {
    writeRubbishDatabase()
    history()

    val loaded =
        container.loadBackup(BackupLooked.Holds(BackupData(LOGGED, Settings()), emptyList(), null))

    assertEquals(BackupLoaded.EVERYTHING, loaded)
    assertEquals(LOGGED, history())
    assertFalse(said())
    assertEquals(listOf(DATABASE_NAME), setAsideFiles())
  }

  @Test
  fun `loading works when the load is what finds the damage`() = test {
    writeDatabaseWithADamagedPage()

    val loaded =
        container.loadBackup(BackupLooked.Holds(BackupData(LOGGED, Settings()), emptyList(), null))

    assertEquals(BackupLoaded.EVERYTHING, loaded)
    assertEquals(LOGGED, history())
    assertFalse(said())
  }

  @Test
  fun `a backup by hand is not saved when its own read finds the damage`() = test {
    writeDatabaseWithADamagedPage()
    val replaced = provider.put("mine.json", "kept")
    val made = provider.put("new.json")

    assertFalse(container.saveBackup(replaced))

    assertTrue(said())
    assertEquals("kept", provider.textOf(replaced))
    // Asked for again, now that the user can know: it saves what is there.
    assertTrue(container.saveBackup(made))
    assertTrue(provider.exists(made))
  }

  @Test
  fun `the file made for a backup that is not saved does not stay`() = test {
    writeDatabaseWithADamagedPage()
    val made = provider.put("new.json")

    assertFalse(container.saveBackup(made))

    assertFalse(provider.exists(made))
  }

  @Test
  fun `no automatic backup is written when its own read finds the damage`() = test {
    check(container.automaticBackups.choose(provider.tree))
    writeDatabaseWithADamagedPage()

    container.backups.automatic().join()

    assertTrue(said())
    assertEquals(emptyList<String>(), autoFiles())

    // Nothing while the sentence stands, though there is something new to write.
    container.logs.addStart(LOGGED.sharkWeeks.single().start)
    container.backups.automatic().join()
    assertEquals(emptyList<String>(), autoFiles())

    container.dismissLogsSetAside()
    until { !said() }
    container.backups.automatic().join()
    assertEquals(1, autoFiles().size)
  }

  @Test
  fun `Delete everything removes the set-aside database and the sentence`() = test {
    writeRubbishDatabase()
    history()

    assertTrue(container.deleteEverything())

    assertFalse(said())
    assertFalse(inNoBackup(SET_ASIDE_FOLDER).exists())
    assertEquals(History(), history())
  }

  @Test
  fun `Delete everything works on a database not yet found damaged`() = test {
    writeDatabaseWithADamagedPage()

    assertTrue(container.deleteEverything())

    assertFalse(said())
    assertFalse(inNoBackup(SET_ASIDE_FOLDER).exists())
    assertEquals(History(), history())
  }

  @Test
  fun `Delete everything ends behind a read of a database that cannot be moved`() = test {
    writeRubbishDatabase()
    // A file where the folder for the moved files goes, so that they cannot be moved. The mark
    // keeps it from being cleared away.
    inNoBackup(SET_ASIDE_UNDER_WAY).createNewFile()
    inNoBackup(SET_ASIDE_COMING).writeText("in the way")
    val made = provider.put("new.json")
    // Done before, so that the save takes its place in the queue at once.
    container.finishCutShortDelete()
    coroutineScope {
      // Reads the logs in the queue of saves, ahead of the delete.
      val saving = async(start = CoroutineStart.UNDISPATCHED) { container.saveBackup(made) }

      withTimeout(10.seconds) { container.deleteEverything() }

      assertFalse(saving.await())
    }
  }

  @Test
  fun `a delete finished after the process died removes them too`() = test {
    inNoBackup(SET_ASIDE_FOLDER).mkdirs()
    File(inNoBackup(SET_ASIDE_FOLDER), DATABASE_NAME).writeText("made up")
    inNoBackup(SET_ASIDE_NOTE).createNewFile()
    File(app.noBackupFilesDir, DELETION_MARKER_NAME).createNewFile()

    container.finishCutShortDelete()

    assertFalse(said())
    assertFalse(inNoBackup(SET_ASIDE_FOLDER).exists())
  }
}
