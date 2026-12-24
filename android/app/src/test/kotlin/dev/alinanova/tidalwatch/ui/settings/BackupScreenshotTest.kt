package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.sheetColor
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TAG = "shot"

// Made up.
private val ON = BackupCardState.On("Backups", LocalDate.of(2024, 3, 20))

/** The "Your data" card whole, and what each sheet of a loaded file shows. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class BackupScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val card: BackupState? = null,
      val sheet: BackupLooked? = null,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
  ) {
    override fun toString() = name
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.largeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          if (shot.largeFont) RuntimeEnvironment.setQualifiers("+w360dp-h800dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        val card = shot.card
        if (card != null) {
          Surface(Modifier.testTag(TAG), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(14.dp)) {
              DataCard({}, extra = { BackupCard(card, {}, {}, {}, {}) })
            }
          }
        } else {
          Surface(Modifier.testTag(TAG), color = sheetColor) {
            BackupSheetContent(shot.sheet!!, {})
          }
        }
      }
    }

    compose.captureGuarded("$shot.png", compose.onNodeWithTag(TAG))
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("settings-card-backup", BackupState()),
            Shot("settings-card-backup-classic-dark", BackupState(), dark = true),
            Shot("settings-card-backup-loaded-notes", BackupState(sentence = LOADED_WITH_NOTES)),
            Shot(
                "settings-card-backup-locked-before-saving",
                BackupState(sentence = BackupSentence.LockedBeforeSaving),
            ),
            Shot("settings-card-backup-on", BackupState(automatic = ON)),
            Shot("settings-card-backup-on-classic-dark", BackupState(automatic = ON), dark = true),
            Shot(
                "settings-card-backup-folder-gone",
                BackupState(automatic = BackupCardState.FolderGone),
            ),
            Shot("sheet-backup-load", sheet = MADE_UP_FILE),
            Shot("sheet-backup-load-narrow-large-font", sheet = MADE_UP_FILE, largeFont = true),
            Shot("sheet-backup-not-a-backup", sheet = BackupLooked.NotABackup),
            Shot("sheet-backup-too-new", sheet = BackupLooked.TooNew),
            Shot("sheet-backup-too-big", sheet = BackupLooked.TooBig),
            Shot("sheet-backup-unreadable", sheet = BackupLooked.Unreadable),
        )
  }
}
