package dev.alinanova.tidalwatch

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alinanova.tidalwatch.core.backup.backupFileName
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.core.lock.WindowSettings
import dev.alinanova.tidalwatch.di.appLockFactory
import dev.alinanova.tidalwatch.di.backupFactory
import dev.alinanova.tidalwatch.di.historyFactory
import dev.alinanova.tidalwatch.di.homeFactory
import dev.alinanova.tidalwatch.di.logFactory
import dev.alinanova.tidalwatch.di.remindersFactory
import dev.alinanova.tidalwatch.di.settingsFactory
import dev.alinanova.tidalwatch.di.shellFactory
import dev.alinanova.tidalwatch.di.tipsCardFactory
import dev.alinanova.tidalwatch.di.tipsSettingsFactory
import dev.alinanova.tidalwatch.lock.FileAnswer
import dev.alinanova.tidalwatch.lock.HeldForUnlock
import dev.alinanova.tidalwatch.lock.Phase
import dev.alinanova.tidalwatch.ui.common.calendarLocale
import dev.alinanova.tidalwatch.ui.common.firstDayOfWeek
import dev.alinanova.tidalwatch.ui.history.HistoryEvent
import dev.alinanova.tidalwatch.ui.history.HistoryScreen
import dev.alinanova.tidalwatch.ui.history.HistoryViewModel
import dev.alinanova.tidalwatch.ui.home.HomeEvent
import dev.alinanova.tidalwatch.ui.home.HomeScreen
import dev.alinanova.tidalwatch.ui.home.HomeViewModel
import dev.alinanova.tidalwatch.ui.home.TipsCard
import dev.alinanova.tidalwatch.ui.home.TipsCardState
import dev.alinanova.tidalwatch.ui.home.TipsCardViewModel
import dev.alinanova.tidalwatch.ui.log.LogScreen
import dev.alinanova.tidalwatch.ui.log.LogViewModel
import dev.alinanova.tidalwatch.ui.settings.AppLockCard
import dev.alinanova.tidalwatch.ui.settings.AppLockViewModel
import dev.alinanova.tidalwatch.ui.settings.BackupCard
import dev.alinanova.tidalwatch.ui.settings.BackupState
import dev.alinanova.tidalwatch.ui.settings.BackupViewModel
import dev.alinanova.tidalwatch.ui.settings.RemindersCard
import dev.alinanova.tidalwatch.ui.settings.RemindersState
import dev.alinanova.tidalwatch.ui.settings.RemindersViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsScreen
import dev.alinanova.tidalwatch.ui.settings.SettingsSlot
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsCard
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsState
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsViewModel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.LogsUnread
import dev.alinanova.tidalwatch.ui.shell.ShellNotice
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.words.InTheWordsDirection
import java.time.LocalDate

class MainActivity : ComponentActivity() {
  private val shellModel: ShellViewModel by viewModels {
    // In braces, so that Log's view model is made when it is first needed.
    (application as TidalWatchApp).container.shellFactory(showLogDay = { logModel.show(it) })
  }
  private val logModel: LogViewModel by viewModels {
    (application as TidalWatchApp).container.logFactory()
  }
  private val homeModel: HomeViewModel by viewModels {
    (application as TidalWatchApp).container.homeFactory()
  }
  private val historyModel: HistoryViewModel by viewModels {
    (application as TidalWatchApp).container.historyFactory()
  }
  private val settingsModel: SettingsViewModel by viewModels {
    (application as TidalWatchApp).container.settingsFactory()
  }
  private val tipsCardModel: TipsCardViewModel by viewModels {
    (application as TidalWatchApp).container.tipsCardFactory()
  }
  private val tipsSettingsModel: TipsSettingsViewModel by viewModels {
    (application as TidalWatchApp).container.tipsSettingsFactory()
  }

  private val remindersModel: RemindersViewModel by viewModels {
    (application as TidalWatchApp).container.remindersFactory()
  }

  private val backupModel: BackupViewModel by viewModels {
    (application as TidalWatchApp).container.backupFactory()
  }

  private val appLockModel: AppLockViewModel by viewModels {
    (application as TidalWatchApp).container.appLockFactory()
  }

  private val held: HeldForUnlock by viewModels()

  private val appLock
    get() = (application as TidalWatchApp).container.appLock

  /** Whether the recent apps view may have a picture. Android has no getter; tests read this. */
  internal var recentsPicture = true
    private set

  // Android's file screens are registered here and not in a composable: what is on screen can be
  // replaced while one is open, and an answer to a launcher that is gone is lost. An answer is held
  // until the app is open, and only then used.
  private val createBackup =
      registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        held.hold(FileAnswer.SAVE_TO, it, appLock.startedOver)
      }
  private val openBackup =
      registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        held.hold(FileAnswer.LOAD_FROM, it, appLock.startedOver)
      }
  private val openBackupFolder =
      registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        held.hold(FileAnswer.FOLDER, it, appLock.startedOver)
      }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    // A tap acts once: not again after a rotation, nor when the app is reopened from recents,
    // which hands the old intent over once more.
    val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    if (savedInstanceState == null && !fromRecents) openLogIfAsked(intent)
    apply(appLock.window.value)
    setContent {
      // A delete that was cut short is finished before anything is read, so that nothing deleted is
      // shown, not even for a moment. Then the lock is read.
      val opened by (application as TidalWatchApp).container.opened.collectAsStateWithLifecycle()
      // Read here and not only in the effect, so that a change draws this anew.
      val wanted = appLock.window.collectAsStateWithLifecycle().value
      SideEffect { apply(wanted) }
      // Around the lock screen too. Sheets, dialogs and menus take it into their own windows.
      InTheWordsDirection {
        BehindTheLock(opened, appLock) {
          TakeHeld(held, appLock, shellModel.shell, backupModel, settingsModel)
          App()
        }
      }
    }
  }

  override fun onStart() {
    // Decided at once, and before anything hears that the app is in front again. When it locks,
    // what was on screen is thrown away here and now, sheets and their windows with it, so that not
    // one frame of it is drawn. So too when it is locked already: another instance of this
    // activity may have locked it, and this one still holds the open app's screens.
    if (appLock.cameBack() || appLock.phase.value == Phase.LOCKED) composeAnew()
    apply(appLock.window.value)
    super.onStart()
  }

  override fun onStop() {
    // A turned phone has not left the screen.
    if (!isChangingConfigurations) appLock.wentAway()
    super.onStop()
  }

  /** A tap on a notification while the app is there. */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    openLogIfAsked(intent)
  }

  // Any app can send an intent here, so nothing but this one flag is read from it. Log opens once
  // the app is open: after unlocking, when it is locked.
  private fun openLogIfAsked(intent: Intent) {
    if (intent.getBooleanExtra(EXTRA_OPEN_LOG, false)) held.openLog(LocalDate.now())
  }

  private fun apply(settings: WindowSettings) {
    if (settings.secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    recentsPicture = settings.recentsPicture
    setRecentsScreenshotEnabled(settings.recentsPicture)
  }

  @Composable
  private fun App() {
    val splashes = (application as TidalWatchApp).container.splashes
    val failures = (application as TidalWatchApp).container.failures
    val look by shellModel.look.collectAsStateWithLifecycle()
    // Every screen's state, so that no tab is ever shown empty, or as it last was.
    val home = homeModel.state.collectAsStateWithLifecycle()
    val log = logModel.state.collectAsStateWithLifecycle()
    val history = historyModel.state.collectAsStateWithLifecycle()
    // The weeks of History's grid start as the phone's region and preferences have them.
    val weekStart = firstDayOfWeek(calendarLocale())
    SideEffect { historyModel.weekStartsOn(weekStart) }
    val settings = settingsModel.state.collectAsStateWithLifecycle()
    val tipsCard = tipsCardModel.state.collectAsStateWithLifecycle()
    val tipsSettings = tipsSettingsModel.state.collectAsStateWithLifecycle()
    val reminders = remindersModel.state.collectAsStateWithLifecycle()
    val backup = backupModel.state.collectAsStateWithLifecycle()
    val lockCard = appLockModel.state.collectAsStateWithLifecycle()
    // While the logs cannot be read their screens have nothing to show, and the tabs are shown all
    // the same, so that Settings can be reached: "Load a backup" and "Delete everything" mend it.
    val unread by failures.unread.collectAsStateWithLifecycle(false)
    val ready by remember {
      derivedStateOf {
        listOf(settings, tipsCard, tipsSettings, reminders).all { it.value != null } &&
            (unread || listOf(home, log, history).all { it.value != null })
      }
    }
    val tab by shellModel.shell.tab.collectAsStateWithLifecycle()
    val splashCount by splashes.count.collectAsStateWithLifecycle()
    val failure by failures.waiting.collectAsStateWithLifecycle()
    AppShell(
        look.takeIf { ready },
        tab,
        shellModel.shell::select,
        splashCount,
        notice = ShellNotice(failure, failures::said),
    ) { shown ->
      when (shown) {
        Tab.HOME ->
            home.value?.let { HomeScreen(it, ::onHomeEvent, tips = { HomeTips(tipsCard.value) }) }
                ?: LogsUnread(unread)
        Tab.LOG ->
            log.value?.let { LogScreen(it, logModel::onEvent, logModel::noteOnScreen) }
                ?: LogsUnread(unread)
        Tab.HISTORY ->
            history.value?.let { HistoryScreen(it, ::onHistoryEvent) } ?: LogsUnread(unread)
        Tab.SETTINGS ->
            settings.value?.let {
              SettingsScreen(
                  it,
                  settingsModel::onEvent,
                  slots =
                      settingsSlots(
                          reminders.value,
                          tipsSettings.value,
                          lockCard.value,
                          backup.value,
                      ),
              )
            }
      }
    }
  }

  @Composable
  private fun HomeTips(state: TipsCardState?) {
    state?.let { TipsCard(it, tipsCardModel::onGet, tipsCardModel::onIncludeNotes) }
  }

  /** What the later parts of the app add to Settings. */
  private fun settingsSlots(
      reminders: RemindersState?,
      tips: TipsSettingsState?,
      lockCard: LockCardState,
      backup: BackupState,
  ): Map<SettingsSlot, @Composable () -> Unit> =
      mapOf(
          SettingsSlot.HEADS_UP to
              {
                reminders?.let { RemindersCard(it, remindersModel::onEvent) }
              },
          SettingsSlot.TIPS to
              {
                tips?.let {
                  TipsSettingsCard(it, tipsSettingsModel::saveKey, tipsSettingsModel::onEvent)
                }
              },
          SettingsSlot.APP_LOCK to { AppLockCard(lockCard, appLockModel::onEvent) },
          SettingsSlot.YOUR_DATA to
              {
                BackupCard(
                    backup,
                    ::saveBackup,
                    ::loadBackup,
                    ::chooseBackupFolder,
                    backupModel::onEvent,
                )
              },
      )

  private fun saveBackup() {
    appLock.fileScreens.opened()
    try {
      createBackup.launch(backupFileName(LocalDate.now()))
    } catch (expected: ActivityNotFoundException) {
      backupModel.saveFailed()
    }
  }

  private fun loadBackup() {
    try {
      // Any file too: a browser's download may carry another type than a backup has.
      openBackup.launch(arrayOf("application/json", "*/*"))
    } catch (expected: ActivityNotFoundException) {
      backupModel.openFailed()
    }
  }

  private fun chooseBackupFolder() {
    appLock.fileScreens.opened()
    try {
      openBackupFolder.launch(null)
    } catch (expected: ActivityNotFoundException) {
      backupModel.chooseFolderFailed()
    }
  }

  private fun onHomeEvent(event: HomeEvent) {
    // Opening Log is the shell's to do.
    if (event is HomeEvent.LogTapped) shellModel.shell.openLog(event.day)
    else homeModel.onEvent(event)
  }

  private fun onHistoryEvent(event: HistoryEvent) {
    if (event is HistoryEvent.DayTapped) shellModel.shell.openLog(event.day)
    else historyModel.onEvent(event)
  }

  companion object {
    private const val ACTION_OPEN_LOG = "dev.alinanova.tidalwatch.action.OPEN_LOG"
    private const val EXTRA_OPEN_LOG = "dev.alinanova.tidalwatch.extra.OPEN_LOG"

    /** The launcher's own intent: the app comes forward as it is, or starts on Home. */
    fun comeForwardIntent(context: Context): Intent =
        Intent.makeMainActivity(ComponentName(context, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Opens Log on the day it is when this arrives. It has an action of its own, as Android does
     * not tell two intents apart by their extras.
     */
    fun openLogIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_LOG)
            .putExtra(EXTRA_OPEN_LOG, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
  }
}
