package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale

/**
 * True when the phone's "remove animations" setting is on. Compose watches the setting and hands it
 * to every composition as its duration scale, so a change is seen at once.
 */
@Composable
internal fun animationsRemoved(): Boolean =
    rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
