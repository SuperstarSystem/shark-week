package dev.alinanova.tidalwatch

import android.app.Activity
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.lock.AppLock
import dev.alinanova.tidalwatch.lock.FileAnswer
import dev.alinanova.tidalwatch.lock.HeldForUnlock
import dev.alinanova.tidalwatch.lock.Phase
import dev.alinanova.tidalwatch.ui.lock.LockScreen
import dev.alinanova.tidalwatch.ui.settings.BackupEvent
import dev.alinanova.tidalwatch.ui.settings.BackupViewModel
import dev.alinanova.tidalwatch.ui.settings.SettingsEvent
import dev.alinanova.tidalwatch.ui.settings.SettingsViewModel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellState
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.TidalTheme

/**
 * Nothing until the app has [opened] and the lock has been read, then the lock screen or [app].
 * Only an open app has its screens, and the view models that read its data.
 */
@Composable
internal fun BehindTheLock(opened: Boolean, lock: AppLock, app: @Composable () -> Unit) {
  val phase by lock.phase.collectAsStateWithLifecycle()
  when {
    !opened || phase == Phase.UNKNOWN -> AppShell(null, Tab.HOME, {}, 0) {}
    phase == Phase.LOCKED -> Locked(lock)
    else -> app()
  }
}

@Composable
private fun Locked(lock: AppLock) {
  val state by lock.screen.collectAsStateWithLifecycle()
  // The default colours: the chosen theme is in the settings, which stay unread while locked.
  TidalTheme(Settings().theme) {
    Surface(Modifier.fillMaxSize()) {
      LockScreen(state, lock::onEvent, Modifier.safeDrawingPadding())
    }
  }
}

/** Uses what was held while the app could not take it. Only the open app has this. */
@Composable
internal fun TakeHeld(
    held: HeldForUnlock,
    lock: AppLock,
    shell: ShellState,
    backup: BackupViewModel,
    settings: SettingsViewModel,
) {
  val day by held.logDay.collectAsStateWithLifecycle()
  val file by held.file.collectAsStateWithLifecycle()
  // A question that was open before "start over" goes with everything else: once, and not again
  // when the screens are drawn anew.
  LaunchedEffect(Unit) {
    if (held.actOnStartOver(lock.startedOver)) {
      backup.onEvent(BackupEvent.Closed)
      settings.onEvent(SettingsEvent.DeleteClosed)
    }
  }
  LaunchedEffect(day) { held.takeLogDay()?.let(shell::openLog) }
  LaunchedEffect(file) {
    held.takeFile(lock.startedOver)?.let {
      // A place to save or a folder picked before the app locked is not used: nothing would ask
      // before writing there, whoever picked it. Loading a backup asks first, so it stays. The
      // place the system made to save into is left as it is, and a folder's lasting permission is
      // only taken below.
      if (it.answer != FileAnswer.LOAD_FROM && lock.fileScreens.lockedSince) {
        if (it.answer == FileAnswer.SAVE_TO) backup.saveTo(it.address, locked = true)
        return@let
      }
      when (it.answer) {
        FileAnswer.SAVE_TO -> backup.saveTo(it.address)
        FileAnswer.LOAD_FROM -> backup.open(it.address)
        FileAnswer.FOLDER -> backup.chooseFolder(it.address)
      }
    }
  }
}

/**
 * Throws away what is on screen and draws it anew, here and now: the dialogs and sheets of the old
 * composition go with it, windows and all, so that not one frame of them is drawn.
 */
internal fun Activity.composeAnew() {
  val content = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? ComposeView
  if (content?.hasComposition != true) return
  content.disposeComposition()
  content.createComposition()
}
