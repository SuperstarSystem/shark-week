package dev.alinanova.tidalwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alinanova.tidalwatch.di.homeFactory
import dev.alinanova.tidalwatch.di.shellFactory
import dev.alinanova.tidalwatch.ui.home.HomeEvent
import dev.alinanova.tidalwatch.ui.home.HomeScreen
import dev.alinanova.tidalwatch.ui.home.HomeViewModel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel
import dev.alinanova.tidalwatch.ui.shell.Tab

class MainActivity : ComponentActivity() {
  private val shellModel: ShellViewModel by viewModels {
    // There is no Log screen yet to tell which day to show.
    (application as TidalWatchApp).container.shellFactory(showLogDay = {})
  }
  private val homeModel: HomeViewModel by viewModels {
    (application as TidalWatchApp).container.homeFactory()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val splashes = (application as TidalWatchApp).container.splashes
    setContent {
      val look by shellModel.look.collectAsStateWithLifecycle()
      val tab by shellModel.shell.tab.collectAsStateWithLifecycle()
      val splashCount by splashes.count.collectAsStateWithLifecycle()
      AppShell(look, tab, shellModel.shell::select, splashCount) { shown ->
        // The screens of the other tabs are still empty.
        if (shown == Tab.HOME) Home()
      }
    }
  }

  @Composable
  private fun Home() {
    val state by homeModel.state.collectAsStateWithLifecycle()
    state?.let { HomeScreen(it, ::onHomeEvent) }
  }

  private fun onHomeEvent(event: HomeEvent) {
    // Opening Log is the shell's to do.
    if (event is HomeEvent.LogTapped) shellModel.shell.openLog(event.day)
    else homeModel.onEvent(event)
  }
}
