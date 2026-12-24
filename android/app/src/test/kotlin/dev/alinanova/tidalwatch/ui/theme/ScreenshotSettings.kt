package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator
import com.github.takahirom.roborazzi.captureRoboImage
import dev.alinanova.tidalwatch.wording.GuardedText
import dev.alinanova.tidalwatch.wording.assertNoNeverShow
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * A Pixel 10 (1080 x 2424 at 420 dpi), in US English. Its size in whole dp makes the pictures 1078
 * x 2422.
 */
internal const val SCREENSHOT_DEVICE =
    "en-rUS-ldltr-w411dp-h923dp-normal-long-notround-any-420dpi-keyshidden-nonav"

/** Android's largest font size. */
internal const val LARGEST_FONT = 2f

/**
 * Sets the largest font when [large]. It must run ahead of the Compose rule, whose activity takes
 * the font size it starts with.
 */
internal fun fontSizeRule(large: () -> Boolean) =
    object : ExternalResource() {
      override fun before() {
        if (large()) RuntimeEnvironment.setFontScale(LARGEST_FONT)
      }
    }

/** Exact match: one channel of one pixel off by one fails the check. */
internal val SCREENSHOT_OPTIONS =
    RoborazziOptions(
        compareOptions =
            RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0f, hShift = 0, vShift = 0),
                resultValidator = ThresholdValidator(0f),
            ),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 1.0),
    )

/**
 * Takes the picture `$name` of [node], or of the whole screen, and has the wording guard read the
 * screen. It is the only way a screenshot test takes a picture (CaptureCallsTest).
 *
 * The screen is read after the picture: reading first lets a change that is still pending happen,
 * such as a window that is about to open, and Roborazzi then draws another picture. A word fails
 * the test whatever became of the picture.
 */
internal fun ComposeTestRule.captureGuarded(name: String, node: SemanticsNodeInteraction? = null) {
  val picture = runCatching {
    (node ?: onRoot()).captureRoboImage(name, SCREENSHOT_OPTIONS)
  }
  val texts = screenTexts(name)
  // A screen that was read as empty would pass the guard without being checked.
  check(texts.isNotEmpty()) { "$name: the wording guard read no text on this screen" }
  assertNoNeverShow(texts)
  picture.getOrThrow()
}

/**
 * Every text of every node in every window: a dialog or a sheet is a root of its own. The merged
 * tree is what a screen reader gets; the unmerged one also has what a parent replaces.
 */
internal fun ComposeTestRule.screenTexts(name: String): List<GuardedText> =
    listOf(false, true)
        .flatMap { unmerged ->
          onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = unmerged)
              .fetchSemanticsNodes()
              .flatMap { it.config.texts() }
        }
        .distinct()
        .map { GuardedText("screenshot $name", it) }

private fun SemanticsConfiguration.texts(): List<String> {
  val drawn =
      getOrNull(SemanticsProperties.Text).orEmpty() +
          listOfNotNull(getOrNull(SemanticsProperties.EditableText))
  val spoken =
      getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
          listOfNotNull(
              getOrNull(SemanticsProperties.StateDescription),
              getOrNull(SemanticsProperties.PaneTitle),
              getOrNull(SemanticsProperties.Error),
          )
  // The labels of click actions, and of every other action that has one.
  val actions =
      mapNotNull { (it.value as? AccessibilityAction<*>)?.label } +
          getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }
  return drawn.map { it.text } + spoken + actions
}
