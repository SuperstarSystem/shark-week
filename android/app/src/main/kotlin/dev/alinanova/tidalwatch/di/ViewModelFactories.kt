package dev.alinanova.tidalwatch.di

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.alinanova.tidalwatch.ui.shell.ShellViewModel
import java.time.LocalDate

/** Makes the shell's view model. [showLogDay] tells the Log screen which day to show. */
fun AppContainer.shellFactory(showLogDay: (LocalDate) -> Unit): ViewModelProvider.Factory =
    viewModelFactory {
      initializer {
        ShellViewModel(logs, settings, today, createSavedStateHandle(), showLogDay)
      }
    }
