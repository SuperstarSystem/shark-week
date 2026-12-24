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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** While the note is being typed it is saved this often. */
private const val NOTE_MILLIS = 300L

/** A note as typed, for the day it was typed on; [unkept] once saving it has failed. */
internal data class Note(val day: LocalDate, val text: String, val unkept: Boolean = false)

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

  private val forgotten = MutableStateFlow(0)

  /** How many times [forget] has been called, so that a field can take what is stored. */
  val forgets: StateFlow<Int> = forgotten.asStateFlow()

  /** What is typed and not yet handed to [writes]. */
  private var unsaved: Note? = null

  /** The wait before the next save. */
  private var wait: Job? = null

  /** Saves handed to [writes] that have not landed. */
  private var saving = 0

  private var stored = History()

  /**
   * The day whose line under the note can be seen; null when none can. A save that fails with no
   * line in sight to stand under is said as any other.
   */
  var onScreen: LocalDate? = null

  /**
   * The day whose failure has been said away from its line, with [Writes.returns] as it was then:
   * once is enough, as a save is tried again every [NOTE_MILLIS] of typing. Until a save of it
   * works, another day is shown or the app has been away, which may have wiped it unseen.
   */
  private var told: Pair<LocalDate, Int>? = null

  fun type(note: Note) {
    if (unsaved?.let { it.day != note.day } == true) saveNow()
    // The mark stays while the same day is typed on, until a save works.
    draft.value = note.copy(unkept = draft.value?.let { it.day == note.day && it.unkept } == true)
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
      // Said under the note where that is in sight, and else by the queue, once: never both.
      val say = writes.attempt { logs.saveNote(note.day, note.text) }
      // Not run once the scope has ended, when there is no draft left and no line to read.
      scope
          .launch {
            saving--
            mark(note.day, unkept = say != null)
            val lineShows = onScreen == note.day && draft.value?.day == note.day
            drop()
            if (say == null) {
              if (told?.first == note.day) told = null
            } else if (!lineShows && told != note.day to writes.returns) {
              told = note.day to writes.returns
              say()
            }
          }
          .invokeOnCompletion { cancelled -> if (cancelled != null) say?.invoke() }
      if (say == null) logs.afterTap(note.day, splashes)
    }
  }

  /**
   * The logs have been deleted, or a backup has taken their place: what was typed goes, kept or
   * not.
   */
  fun forget() {
    wait?.cancel()
    wait = null
    unsaved = null
    draft.value = null
    told = null
    // After the draft: a field that takes the stored note then finds it in the state.
    forgotten.update { it + 1 }
  }

  /** Another day is shown: what fails from here on is news again. */
  fun dayChanged() {
    told = null
  }

  private fun mark(day: LocalDate, unkept: Boolean) {
    draft.value = draft.value?.let { if (it.day == day) it.copy(unkept = unkept) else it }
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
