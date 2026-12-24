package dev.alinanova.tidalwatch.backup

import android.content.Context
import android.provider.Settings

/**
 * How often the phone has started, or 0 when that cannot be read. It is for the app lock and has
 * nothing to do with backups: it is here because only this package may use the content resolver.
 */
internal fun bootCount(context: Context): Int =
    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0).coerceAtLeast(0)
