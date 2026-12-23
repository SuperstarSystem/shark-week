package dev.alinanova.tidalwatch.ui.theme

import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator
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
