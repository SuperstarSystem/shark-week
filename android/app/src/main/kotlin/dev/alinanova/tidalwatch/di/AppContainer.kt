package dev.alinanova.tidalwatch.di

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.lifecycle.ProcessLifecycleOwner
import dev.alinanova.tidalwatch.backup.AutomaticBackups
import dev.alinanova.tidalwatch.backup.BackupFiles
import dev.alinanova.tidalwatch.backup.BackupPrefs
import dev.alinanova.tidalwatch.backup.Backups
import dev.alinanova.tidalwatch.backup.UserData
import dev.alinanova.tidalwatch.backup.bootCount
import dev.alinanova.tidalwatch.core.lock.BiometricGate
import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.PinHasher
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.tips.ModelChoices
import dev.alinanova.tidalwatch.core.tips.TipsState
import dev.alinanova.tidalwatch.data.DataStoreSettingsRepository
import dev.alinanova.tidalwatch.data.LogDatabase
import dev.alinanova.tidalwatch.data.RoomLogRepository
import dev.alinanova.tidalwatch.data.SetAside
import dev.alinanova.tidalwatch.data.settingsStore
import dev.alinanova.tidalwatch.keys.EncryptedApiKeyStore
import dev.alinanova.tidalwatch.keys.KeystorePinHasher
import dev.alinanova.tidalwatch.keys.KeystorePinKeys
import dev.alinanova.tidalwatch.keys.KeystoreSecretKeys
import dev.alinanova.tidalwatch.keys.SecretKeys
import dev.alinanova.tidalwatch.keys.androidBiometricGate
import dev.alinanova.tidalwatch.lock.AppLock
import dev.alinanova.tidalwatch.lock.LockParts
import dev.alinanova.tidalwatch.lock.LockStore
import dev.alinanova.tidalwatch.remind.ReminderSources
import dev.alinanova.tidalwatch.remind.Reminders
import dev.alinanova.tidalwatch.tips.AnthropicModelsClient
import dev.alinanova.tidalwatch.tips.AnthropicTipsClient
import dev.alinanova.tidalwatch.tips.ModelList
import dev.alinanova.tidalwatch.tips.ModelsClient
import dev.alinanova.tidalwatch.tips.Tips
import dev.alinanova.tidalwatch.tips.TipsClient
import dev.alinanova.tidalwatch.tips.TipsStore
import dev.alinanova.tidalwatch.tips.TipsStores
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.common.Failures
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.tellingUnread
import dev.alinanova.tidalwatch.words.answerLanguage
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Which start of the phone this is, and the time since: a changed clock moves neither. */
private fun phoneClock(context: Context): () -> Moment {
  val app = context.applicationContext
  return { Moment(bootCount(app), SystemClock.elapsedRealtime()) }
}

/** Empty, and there only while "Delete everything" runs. See [Deletion]. */
internal const val DELETION_MARKER_NAME = "delete-under-way"

/**
 * What the app is made of, each built once. Make one for each process: the settings file takes only
 * one store at a time. Building it touches no file; the database and the other files are opened
 * when they are first used, so that the app can start without waiting for the disk.
 *
 * Only tests give [secretKeys], [tipsClient], [reminderSources], [modelsClient], [pinHasher],
 * [biometricGate], [clock], [lockFiles] and [logsInstead]: they have no Android Keystore, no
 * fingerprint and no network, and they set the time.
 */
class AppContainer
internal constructor(
    context: Context,
    secretKeys: SecretKeys = KeystoreSecretKeys(),
    tipsClient: TipsClient = AnthropicTipsClient(),
    reminderSources: ReminderSources = ReminderSources(context),
    modelsClient: ModelsClient = AnthropicModelsClient(),
    pinHasher: PinHasher = KeystorePinHasher(KeystorePinKeys()),
    biometricGate: BiometricGate = androidBiometricGate(context),
    clock: () -> Moment = phoneClock(context),
    lockFiles: CoroutineDispatcher = Dispatchers.IO,
    logsInstead: LogRepository? = null,
) {
  internal val app: Context = context.applicationContext

  /** The stores, the saves and the requests work in this. It lasts as long as the process. */
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  /** What is done with a database that cannot be read, and what is remembered of it. */
  private val setAside = SetAside(app)
  private val databases = LogDatabase(app, setAside, scope)

  val logs: LogRepository = logsInstead ?: RoomLogRepository(databases)
  val settings: SettingsRepository = DataStoreSettingsRepository(settingsStore(context, scope))

  /** See [todayFlow]. */
  val today: Flow<LocalDate> =
      todayFlow(ZonedDateTime::now, ProcessLifecycleOwner.get().lifecycle.toFront())

  /** What went wrong and is still to be said. */
  val failures = Failures()

  val writes = Writes(scope, failures) { setAside.moves }

  /** The logs as the screens watch them: a read that fails is said, and does not end the app. */
  internal val screenLogs: LogRepository = logs.tellingUnread(failures, writes.done)

  /**
   * The settings as the screens watch them: a file that cannot be read shows the defaults, said
   * once, and does not end the app. Changes go to the store, which writes nothing over such a file.
   */
  internal val screenSettings: SettingsRepository = settings.tellingUnread(failures, writes.done)

  private val replacements = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

  /**
   * Emits after "Delete everything", and after a backup has taken the logs' place, for what a
   * screen holds of them that is not stored.
   */
  internal val replaced: Flow<Unit> = replacements
  val splashes = Splashes()

  /** The installed app's version name. */
  val versionName: String by lazy {
    app.packageManager
        .getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
        .versionName
        .orEmpty()
  }

  // Screens are given neither of these two, only what follows: they never read the key back.
  private val keys = EncryptedApiKeyStore(app, secretKeys, Dispatchers.IO)
  private val tipsStores =
      TipsStores(keys, keys, TipsStore(app, scope), logs, settings, app::answerLanguage)
  private val tips = Tips(tipsClient, tipsStores, today, writes, scope)
  private val models = ModelList(modelsClient, tipsStores, screenSettings, writes, scope)

  private val backupFiles = BackupFiles(app, Dispatchers.IO)
  private val userData = UserData(logs, settings, setAside::standsNow)

  internal val automaticBackups =
      AutomaticBackups(
          backupFiles,
          BackupPrefs(app, scope),
          userData,
          writes,
          today,
          scope,
          // A history that started over must not push out the backups of the one set aside.
          mayRun = { !setAside.standsNow() },
          unread = { failures.say(Failure.SETTINGS_READ) },
      )

  internal val backups =
      Backups(
          backupFiles,
          userData,
          tips,
          writes,
          today,
          automaticBackups,
          logsReplaced = {
            replacements.tryEmit(Unit)
            // The advice to load a backup has been followed.
            setAside.dismiss()
          },
      )

  /** True while Home says that the logs could not be opened and were set aside. */
  val logsSetAside: Flow<Boolean> = setAside.stands

  /** "OK" under that sentence. */
  fun dismissLogsSetAside() {
    writes.write { setAside.dismiss() }
  }

  /** Whether a key is saved. */
  val hasKey: Flow<Boolean> = keys.hasKey

  /** What the Tips card shows. */
  val tipsState: Flow<TipsState> = tips.state

  /** What the model chooser shows. */
  val modelChoices: Flow<ModelChoices> = models.choices

  /** The daily job, the check and what shows a notification. */
  val reminders = Reminders(app, logs, settings, writes, scope, reminderSources)

  /** Not a child of [scope]: it works on the main thread, which [close] may be holding. */
  private val lockScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

  /** The app lock. Screens are given only what it shows. */
  internal val appLock =
      AppLock(
          LockParts(LockStore(app, lockFiles), pinHasher, biometricGate, clock),
          lockScope,
          ::deleteEverything,
      )

  /** True while Home says that the logs came back from a backup without the lock. */
  val lockNotRestored: Flow<Boolean> = appLock.notRestored

  /** "OK" under that sentence. */
  val dismissLockNotRestored: () -> Unit = { writes.write { appLock.dismissNotRestored() } }

  private val deletion: Deletion =
      Deletion(
          writes,
          // A backup under way is stopped first: it is of what is about to go.
          listOf(
              { automaticBackups.cancel() },
              logs::deleteEverything,
              settings::reset,
              { models.abandon() },
              tips::delete,
          ),
          marker = { File(app.noBackupFilesDir, DELETION_MARKER_NAME) },
          // The lock goes only when nothing that it guards is left.
          last = appLock::remove,
      )

  /** True when a delete that was cut short could not be finished. */
  @Volatile private var deleteFailed = false

  private val opening =
      Opening(
          scope,
          finish = { deleteFailed = !deletion.finishCutShort() },
          show = { lockScope.launch { appLock.start(deleteFailed) } },
      ) {
        reminders.onOpened()
        // Today's tips are shown, so they are asked for only once the app is open.
        lockScope.launch { appLock.whenOpen(tips::onOpened) }
      }

  init {
    onDeleteEverything(automaticBackups::forget)
    onDeleteEverything(reminders::delete)
    onDeleteEverything { replacements.tryEmit(Unit) }
    // After the logs: deleting them may be what finds a damaged database and sets it aside.
    onDeleteEverything { setAside.removeAll() }
  }

  /** False until the app has come to the front and no screen has to wait any more. */
  val opened: StateFlow<Boolean> = opening.opened

  /** "Get tips" and "More tips". */
  fun getTips() = tips.get()

  /** "Save key", which also asks which models the key can use. */
  fun saveKey(text: String) {
    models.savingKey()
    tips.saveKey(text, models::keySaved)
  }

  /** "Remove key", which takes today's tips, tips on opening and the list of models with it. */
  fun removeKey() {
    tips.removeKey()
    models.removeKey()
  }

  /** The model chooser was opened: with a key saved, its list is asked for again. */
  val openModelChooser: () -> Unit = models::open

  /** Finishes, once for the process, a delete that the process died in. */
  suspend fun finishCutShortDelete() = opening.finishFirst()

  /** See [Opening]. The application calls this once; nothing happens until the app is in front. */
  internal fun followTheFront(
      toFront: Flow<Unit> = ProcessLifecycleOwner.get().lifecycle.toFront()
  ) {
    scope.launch { opening.follow(toFront.onEach { failures.cameBack() }) }
  }

  /**
   * Each time the whole app leaves the screen, the automatic backup is written if one is due, after
   * what has to happen first. The application calls this once.
   */
  internal fun followTheBack(toBack: Flow<Unit> = ProcessLifecycleOwner.get().lifecycle.toBack()) {
    scope.launch {
      toBack.collect {
        failures.wentAway()
        finishCutShortDelete()
        backups.automatic()
      }
    }
  }

  /**
   * Adds [step] to what "Delete everything" does, after the logs, the settings, the key and the
   * tips. Whatever else is kept on the phone is added here. A step that fails throws.
   */
  fun onDeleteEverything(step: suspend () -> Unit) = deletion.add(step)

  /** See [Deletion]. True when everything was deleted. */
  suspend fun deleteEverything(): Boolean = deletion.run()

  /**
   * Frees the files. The app never calls it, as the end of the process does that. It is for tests,
   * which outlive the app they start.
   */
  internal suspend fun close() {
    lockScope.cancel()
    scope.cancel()
    scope.coroutineContext.job.join()
    databases.close()
  }
}
