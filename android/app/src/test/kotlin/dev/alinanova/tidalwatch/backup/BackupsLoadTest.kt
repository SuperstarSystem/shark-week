package dev.alinanova.tidalwatch.backup

import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.tips.TIPS_FILE_NAME
import dev.alinanova.tidalwatch.tips.TODAY
import dev.alinanova.tidalwatch.tips.TipsBench
import dev.alinanova.tidalwatch.tips.bench
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun noted(date: LocalDate, note: String) = DayLog(date, null, emptyList(), note)

private val OLD_DAY = noted(TODAY.minusDays(9), "from the phone")
private val NEW_DAY = noted(TODAY.minusDays(3), "from the file")
private val FILE =
    BackupData(History(logs = mapOf(NEW_DAY.date to NEW_DAY)), Settings(headsUpDays = 6))
private val LOOKED = BackupLooked.Holds(FILE, emptyList(), null)

/** Logs whose replacement can be held, or made to fail before or after it is kept. */
private class TroubledLogs(private val inner: LogRepository) : LogRepository by inner {
  var failsBefore = false
  var failsAfter = false
  var unreadable = false
  var gate: CompletableDeferred<Unit>? = null

  override val history: Flow<History> = flow {
    if (unreadable) throw IOException("made up")
    emit(inner.history.first())
  }

  override suspend fun read(): History = history.first()

  override suspend fun replaceAll(history: History) {
    gate?.await()
    if (failsBefore) throw IOException("made up")
    inner.replaceAll(history)
    if (failsAfter) throw IOException("made up")
  }
}

private class TroubledSettings(private val inner: SettingsRepository) :
    SettingsRepository by inner {
  var fails = false
  var onUpdate: () -> Unit = {}

  override suspend fun update(change: (Settings) -> Settings) {
    onUpdate()
    if (fails) throw IOException("made up")
    inner.update(change)
  }
}

/** The order of a load, and what is left when a part of it fails. */
@RunWith(RobolectricTestRunner::class)
class BackupsLoadTest {
  private class Phone(val bench: TipsBench) {
    val logs = TroubledLogs(bench.logs)
    val settings = TroubledSettings(bench.settings)
    private val files = BackupFiles(bench.context, Dispatchers.Unconfined)
    private val data = UserData(logs, settings)
    private val automatic =
        AutomaticBackups(
            files,
            BackupPrefs(bench.context, bench.scope),
            data,
            bench.writes,
            bench.day,
            bench.scope,
        )
    /** How often the load has said that the logs were replaced. */
    var replaced = 0

    val backups =
        Backups(
            files,
            data,
            bench.tips,
            bench.writes,
            bench.day,
            automatic,
            Dispatchers.Unconfined,
            logsReplaced = { replaced++ },
        )

    suspend fun load() = backups.load(LOOKED)

    suspend fun history() = bench.logs.history.first()

    suspend fun headsUpDays() = bench.settings.settings.first().headsUpDays
  }

  private fun phone(block: suspend Phone.(TestScope) -> Unit) {
    runTest {
      val bench = TipsBench(this)
      try {
        bench.logs.saveDay(OLD_DAY)
        Phone(bench).block(this)
      } finally {
        bench.close()
      }
    }
  }

  @Test
  fun `a save queued before a load does not land after it`() = phone {
    bench.writes.write {
      delay(1.seconds)
      bench.logs.saveDay(noted(TODAY, "typed just before"))
    }

    assertEquals(BackupLoaded.EVERYTHING, load())

    assertEquals(FILE.history, history())
  }

  @Test
  fun `a load goes on when what asked for it is gone`() = phone { test ->
    logs.gate = CompletableDeferred()
    val asking = test.launch { load() }
    bench.settle()
    asking.cancel()

    logs.gate!!.complete(Unit)
    bench.settle()

    assertEquals(FILE.history, history())
    assertEquals(6, headsUpDays())
  }

  @Test
  fun `when the settings cannot be loaded, the logs still are`() = phone {
    settings.fails = true

    assertEquals(BackupLoaded.SETTINGS_NOT_LOADED, load())

    assertEquals(FILE.history, history())
    assertEquals(Settings().headsUpDays, headsUpDays())
  }

  @Test
  fun `when the logs cannot be replaced, nothing changes`() = phone {
    bench.store.keep(TODAY, "Rest a little.")
    logs.failsBefore = true

    assertEquals(BackupLoaded.NOTHING_CHANGED, load())

    assertEquals(setOf(OLD_DAY.date), history().logs.keys)
    assertEquals(Settings().headsUpDays, headsUpDays())
    assertEquals("Rest a little.", bench.state().tips)
    assertEquals(0, replaced)
  }

  @Test
  fun `a replacement that fails after it was kept counts as loaded`() = phone {
    logs.failsAfter = true

    assertEquals(BackupLoaded.EVERYTHING, load())

    assertEquals(6, headsUpDays())
  }

  @Test
  fun `logs that cannot be read are not saved`() = phone {
    val provider = FakeDocumentsProvider.install()
    val document = provider.put("backup.json", "what was there")
    logs.unreadable = true

    assertFalse(backups.save(document))

    assertEquals("what was there", provider.textOf(document))
  }

  @Test
  fun `a request under way when a load starts stores nothing`() = phone {
    bench.withKey()
    bench.get()

    load()
    bench.reply("About the old logs.")

    assertEquals("", bench.kept().tips)
    assertEquals("", bench.state().tips)
    assertFalse(bench.state().busy)
  }

  @Test
  fun `a tap during a load asks about the loaded logs`() = phone { test ->
    bench.withKey()
    bench.settings.update { it.copy(includeNotes = true) }
    // The file's settings leave notes out; keep them in, to tell the two histories apart.
    val looked =
        BackupLooked.Holds(FILE.copy(settings = Settings(includeNotes = true)), emptyList(), null)
    logs.gate = CompletableDeferred()
    val loading = test.async { backups.load(looked) }
    bench.settle()

    bench.get()
    logs.gate!!.complete(Unit)
    bench.settle()

    loading.await()
    val sent = bench.client.asked.single().text
    assertTrue(sent, NEW_DAY.note in sent)
    assertFalse(sent, OLD_DAY.note in sent)
  }

  /** A folder where the tips file is written first, so that writing it fails. */
  private fun TipsBench.blockTipsFile(): File =
      File(context.noBackupFilesDir, "$TIPS_FILE_NAME.tmp").apply { check(mkdirs()) }

  @Test
  fun `tips that could not be removed are tried again after the settings`() = phone {
    bench.store.keep(TODAY, "Rest a little.")
    val block = bench.blockTipsFile()
    settings.onUpdate = { block.delete() }

    assertEquals(BackupLoaded.EVERYTHING, load())

    val file = File(bench.context.noBackupFilesDir, TIPS_FILE_NAME)
    assertFalse(file.readText().contains("Rest a little."))
  }

  @Test
  fun `tips that cannot be removed are not shown, and the settings are loaded`() = phone {
    bench.withKey()
    bench.store.keep(TODAY, "Rest a little.")
    bench.blockTipsFile()

    assertEquals(BackupLoaded.EVERYTHING, load())

    assertEquals(6, headsUpDays())
    assertEquals("", bench.state().tips)
    // Nor are they sent back as tips already given.
    bench.get()
    assertFalse("Rest a little." in bench.client.asked.single().text)
  }
}
