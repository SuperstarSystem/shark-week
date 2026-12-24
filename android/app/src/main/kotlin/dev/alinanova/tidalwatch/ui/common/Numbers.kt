package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * [number] as the phone's locale writes it, with its own digits, as dates and plurals write theirs.
 * For what is shown or read aloud, not for what is stored.
 */
@Composable
internal fun localNumber(number: Int): String =
    String.format(LocalConfiguration.current.locales[0], "%d", number)
