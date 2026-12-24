package dev.alinanova.tidalwatch.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.backup.BackupNote
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val DOCUMENT = Uri.parse("content://made.up/backup.json")
private val NOTES = listOf(BackupNote(BackupNote.Kind.BAD_DAY, 2))
private val HOLDS = BackupLooked.Holds(BackupData(History(), Settings()), NOTES, savedOn = null)
private val REFUSALS =
    listOf(
        BackupLooked.NotABackup,
        BackupLooked.TooNew,
        BackupLooked.TooBig,
        BackupLooked.Unreadable,
    )

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupViewModelTest {
  private val saves = mutableListOf<Uri>()
  private val dropped = mutableListOf<Uri>()
  private val looks = mutableListOf<Uri>()
  private val loads = mutableListOf<BackupLooked.Holds>()

  private var saved = CompletableDeferred(true)
  private var found = CompletableDeferred<BackupLooked>(HOLDS)
  private var loaded = CompletableDeferred(BackupLoaded.EVERYTHING)

  private val card = MutableStateFlow<BackupCardState>(BackupCardState.Off)
  private val chosen = mutableListOf<Uri>()
  private var usable = CompletableDeferred(true)
  private var looked = 0
  private var turnedOff = CompletableDeferred(Unit)
  private var turnOffs = 0

  private val folder =
      FolderActions(
          card,
          { looked++ },
          {
            chosen += it
            usable.await()
          },
          {
            turnOffs++
            turnedOff.await()
          },
      )

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun model() =
      BackupViewModel(
          {
            saves += it
            saved.await()
          },
          {
            looks += it
            found.await()
          },
          {
            loads += it
            loaded.await()
          },
          folder,
          { dropped += it },
      )

  private val BackupViewModel.shown
    get() = state.value

  private fun BackupViewModel.confirm() = onEvent(BackupEvent.LoadConfirmed)

  @Test
  fun `a save says how it went`() {
    val model = model()

    model.saveTo(DOCUMENT)
    assertEquals(BackupState(sentence = BackupSentence.Saved), model.shown)

    saved = CompletableDeferred(false)
    model.saveTo(DOCUMENT)
    assertEquals(BackupState(sentence = BackupSentence.SaveFailed), model.shown)
  }

  @Test
  fun `a place that is not used says the app locked, and its file is dropped`() {
    val model = model()

    model.saveTo(DOCUMENT, locked = true)

    assertEquals(BackupState(sentence = BackupSentence.LockedBeforeSaving), model.shown)
    assertEquals(listOf(DOCUMENT), dropped)
    assertEquals(emptyList<Uri>(), saves)
  }

  @Test
  fun `that sentence stays when the card is drawn anew, and goes with the next save`() {
    val model = model()
    model.saveTo(DOCUMENT, locked = true)

    model.onEvent(BackupEvent.Arrived)
    assertEquals(BackupSentence.LockedBeforeSaving, model.shown.sentence)

    model.saveTo(DOCUMENT)
    assertEquals(BackupSentence.Saved, model.shown.sentence)
    model.onEvent(BackupEvent.Arrived)
    assertEquals(null, model.shown.sentence)
  }

  @Test
  fun `a place that is not used is dropped even while a question waits, and says nothing`() {
    val model = model()
    model.open(DOCUMENT)

    model.saveTo(DOCUMENT, locked = true)

    assertEquals(listOf(DOCUMENT), dropped)
    assertEquals(BackupState(looked = HOLDS), model.shown)
  }

  @Test
  fun `a closed file screen changes nothing`() {
    val model = model()
    model.saveTo(DOCUMENT)

    model.saveTo(null)
    model.open(null)

    assertEquals(BackupState(sentence = BackupSentence.Saved), model.shown)
    assertEquals(listOf(DOCUMENT), saves)
    assertEquals(emptyList<Uri>(), looks)
  }

  @Test
  fun `a phone with no file screen gets the failure, not a crash`() {
    val model = model()

    model.saveFailed()
    assertEquals(BackupState(sentence = BackupSentence.SaveFailed), model.shown)
    model.openFailed()
    assertEquals(BackupState(looked = BackupLooked.Unreadable), model.shown)
  }

  @Test
  fun `a backup is asked about, and nothing is loaded until the answer`() {
    val model = model()

    model.open(DOCUMENT)

    assertEquals(BackupState(looked = HOLDS), model.shown)
    assertEquals(emptyList<BackupLooked>(), loads)
  }

  @Test
  fun `Cancel loads nothing`() {
    val model = model()
    model.open(DOCUMENT)

    model.onEvent(BackupEvent.Closed)
    model.confirm()

    assertEquals(BackupState(), model.shown)
    assertEquals(emptyList<BackupLooked>(), loads)
  }

  @Test
  fun `each refusal is shown until it is closed, and cannot be loaded`() {
    for (why in REFUSALS) {
      found = CompletableDeferred(why)
      val model = model()

      model.open(DOCUMENT)
      model.confirm()
      assertEquals(BackupState(looked = why), model.shown)

      model.onEvent(BackupEvent.Closed)
      assertEquals(BackupState(), model.shown)
    }
    assertEquals(emptyList<BackupLooked>(), loads)
  }

  @Test
  fun `each way a load ends is said, with what the file left out`() {
    for (how in BackupLoaded.entries) {
      loaded = CompletableDeferred(how)
      val model = model()

      model.open(DOCUMENT)
      model.confirm()

      assertEquals(BackupState(sentence = BackupSentence.Loaded(how, NOTES)), model.shown)
    }
  }

  @Test
  fun `Load it tapped twice loads once`() {
    loaded = CompletableDeferred()
    val model = model()
    model.open(DOCUMENT)

    model.confirm()
    model.confirm()

    assertEquals(BackupState(busy = true), model.shown)
    assertEquals(1, loads.size)
  }

  @Test
  fun `while one thing is under way, nothing else starts`() {
    found = CompletableDeferred()
    val model = model()
    model.open(DOCUMENT)

    model.open(DOCUMENT)
    model.saveTo(DOCUMENT)
    model.saveFailed()
    model.openFailed()

    assertEquals(BackupState(busy = true), model.shown)
    assertEquals(1, looks.size)
    assertEquals(emptyList<Uri>(), saves)
  }

  @Test
  fun `while the question is open, another answer is not taken`() {
    val model = model()
    model.open(DOCUMENT)

    model.open(DOCUMENT)
    model.saveTo(DOCUMENT)

    assertEquals(BackupState(looked = HOLDS), model.shown)
    assertEquals(1, looks.size)
    assertEquals(emptyList<Uri>(), saves)
  }

  @Test
  fun `Settings drawn anew drops the sentence and keeps the question`() {
    val model = model()
    model.saveTo(DOCUMENT)
    model.onEvent(BackupEvent.Arrived)
    assertEquals(BackupState(), model.shown)

    model.open(DOCUMENT)
    model.onEvent(BackupEvent.Arrived)
    assertEquals(BackupState(looked = HOLDS), model.shown)
  }

  @Test
  fun `the card shows the folder as it is, also over a sentence`() {
    val model = model()
    val on = BackupCardState.On("Backups", null)

    model.saveTo(DOCUMENT)
    card.value = on
    assertEquals(BackupState(sentence = BackupSentence.Saved, automatic = on), model.shown)

    model.saveTo(DOCUMENT)
    assertEquals(on, model.shown.automatic)
  }

  @Test
  fun `a picked folder is chosen, and one that cannot be used is said`() {
    val model = model()

    model.chooseFolder(null)
    model.chooseFolder(DOCUMENT)
    assertEquals(BackupState(), model.shown)
    assertEquals(listOf(DOCUMENT), chosen)

    usable = CompletableDeferred(false)
    model.chooseFolder(DOCUMENT)
    assertEquals(BackupState(folderRefused = true), model.shown)

    model.onEvent(BackupEvent.Arrived)
    assertEquals(BackupState(), model.shown)
    model.chooseFolderFailed()
    assertEquals(BackupState(folderRefused = true), model.shown)
  }

  @Test
  fun `Settings drawn anew looks at the folder again`() {
    val model = model()
    val before = looked

    model.onEvent(BackupEvent.Arrived)

    assertEquals(before + 1, looked)
  }

  @Test
  fun `while the folder is turned off, nothing else starts`() {
    turnedOff = CompletableDeferred()
    val model = model()

    model.onEvent(BackupEvent.TurnOffTapped)
    model.onEvent(BackupEvent.TurnOffTapped)
    model.chooseFolder(DOCUMENT)
    model.saveTo(DOCUMENT)

    assertEquals(BackupState(busy = true), model.shown)
    assertEquals(1, turnOffs)
    assertEquals(emptyList<Uri>(), chosen + saves)

    turnedOff.complete(Unit)
    assertEquals(BackupState(), model.shown)
  }

  @Test
  fun `a load goes on when the screen is gone`() = runTest {
    val release = CompletableDeferred<Unit>()
    var finished = false
    // As the real one: it runs in the app's own scope, and its caller only waits.
    val app = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
    val work = CompletableDeferred<BackupLoaded>()
    val model =
        BackupViewModel(
            { true },
            { HOLDS },
            {
              withContext(NonCancellable + app.coroutineContext) {
                release.await()
                finished = true
                BackupLoaded.EVERYTHING.also(work::complete)
              }
            },
            folder,
            {},
        )
    val store = ViewModelStore().apply { put("backup", model) }
    model.open(DOCUMENT)
    model.confirm()

    store.clear()
    release.complete(Unit)

    assertEquals(BackupLoaded.EVERYTHING, work.await())
    assertEquals(true, finished)
  }
}
