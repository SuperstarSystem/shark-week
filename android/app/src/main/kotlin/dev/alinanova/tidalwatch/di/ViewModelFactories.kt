package dev.alinanova.tidalwatch.di

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.remind.Part
import dev.alinanova.tidalwatch.ui.history.HistoryViewModel
import dev.alinanova.tidalwatch.ui.home.HomeNotice
import dev.alinanova.tidalwatch.ui.home.HomeViewModel
import dev.alinanova.tidalwatch.ui.home.TipsCardViewModel
import dev.alinanova.tidalwatch.ui.log.LogSettings
import dev.alinanova.tidalwatch.ui.log.LogViewModel
import dev.alinanova.tidalwatch.ui.settings.BackupViewModel
import dev.alinanova.tidalwatch.ui.settings.FolderActions
import dev.alinanova.tidalwatch.ui.settings.KeyActions
import dev.alinanova.tidalwatch.ui.settings.PhoneAllows
import dev.alinanova.tidalwatch.ui.settings.RemindersViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import dev.alinanova.tidalwatch.ui.settings.TipsSettingsViewModel
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel
import dev.alinanova.tidalwatch.words.builtInGear
import dev.alinanova.tidalwatch.words.builtInSymptom
import java.time.LocalDate

/** Makes the shell's view model. [showLogDay] tells the Log screen which day to show. */
fun AppContainer.shellFactory(showLogDay: (LocalDate) -> Unit): ViewModelProvider.Factory =
    viewModelFactory {
      initializer {
        ShellViewModel(
            screenLogs,
            screenSettings,
            today,
            createSavedStateHandle(),
            failures.unread,
            showLogDay,
        )
      }
    }

/** Makes Home's view model. */
fun AppContainer.homeFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    val setAside = HomeNotice(logsSetAside, ::dismissLogsSetAside)
    val notRestored = HomeNotice(lockNotRestored, dismissLockNotRestored)
    val saved = createSavedStateHandle()
    HomeViewModel(
        screenLogs,
        screenSettings,
        today,
        writes,
        splashes,
        saved,
        setAside,
        notRestored,
    )
  }
}

/** Makes Log's view model. */
fun AppContainer.logFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    val words = LogSettings(screenSettings) { builtInSymptom(app, it) }
    val saved = createSavedStateHandle()
    LogViewModel(screenLogs, words, today, writes, splashes, saved, replaced)
  }
}

/** Makes History's view model. */
fun AppContainer.historyFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer { HistoryViewModel(screenLogs, today, writes, createSavedStateHandle()) }
}

/** Makes Settings' view model. */
fun AppContainer.settingsFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    SettingsViewModel(
        screenSettings,
        writes,
        ::deleteEverything,
        versionName,
        createSavedStateHandle(),
        { builtInGear(app, it) },
    )
  }
}

/** Makes the view model of the reminders in Settings' Heads-up card. */
fun AppContainer.remindersFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    RemindersViewModel(screenSettings, writes, phoneAllows(), createSavedStateHandle())
  }
}

private fun AppContainer.phoneAllows() =
    PhoneAllows(
        headsUp = { reminders.notifier.canShow(Part.HEADS_UP) },
        checkIn = { reminders.notifier.canShow(Part.CHECK_IN) },
        permission = {
          app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
              PackageManager.PERMISSION_GRANTED
        },
        openSettings = {
          app.startActivity(
              Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                  .putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
                  // It is started from the application, which has no task of its own.
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          )
        },
    )

/** Makes the view model of the backups in Settings' "Your data" card. */
fun AppContainer.backupFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    val folder =
        FolderActions(
            automaticBackupCard,
            ::lookAtBackupFolder,
            ::chooseBackupFolder,
            ::turnOffAutomaticBackups,
        )
    BackupViewModel(::saveBackup, ::lookAtBackup, ::loadBackup, folder, ::dropBackupPlace)
  }
}

/** Makes the view model of Home's Tips card. */
fun AppContainer.tipsCardFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer { TipsCardViewModel(tipsState, ::getTips, screenSettings, writes) }
}

/** Makes the view model of Settings' Tips card. */
fun AppContainer.tipsSettingsFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    val key = KeyActions(::saveKey, ::removeKey, openModelChooser)
    TipsSettingsViewModel(hasKey, modelChoices, key, screenSettings, writes)
  }
}
