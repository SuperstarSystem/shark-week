package dev.alinanova.tidalwatch.core.remind

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.predict.Prediction
import dev.alinanova.tidalwatch.core.predict.inHeadsUpWindow
import java.time.LocalDate

/**
 * Whether the heads-up for [prediction] should be shown now: reminders are on, today is inside its
 * window and it has not been told about this guess. Never while a shark week is active, which the
 * web app's background check does not look at and its page does.
 */
fun headsUpDue(
    prediction: Prediction,
    history: History,
    settings: Settings,
    today: LocalDate,
): Boolean =
    prediction is Prediction.Ok &&
        settings.remindersOn &&
        settings.lastNotified != prediction.next &&
        inHeadsUpWindow(prediction, history, settings.headsUpDays, today)
