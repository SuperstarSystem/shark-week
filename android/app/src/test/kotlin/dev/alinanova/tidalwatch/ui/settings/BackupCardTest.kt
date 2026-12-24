package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.backup.BackupNote
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class BackupCardTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<BackupEvent>()
  private var saves = 0
  private var loads = 0
  private var folderScreens = 0

  private fun show(state: BackupState) = compose.setContent {
    BackupCard(state, { saves++ }, { loads++ }, { folderScreens++ }, { events += it })
  }

  private fun text(words: String) = compose.onNodeWithText(words)

  @Test
  fun `the two buttons open the file screens`() {
    show(BackupState())

    text("Save a backup").performClick()
    text("Load a backup").performClick()

    assertEquals(1 to 1, saves to loads)
  }

  @Test
  fun `a place that was not used says the app locked`() {
    show(BackupState(sentence = BackupSentence.LockedBeforeSaving))

    text("The app locked before the backup was saved. Save it again.").assertExists()
    text("Save a backup").assertIsEnabled()
  }

  @Test
  fun `the buttons wait while something is under way`() {
    show(BackupState(busy = true))

    text("Save a backup").assertIsNotEnabled()
    text("Load a backup").assertIsNotEnabled()
  }

  @Test
  fun `off, there is a folder to choose and nothing to turn off`() {
    show(BackupState())

    text("Automatic backups").assertExists()
    text("Off").assertExists()
    text("After changes, at most once a day. The last 5 are kept.").assertExists()
    text("Turn off").assertDoesNotExist()
    text("Choose folder").performClick()

    assertEquals(1, folderScreens)
  }

  @Test
  fun `on, the folder and the day of its last backup, with the year`() {
    show(BackupState(automatic = BackupCardState.On("Cloud", LocalDate.of(2024, 3, 20))))

    text("Cloud").assertExists()
    text("Last backup: Mar 20, 2024").assertExists()
    text("Turn off").performClick()

    assertEquals(listOf(BackupEvent.Arrived, BackupEvent.TurnOffTapped), events)
  }

  @Test
  fun `on, before the first backup`() {
    show(BackupState(automatic = BackupCardState.On("Cloud", null)))

    text("No backup yet.").assertExists()
  }

  @Test
  fun `a folder that is gone can be chosen again or turned off`() {
    show(BackupState(automatic = BackupCardState.FolderGone))

    text("The backup folder can no longer be reached. Choose it again.").assertExists()
    text("Choose folder").assertIsEnabled()
    text("Turn off").assertIsEnabled()
  }

  @Test
  fun `the folder buttons wait like the others, and a refusal is announced`() {
    show(
        BackupState(
            busy = true,
            automatic = BackupCardState.FolderGone,
            folderRefused = true,
        )
    )

    text("Choose folder").assertIsNotEnabled()
    text("Turn off").assertIsNotEnabled()
    compose
        .onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText("That folder cannot be used. Choose another one.")
        )
        .assertExists()
  }

  @Test
  fun `a sentence is announced`() {
    show(BackupState(sentence = BackupSentence.Saved))

    text("Save a backup").assertIsEnabled()
    compose
        .onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText("Backup saved.")
        )
        .assertExists()
  }

  @Test
  fun `when only the logs were loaded, nothing is said of the file's settings`() {
    val notes =
        listOf(
            BackupNote(BackupNote.Kind.BAD_DAY, 2),
            BackupNote(BackupNote.Kind.BAD_SETTING, 1),
        )
    show(BackupState(sentence = BackupSentence.Loaded(BackupLoaded.SETTINGS_NOT_LOADED, notes)))

    compose.onNodeWithText("your settings could not be", substring = true).assertExists()
    compose.onNodeWithText("2 days could not be read", substring = true).assertExists()
    compose.onNodeWithText("1 setting could not", substring = true).assertDoesNotExist()
  }

  @Test
  fun `when nothing changed, nothing is said of the file`() {
    val notes = listOf(BackupNote(BackupNote.Kind.BAD_DAY, 2))
    show(BackupState(sentence = BackupSentence.Loaded(BackupLoaded.NOTHING_CHANGED, notes)))

    compose.onNodeWithText("Nothing was changed.", substring = true).assertExists()
    compose.onNodeWithText("2 days", substring = true).assertDoesNotExist()
  }

  @Test
  fun `the question says what the file holds, and each button answers`() {
    show(BackupState(looked = MADE_UP_FILE))

    text("It holds 3 shark weeks and 40 logged days.").assertExists()
    text("Saved on Mar 20, 2024.").assertExists()
    text("Load it").performClick()
    text("Cancel").performClick()

    assertEquals(
        listOf(BackupEvent.Arrived, BackupEvent.LoadConfirmed, BackupEvent.Closed),
        events,
    )
  }

  @Test
  fun `a file with no day of saving says none`() {
    show(BackupState(looked = MADE_UP_FILE.copy(savedOn = null)))

    compose.onNodeWithText("Saved on", substring = true).assertDoesNotExist()
  }

  @Test
  fun `a refusal has one button`() {
    show(BackupState(looked = BackupLooked.TooBig))

    text("It is too big to load.").assertExists()
    text("Load it").assertDoesNotExist()
    text("OK").performClick()

    assertEquals(listOf(BackupEvent.Arrived, BackupEvent.Closed), events)
  }

  @Test
  fun `coming back from a file screen is not arriving anew`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { BackupCard(BackupState(), {}, {}, {}, { events += it }) }

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(listOf<BackupEvent>(BackupEvent.Arrived), events)
  }
}
