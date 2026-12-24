package dev.alinanova.tidalwatch.di

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.ui.settings.AppLockViewModel

/** Makes the view model of Settings' "App lock" card. */
fun AppContainer.appLockFactory(): ViewModelProvider.Factory = viewModelFactory {
  initializer { AppLockViewModel(appLock.card.state, appLock.card::onEvent) }
}
