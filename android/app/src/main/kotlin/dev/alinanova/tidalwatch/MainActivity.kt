package dev.alinanova.tidalwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alinanova.tidalwatch.di.historyFactory
import dev.alinanova.tidalwatch.di.homeFactory
import dev.alinanova.tidalwatch.di.logFactory
import dev.alinanova.tidalwatch.di.settingsFactory
import dev.alinanova.tidalwatch.di.shellFactory
import dev.alinanova.tidalwatch.di.tipsCardFactory
import dev.alinanova.tidalwatch.di.tipsSettingsFactory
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
import dev.alinanova.tidalwatch.ui.settings.SettingsScreen
import dev.alinanova.tidalwatch.ui.settings.SettingsSlot
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsCard
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsState
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsViewModel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel
import dev.alinanova.tidalwatch.ui.shell.Tab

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

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val opened = (application as TidalWatchApp).container.opened
    setContent {
      // A delete that was cut short is finished before anything is read, so that nothing deleted is
      // shown, not even for a moment.
      val isOpened by opened.collectAsStateWithLifecycle()
      if (isOpened) App() else AppShell(null, Tab.HOME, {}, 0) {}
    }
  }

  @Composable
  private fun App() {
    val splashes = (application as TidalWatchApp).container.splashes
    val look by shellModel.look.collectAsStateWithLifecycle()
    // Every screen's state, so that no tab is ever shown empty, or as it last was.
    val home = homeModel.state.collectAsStateWithLifecycle()
    val log = logModel.state.collectAsStateWithLifecycle()
    val history = historyModel.state.collectAsStateWithLifecycle()
    val settings = settingsModel.state.collectAsStateWithLifecycle()
    val tipsCard = tipsCardModel.state.collectAsStateWithLifecycle()
    val tipsSettings = tipsSettingsModel.state.collectAsStateWithLifecycle()
    val ready by remember {
      derivedStateOf {
        listOf(home, log, history, settings, tipsCard, tipsSettings).all { it.value != null }
      }
    }
    val tab by shellModel.shell.tab.collectAsStateWithLifecycle()
    val splashCount by splashes.count.collectAsStateWithLifecycle()
    AppShell(look.takeIf { ready }, tab, shellModel.shell::select, splashCount) { shown ->
      when (shown) {
        Tab.HOME ->
            home.value?.let { HomeScreen(it, ::onHomeEvent, tips = { HomeTips(tipsCard.value) }) }
        Tab.LOG -> log.value?.let { LogScreen(it, logModel::onEvent) }
        Tab.HISTORY -> history.value?.let { HistoryScreen(it, ::onHistoryEvent) }
        Tab.SETTINGS ->
            settings.value?.let {
              SettingsScreen(
                  it,
                  settingsModel::onEvent,
                  slots = settingsSlots(tipsSettings.value),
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
  private fun settingsSlots(tips: TipsSettingsState?): Map<SettingsSlot, @Composable () -> Unit> =
      mapOf(
          SettingsSlot.TIPS to
              {
                tips?.let {
                  TipsSettingsCard(it, tipsSettingsModel::saveKey, tipsSettingsModel::onEvent)
                }
              }
      )

  private fun onHomeEvent(event: HomeEvent) {
    // Opening Log is the shell's to do.
    if (event is HomeEvent.LogTapped) shellModel.shell.openLog(event.day)
    else homeModel.onEvent(event)
  }

  private fun onHistoryEvent(event: HistoryEvent) {
    if (event is HistoryEvent.DayTapped) shellModel.shell.openLog(event.day)
    else historyModel.onEvent(event)
  }
}
