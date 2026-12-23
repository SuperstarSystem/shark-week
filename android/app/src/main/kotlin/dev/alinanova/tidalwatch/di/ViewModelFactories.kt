package dev.alinanova.tidalwatch.di

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.ui.history.HistoryViewModel
import dev.alinanova.tidalwatch.ui.home.HomeViewModel
import dev.alinanova.tidalwatch.ui.log.LogViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel
import java.time.LocalDate

/** Makes the shell's view model. [showLogDay] tells the Log screen which day to show. */
fun AppContainer.shellFactory(showLogDay: (LocalDate) -> Unit): ViewModelProvider.Factory =
    viewModelFactory {
      initializer {
        ShellViewModel(logs, settings, today, createSavedStateHandle(), showLogDay)
      }
    }

/** Makes Home's view model. */
fun AppContainer.homeFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    HomeViewModel(logs, settings, today, writes, splashes, createSavedStateHandle())
  }
}

/** Makes Log's view model. */
fun AppContainer.logFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    LogViewModel(logs, settings, today, writes, splashes, createSavedStateHandle())
  }
}

/** Makes History's view model. */
fun AppContainer.historyFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer { HistoryViewModel(logs, today, writes, createSavedStateHandle()) }
}

/** Makes Settings' view model. */
fun AppContainer.settingsFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    SettingsViewModel(
        settings,
        writes,
        ::deleteEverything,
        versionName,
        createSavedStateHandle(),
    )
  }
}
