package dev.alinanova.tidalwatch.words

import android.app.Notification
import android.app.NotificationManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.lists.DEFAULT_SYMPTOMS
import dev.alinanova.tidalwatch.core.lists.GEAR_SUGGESTIONS
import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.remind.AndroidNotifier
import dev.alinanova.tidalwatch.remind.Part
import dev.alinanova.tidalwatch.ui.common.DateSheetContent
import dev.alinanova.tidalwatch.ui.common.RangeSheetContent
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import dev.alinanova.tidalwatch.ui.common.StartedSheetContent
import dev.alinanova.tidalwatch.ui.common.addRangeQuestion
import dev.alinanova.tidalwatch.ui.common.editRangeQuestion
import dev.alinanova.tidalwatch.ui.common.sheetColor
import dev.alinanova.tidalwatch.ui.common.startDateQuestion
import dev.alinanova.tidalwatch.ui.history.HistoryMonths
import dev.alinanova.tidalwatch.ui.history.HistoryScreen
import dev.alinanova.tidalwatch.ui.history.historyStateOf
import dev.alinanova.tidalwatch.ui.home.HomeHistories
import dev.alinanova.tidalwatch.ui.home.HomeScreen
import dev.alinanova.tidalwatch.ui.home.TipsCard
import dev.alinanova.tidalwatch.ui.home.TipsCardState
import dev.alinanova.tidalwatch.ui.home.homeStateOf
import dev.alinanova.tidalwatch.ui.lock.ForgotSheetContent
import dev.alinanova.tidalwatch.ui.lock.LockScreen
import dev.alinanova.tidalwatch.ui.lock.lockState
import dev.alinanova.tidalwatch.ui.log.LogScreen
import dev.alinanova.tidalwatch.ui.log.LogStates
import dev.alinanova.tidalwatch.ui.settings.AppLockCard
import dev.alinanova.tidalwatch.ui.settings.AppLockSheetContent
import dev.alinanova.tidalwatch.ui.settings.BackupCard
import dev.alinanova.tidalwatch.ui.settings.BackupSheetContent
import dev.alinanova.tidalwatch.ui.settings.BackupState
import dev.alinanova.tidalwatch.ui.settings.DeleteSheetContent
import dev.alinanova.tidalwatch.ui.settings.LOADED_WITH_NOTES
import dev.alinanova.tidalwatch.ui.settings.MADE_UP_FILE
import dev.alinanova.tidalwatch.ui.settings.ReminderSentence
import dev.alinanova.tidalwatch.ui.settings.RemindersCard
import dev.alinanova.tidalwatch.ui.settings.RemindersState
import dev.alinanova.tidalwatch.ui.settings.SettingsScreen
import dev.alinanova.tidalwatch.ui.settings.SettingsSlot
import dev.alinanova.tidalwatch.ui.settings.SettingsStates
import dev.alinanova.tidalwatch.ui.settings.TipsModelLists
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsCard
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsState
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.LocalDate
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/*
 * The screens that the tests of the made-up languages draw, with made-up data. Android makes the
 * languages from the English: en-XA is accented and longer, ar-XB runs right to left.
 */

internal const val ACCENTED = "+en-rXA"
internal const val RIGHT_TO_LEFT = "+ar-rXB-ldrtl"

/**
 * A screen, by the [name] its pictures have. [height] is tall enough for all of it on the usual
 * phone, [longHeight] on a narrow one with the largest font, both in dp.
 */
internal class PseudoScreen(
    val name: String,
    val height: Int,
    val longHeight: Int,
    /** Pictured at a lower density: a picture this long is too big at the phone's own. */
    val small: Boolean = false,
    val content: @Composable () -> Unit,
) {
  override fun toString() = name
}

/** Every card of Settings on a narrow phone with the largest font. */
private const val LONG_SETTINGS = 14_000

private const val TIPS = "Keep a heat pack close and drink something warm."
private const val FOLDER = "Backups"

/**
 * What the made-up data of these screens says in the user's own words, or in Claude's. None of it
 * is the app's, so none of it is translated. The built-in keys are the app's: shown raw, one is a
 * missing label.
 */
internal val NOT_THE_APPS_WORDS: List<String>
  get() =
      (LogStates.busy.symptoms - LogStates.empty.symptoms.toSet() +
          listOf(LogStates.typical.note, LogStates.busy.note, TIPS, FOLDER, "heat pad") +
          HomeHistories.busy.logs.values.flatMap { it.symptoms }.filter { ' ' in it } +
          TipsModelLists.list.map { it.name }) - (DEFAULT_SYMPTOMS + GEAR_SUGGESTIONS).toSet()

private val TODAY = LocalDate.of(2024, 3, 20)
private val WEEK = SharkWeek(LocalDate.of(2024, 2, 12), LocalDate.of(2024, 2, 16))
private val ASKED = TipsCardState(true, includeNotes = false, busy = false, "", null)

@Composable
private fun Shell(tab: Tab, theme: ThemeName = ThemeName.CLASSIC, content: @Composable () -> Unit) {
  AppShell(ShellLook(theme, tide = true, tideLevel = 0.3), tab, {}, 0) { content() }
}

/** A sheet's content on the sheet's colour: a sheet is a window of its own. */
@Composable
private fun Sheet(content: @Composable () -> Unit) {
  TidalTheme(ThemeName.CLASSIC, dark = false) { Surface(color = sheetColor) { content() } }
}

/** Home with the Tips card, under a flag that is not the same from both ends. */
@Composable
private fun Home(tips: TipsCardState = ASKED.copy(includeNotes = true, tips = TIPS)) {
  Shell(Tab.HOME, ThemeName.NONBINARY) {
    HomeScreen(homeStateOf(HomeHistories.hints), {}, tips = { TipsCard(tips, {}, {}) })
  }
}

/** Settings with every card. */
@Composable
private fun Settings(
    reminders: RemindersState =
        RemindersState(true, CheckinMode.MORE, ReminderSentence.REMINDERS_ON),
    lock: LockCardState = LockCardState(biometricOffered = true, pinOn = true),
    backup: BackupState =
        BackupState(sentence = LOADED_WITH_NOTES, automatic = BackupCardState.On(FOLDER, TODAY)),
    tips: TipsSettingsState = TipsSettingsState(true, onOpen = true, TipsModelLists.of()),
) {
  Shell(Tab.SETTINGS) {
    SettingsScreen(
        SettingsStates.typical,
        {},
        slots =
            mapOf(
                SettingsSlot.HEADS_UP to { RemindersCard(reminders, { false }) },
                SettingsSlot.TIPS to { TipsSettingsCard(tips, {}, {}) },
                SettingsSlot.APP_LOCK to { AppLockCard(lock, {}) },
                SettingsSlot.YOUR_DATA to { BackupCard(backup, {}, {}, {}, {}) },
            ),
    )
  }
}

/** A heads-up as the app posts it, drawn plainly: its channel, title and text. */
@Composable
private fun PostedNotification() {
  val app = RuntimeEnvironment.getApplication()
  val notifier = AndroidNotifier(app)
  notifier.createChannels()
  check(notifier.show(Part.HEADS_UP, ReminderTexts(app).at(ReminderKind.HEADS_UP, 0)))
  val manager = app.getSystemService(NotificationManager::class.java)
  val posted = shadowOf(manager).allNotifications.single()
  TidalTheme(ThemeName.CLASSIC, dark = false) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(manager.getNotificationChannel(posted.channelId).name.toString())
        Text(
            posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
            fontWeight = FontWeight.Bold,
        )
        Text(posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
      }
    }
  }
}

/** The screens that are also pictured: the four tabs, a sheet and a notification's text. */
internal val PICTURED =
    listOf(
        PseudoScreen("home", 1500, 4000) { Home() },
        PseudoScreen("log", 1400, 2600) { Shell(Tab.LOG) { LogScreen(LogStates.typical, {}, {}) } },
        PseudoScreen("history", 1300, 3200) {
          Shell(Tab.HISTORY) { HistoryScreen(historyStateOf(HistoryMonths.typical), {}) }
        },
        PseudoScreen("settings", 5400, LONG_SETTINGS, small = true) { Settings() },
        PseudoScreen("sheet", 923, 1600) {
          val question = editRangeQuestion(WEEK, TODAY)
          Sheet { RangeSheetContent(question, question.days, {}, {}, {}) }
        },
        PseudoScreen("notification", 923, 923) { PostedNotification() },
    )

private fun screen(name: String, content: @Composable () -> Unit) =
    PseudoScreen(name, 5400, LONG_SETTINGS, content = content)

private fun home(name: String, content: @Composable () -> Unit) =
    screen("home-$name") { Shell(Tab.HOME) { content() } }

private fun sheet(name: String, content: @Composable () -> Unit) =
    screen("sheet-$name") { Sheet(content) }

/** What else the app can show, in its other states, for the tests that read and measure. */
private val OTHER =
    listOf(
        home("empty") {
          HomeScreen(homeStateOf(HomeHistories.none).copy(logsSetAside = true), {})
        },
        home("heads-up") { HomeScreen(homeStateOf(HomeHistories.headsUp), {}) },
        home("active") { HomeScreen(homeStateOf(HomeHistories.active), {}) },
        home("start-card") { HomeScreen(homeStateOf(HomeHistories.startCard), {}) },
        home("busy") { HomeScreen(homeStateOf(HomeHistories.busy), {}) },
        screen("tips-busy") { Home(ASKED.copy(busy = true)) },
        screen("tips-failed") { Home(ASKED.copy(sentence = TipsSentence.NOT_REACHED)) },
        screen("tips-no-model") { Home(ASKED.copy(sentence = TipsSentence.NO_SUCH_MODEL)) },
        screen("tips-waiting") { Home(ASKED.copy(sentence = TipsSentence.WAITING_FOR_CONNECTION)) },
        screen("log-busy") { Shell(Tab.LOG) { LogScreen(LogStates.busy, {}, {}) } },
        screen("history-empty") {
          Shell(Tab.HISTORY) { HistoryScreen(historyStateOf(HistoryMonths.none), {}) }
        },
        screen("history-many") {
          Shell(Tab.HISTORY) { HistoryScreen(historyStateOf(HistoryMonths.many), {}) }
        },
        screen("settings-off") {
          Settings(
              RemindersState(false, CheckinMode.OFF, ReminderSentence.REMINDERS_NOT_ALLOWED),
              LockCardState(says = LockSentence.TryAgainNow),
              BackupState(automatic = BackupCardState.FolderGone),
              TipsSettingsState(false, onOpen = false, TipsModelLists.of(emptyList())),
          )
        },
        screen("settings-wrong-key") {
          val models = TipsModelLists.of(sentence = ModelsSentence.WRONG_KEY)
          Settings(tips = TipsSettingsState(true, onOpen = false, models))
        },
        sheet("date") { DateSheetContent(startDateQuestion(TODAY), TODAY, {}, {}, {}) },
        sheet("range-add") {
          val question = addRangeQuestion(TODAY)
          RangeSheetContent(question, question.days, {}, {}, {})
        },
        sheet("started") {
          val question = StartedQuestion(TODAY.minusDays(1), TODAY.minusDays(2), FlowLevel.LIGHT)
          StartedSheetContent(question, question.first, TODAY, {}, {})
        },
        sheet("delete") { DeleteSheetContent({}) },
        sheet("backup") { BackupSheetContent(MADE_UP_FILE, {}) },
        sheet("backup-refused") { BackupSheetContent(BackupLooked.TooNew, {}) },
        sheet("pin-new") {
          AppLockSheetContent(LockSheet.NewPin(says = LockSentence.NewPinsDiffer), {})
        },
        sheet("pin-current") {
          val says = LockSentence.TooManyTries(30)
          AppLockSheetContent(LockSheet.CurrentPin(says = says, biometric = true), {})
        },
        sheet("lock-forgot") {
          val state = lockState(biometric = true, forgot = ForgotQuestion.EXPLAIN)
          ForgotSheetContent(state, {})
        },
        sheet("lock-sure") { ForgotSheetContent(lockState(forgot = ForgotQuestion.SURE), {}) },
        screen("lock") {
          val says = LockSentence.TooManyTries(900)
          TidalTheme(ThemeName.CLASSIC) { LockScreen(lockState(biometric = true, says = says), {}) }
        },
    )

internal val ALL_SCREENS = PICTURED + OTHER
