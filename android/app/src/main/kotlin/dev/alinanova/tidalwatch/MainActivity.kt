package dev.alinanova.tidalwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alinanova.tidalwatch.di.shellFactory
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel

class MainActivity : ComponentActivity() {
  private val shellModel: ShellViewModel by viewModels {
    // There is no Log screen yet to tell which day to show.
    (application as TidalWatchApp).container.shellFactory(showLogDay = {})
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val splashes = (application as TidalWatchApp).container.splashes
    setContent {
      val look by shellModel.look.collectAsStateWithLifecycle()
      val tab by shellModel.shell.tab.collectAsStateWithLifecycle()
      val splashCount by splashes.count.collectAsStateWithLifecycle()
      // The screens of the tabs are still empty.
      AppShell(look, tab, shellModel.shell::select, splashCount) {}
    }
  }
}
