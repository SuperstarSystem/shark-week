package dev.alinanova.tidalwatch.ui.theme

import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator

/**
 * A Pixel 10 (1080 x 2424 at 420 dpi), in US English. Its size in whole dp makes the pictures 1078
 * x 2422.
 */
internal const val SCREENSHOT_DEVICE =
    "en-rUS-ldltr-w411dp-h923dp-normal-long-notround-any-420dpi-keyshidden-nonav"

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
