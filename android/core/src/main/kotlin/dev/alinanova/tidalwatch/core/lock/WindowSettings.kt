package dev.alinanova.tidalwatch.core.lock

/**
 * How the window keeps its content to itself: [secure] blocks screenshots, and without
 * [recentsPicture] the recent apps view gets no picture of the app.
 */
data class WindowSettings(val secure: Boolean, val recentsPicture: Boolean)

/** [onLockScreen] is also true while a PIN is being set or asked for in Settings. */
fun windowSettings(lockOn: Boolean, hideOn: Boolean, onLockScreen: Boolean): WindowSettings =
    WindowSettings(
        secure = hideOn || onLockScreen,
        recentsPicture = !(lockOn || hideOn || onLockScreen),
    )
