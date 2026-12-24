package dev.alinanova.tidalwatch.ui.log

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.afterTap
import dev.alinanova.tidalwatch.ui.common.saveNote
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** While the note is being typed it is saved this often. */
private const val NOTE_MILLIS = 300L

/** A note as typed, for the day it was typed on. */
internal data class Note(val day: LocalDate, val text: String)

/**
 * The note as it is being typed: saved every so often, and shown over what is stored until the two
 * are the same. All of it is touched on the main thread only, which is [scope]'s. [writes] outlives
 * [scope], so a save asked for as the scope ends still lands.
 */
internal class NoteDraft(
    private val scope: CoroutineScope,
    private val logs: LogRepository,
    private val writes: Writes,
    private val splashes: Splashes,
) {
  private val draft = MutableStateFlow<Note?>(null)

  /** What to show in place of what is stored for its day, if anything. */
  val typed: StateFlow<Note?> = draft.asStateFlow()

  /** What is typed and not yet handed to [writes]. */
  private var unsaved: Note? = null

  /** The wait before the next save. */
  private var wait: Job? = null

  /** Saves handed to [writes] that have not landed. */
  private var saving = 0

  private var stored = History()

  fun type(note: Note) {
    if (unsaved?.let { it.day != note.day } == true) saveNow()
    draft.value = note
    unsaved = note
    // Not restarted by the next key, so that a long stretch of typing is saved along the way.
    if (wait == null) {
      wait = scope.launch {
        delay(NOTE_MILLIS)
        wait = null
        saveNow()
      }
    }
  }

  /** Saves what waits, to the day it was typed on. */
  fun saveNow() {
    wait?.cancel()
    wait = null
    val note = unsaved ?: return
    unsaved = null
    saving++
    writes.write {
      try {
        logs.saveNote(note.day, note.text)
        logs.afterTap(note.day, splashes)
      } finally {
        // Also for a save that failed: the text stays on the screen, as it is not what is stored.
        // Not run once the scope has ended, when there is no draft left to drop.
        scope.launch {
          saving--
          drop()
        }
      }
    }
  }

  /** What the repository now holds. */
  fun stored(history: History) {
    stored = history
    drop()
  }

  /** Drops the draft once it is what is stored, and not before: the text must not jump back. */
  private fun drop() {
    val note = draft.value ?: return
    val landed = saving == 0 && unsaved == null
    if (landed && stored.logs[note.day]?.note.orEmpty() == note.text) draft.value = null
  }
}
