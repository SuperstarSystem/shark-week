package dev.alinanova.tidalwatch.ui.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.predict.uncoveredFlowDay
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.afterTap
import dev.alinanova.tidalwatch.ui.common.answerStarted
import dev.alinanova.tidalwatch.ui.common.saveRange
import dev.alinanova.tidalwatch.ui.common.startedQuestion
import dev.alinanova.tidalwatch.ui.common.toggleFlow
import dev.alinanova.tidalwatch.ui.common.toggleSymptom
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val SHEET = "home.sheet"

/** How long the data is still watched with no screen: long enough to last through a rotation. */
private const val KEEP_MILLIS = 5_000L

class HomeViewModel(
    private val logs: LogRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
    private val writes: Writes,
    private val splashes: Splashes,
    private val saved: SavedStateHandle,
) : ViewModel() {
  private val sheetKey: StateFlow<String?> = saved.getStateFlow(SHEET, null)

  /** Null until both repositories have answered. */
  val state: StateFlow<HomeState?> =
      combine(logs.history, settings.settings, today, sheetKey, ::homeState)
          .onEach { if (it.sheet == null) closeQuestionWithoutFlow() }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  fun onEvent(event: HomeEvent) {
    when (event) {
      HomeEvent.StartTapped -> open(HomeSheet.Start.key)
      is HomeEvent.EndTapped -> open(HomeSheet.End(event.start).key)
      HomeEvent.AddEarlierTapped -> open(HomeSheet.AddEarlier(0).key)
      is HomeEvent.CheckTapped -> open(startedKey(event.day))
      is HomeEvent.FlowTapped -> tapFlow(event)
      is HomeEvent.SymptomTapped -> tapSymptom(event)
      is HomeEvent.InSheet -> if (event.sheet.key == sheetKey.value) inSheet(event)
      // The shell's to act on.
      is HomeEvent.LogTapped -> Unit
    }
  }

  private fun open(key: String?) {
    saved[SHEET] = key
  }

  /** Closes the open sheet first, then saves, so that a second tap finds nothing to answer. */
  private fun inSheet(event: HomeEvent.InSheet) {
    when (event) {
      is HomeEvent.DateSaved -> saveDate(event.sheet, event.date)
      is HomeEvent.RangeSaved -> {
        // The web app asks for the next one until it is cancelled.
        open(HomeSheet.AddEarlier(event.sheet.round + 1).key)
        writes.write { logs.saveRange(null, event.answer) }
      }
      is HomeEvent.StartedAnswered -> {
        open(null)
        writes.write { logs.answerStarted(event.sheet.question, event.start) }
      }
      is HomeEvent.SheetClosed -> open(null)
    }
  }

  private fun saveDate(sheet: HomeSheet, date: LocalDate) {
    open(null)
    when (sheet) {
      HomeSheet.Start -> writes.write { logs.addStart(date) }
      is HomeSheet.End -> if (date >= sheet.start) writes.write { logs.setEnd(sheet.start, date) }
      else -> Unit
    }
  }

  private fun tapFlow(tap: HomeEvent.FlowTapped) {
    writes.write {
      logs.toggleFlow(tap.day, tap.level)
      val history = logs.afterTap(tap.day, splashes)
      if (uncoveredFlowDay(history, tap.day)) {
        // Saves run off the main thread, and saved state is the main thread's.
        viewModelScope.launch { if (sheetKey.value == null) open(startedKey(tap.day)) }
      }
    }
  }

  private fun tapSymptom(tap: HomeEvent.SymptomTapped) {
    writes.write {
      logs.toggleSymptom(tap.day, tap.name)
      logs.afterTap(tap.day, splashes)
    }
  }

  /**
   * Forgets a "did shark week start?" whose day has lost its flow, so that it does not come back.
   * The history is read afresh: the state may be a step behind the save that opened the sheet.
   */
  private suspend fun closeQuestionWithoutFlow() {
    val key = sheetKey.value ?: return
    val day = askedDay(key) ?: return
    val gone = startedQuestion(logs.history.first(), day) == null
    if (gone && sheetKey.value == key) open(null)
  }
}
