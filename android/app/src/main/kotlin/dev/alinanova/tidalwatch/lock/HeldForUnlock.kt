package dev.alinanova.tidalwatch.lock

import android.net.Uri
import androidx.lifecycle.ViewModel
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/** What Android's file screens can answer. */
internal enum class FileAnswer {
  SAVE_TO,
  LOAD_FROM,
  FOLDER,
}

/** A file or folder that was picked, and how often the app had been started over by then. */
internal data class HeldFile(val answer: FileAnswer, val address: Uri, val startedOver: Int)

/**
 * What came from outside while the app could not take it: the answer of a file screen, and a tap on
 * a check-in. The screens of the open app take each once. A view model, so that a turned phone
 * keeps them; nothing of it is saved.
 */
internal class HeldForUnlock : ViewModel() {
  private val files = MutableStateFlow<HeldFile?>(null)
  val file: StateFlow<HeldFile?> = files.asStateFlow()

  private val days = MutableStateFlow<LocalDate?>(null)

  /** The day Log is to be opened on. */
  val logDay: StateFlow<LocalDate?> = days.asStateFlow()

  private var startsOverActedOn = 0

  /** True once for each time that "start over" has brought the count to [startedOver]. */
  fun actOnStartOver(startedOver: Int): Boolean =
      (startedOver > startsOverActedOn).also { startsOverActedOn = startedOver }

  /** A screen closed without an answer has a null [address], and holds nothing. */
  fun hold(answer: FileAnswer, address: Uri?, startedOver: Int) {
    if (address != null) files.value = HeldFile(answer, address, startedOver)
  }

  fun openLog(day: LocalDate) {
    days.value = day
  }

  /** The held file, unless "start over" has come between: that drops it. */
  fun takeFile(startedOver: Int): HeldFile? =
      files.getAndUpdate { null }?.takeIf { it.startedOver == startedOver }

  fun takeLogDay(): LocalDate? = days.getAndUpdate { null }
}
