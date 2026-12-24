package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.Settings
import java.time.LocalDate

/**
 * The settings to keep when [file]'s are loaded over [phone]'s: the file's, but with the later of
 * the two days of the last heads-up and the last check-in. An older file, or one of the web app
 * that has no day of a check-in, would otherwise wind them back, and a reminder would be sent
 * twice.
 */
fun loadedSettings(file: Settings, phone: Settings): Settings =
    file.copy(
        lastNotified = later(file.lastNotified, phone.lastNotified),
        lastCheckin = later(file.lastCheckin, phone.lastCheckin),
    )

/** No day counts as the earliest. */
private fun later(one: LocalDate?, other: LocalDate?): LocalDate? =
    listOfNotNull(one, other).maxOrNull()
