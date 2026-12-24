package dev.alinanova.tidalwatch.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.backup.BackupNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is said in the card after a save or a load. */
sealed interface BackupSentence {
  data object Saved : BackupSentence

  data object SaveFailed : BackupSentence

  /** The place picked for a save was not used, as the app locked before the file was written. */
  data object LockedBeforeSaving : BackupSentence

  /** How a load ended, with what the file's reader left out. */
  data class Loaded(val how: BackupLoaded, val notes: List<BackupNote>) : BackupSentence
}

/** What can be done about the folder of automatic backups; the functions are `di`'s. */
class FolderActions(
    val card: Flow<BackupCardState>,
    val look: suspend () -> Unit,
    val choose: suspend (Uri) -> Boolean,
    val turnOff: suspend () -> Unit,
)

/** What the backups of the "Your data" card show. */
data class BackupState(
    /** A file is being saved, looked at or loaded, or the folder is being changed. */
    val busy: Boolean = false,
    /** A looked-at file with its question still open, or why it was refused. */
    val looked: BackupLooked? = null,
    val sentence: BackupSentence? = null,
    val automatic: BackupCardState = BackupCardState.Off,
    /** The folder just picked cannot be used. */
    val folderRefused: Boolean = false,
)

sealed interface BackupEvent {
  /** The settings are drawn anew, not merely again after a rotation: an old sentence goes. */
  data object Arrived : BackupEvent

  /** "Load it". */
  data object LoadConfirmed : BackupEvent

  /** The question or the refusal was closed, in whatever way. */
  data object Closed : BackupEvent

  /** "Turn off". */
  data object TurnOffTapped : BackupEvent
}

/**
 * Saving and loading a backup by hand, and the choice of the folder for automatic ones. The
 * functions are `di`'s, and [load] must finish also when its caller is cancelled.
 *
 * A looked-at file is all the user's logs, so it is held here in memory and never in saved state: a
 * question left open when the process is ended is simply gone.
 */
class BackupViewModel(
    private val save: suspend (Uri) -> Boolean,
    private val look: suspend (Uri) -> BackupLooked,
    private val load: suspend (BackupLooked.Holds) -> BackupLoaded,
    private val folder: FolderActions,
    private val dropPlace: suspend (Uri) -> Unit,
) : ViewModel() {
  private val shown = MutableStateFlow(BackupState())
  val state: StateFlow<BackupState> = shown.asStateFlow()

  init {
    viewModelScope.launch {
      // A file that cannot be read leaves the card at off.
      folder.card.catch {}.collect { card -> shown.update { it.copy(automatic = card) } }
    }
  }

  /**
   * The answer of "create document": null when it was closed without one. A place that is [locked]
   * out, as the app locked after it was picked, is not written to: its empty file is removed and
   * the card says that nothing was saved.
   */
  fun saveTo(document: Uri?, locked: Boolean = false) {
    when {
      document == null -> Unit
      !locked ->
          if (free()) {
            work {
              BackupState(
                  sentence = if (save(document)) BackupSentence.Saved else BackupSentence.SaveFailed
              )
            }
          }
      free() ->
          work {
            dropPlace(document)
            BackupState(sentence = BackupSentence.LockedBeforeSaving)
          }
      else -> viewModelScope.launch { dropPlace(document) }
    }
  }

  /** The answer of "open document": null when it was closed without one. */
  fun open(document: Uri?) {
    if (document == null || !free()) return
    work { BackupState(looked = look(document)) }
  }

  /** The answer of "open folder": null when it was closed without one. */
  fun chooseFolder(tree: Uri?) {
    if (tree == null || !free()) return
    work { BackupState(folderRefused = !folder.choose(tree)) }
  }

  /** The phone has no screen to create a document with. */
  fun saveFailed() {
    if (free()) shown.show(BackupState(sentence = BackupSentence.SaveFailed))
  }

  /** The phone has no screen to open a document with. */
  fun openFailed() {
    if (free()) shown.show(BackupState(looked = BackupLooked.Unreadable))
  }

  /** The phone has no screen to pick a folder with. */
  fun chooseFolderFailed() {
    if (free()) shown.show(BackupState(folderRefused = true))
  }

  fun onEvent(event: BackupEvent) {
    when (event) {
      BackupEvent.Arrived -> {
        // What the lock kept from being saved is said until the next thing is done: the card may
        // be drawn anew only after the answer came.
        shown.update {
          it.copy(
              sentence = it.sentence.takeIf { s -> s == BackupSentence.LockedBeforeSaving },
              folderRefused = false,
          )
        }
        viewModelScope.launch { folder.look() }
      }
      BackupEvent.TurnOffTapped ->
          if (free()) {
            work {
              folder.turnOff()
              BackupState()
            }
          }
      BackupEvent.LoadConfirmed -> confirm()
      BackupEvent.Closed -> shown.update { it.copy(looked = null) }
    }
  }

  /** One thing at a time, and nothing new while the question waits for its answer. */
  private fun free() = shown.value.let { !it.busy && it.looked !is BackupLooked.Holds }

  /** Takes the question away first, so that a second tap finds nothing to answer. */
  private fun confirm() {
    val looked = shown.value.looked as? BackupLooked.Holds ?: return
    work { BackupState(sentence = BackupSentence.Loaded(load(looked), looked.notes)) }
  }

  private fun work(block: suspend () -> BackupState) {
    shown.show(BackupState(busy = true))
    viewModelScope.launch { shown.show(block()) }
  }
}

/** Shows [next] in place of what was said, with the folder as it is. */
private fun MutableStateFlow<BackupState>.show(next: BackupState) = update {
  next.copy(automatic = it.automatic)
}
