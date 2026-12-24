package dev.alinanova.tidalwatch.remind

import android.app.Notification
import android.app.NotificationManager
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.words.ReminderTexts
import dev.alinanova.tidalwatch.words.loadOtherLanguage
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A reminder is in the app's language of the moment it is shown. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class ReminderLanguageTest {
  private val app = RuntimeEnvironment.getApplication()
  private val manager = app.getSystemService(NotificationManager::class.java)

  @Test
  fun `a language changed after the app started is the language of the next reminder`() = runTest {
    shadowOf(manager).setNotificationsEnabled(true)
    val notifier = AndroidNotifier(app).apply { createChannels() }
    val settings = FakeSettingsRepository(Settings(checkin = CheckinMode.MORE))
    val check =
        ReminderCheck(
            ReminderData(FakeLogRepository(History()), settings),
            notifier,
            ReminderTexts(app),
            Writes(CoroutineScope(StandardTestDispatcher(testScheduler))),
            now = { LocalDate.parse("2024-03-20").atTime(13, 0) },
            random = { 0.0 },
        )
    check.run()
    assertEquals("🐚 Quick check-in: any aches or moods today?" to "Tap to note them.", shown())

    loadOtherLanguage()
    settings.update { it.copy(lastCheckin = null) }
    check.run()

    assertEquals("ż🐚 Quick check-in: any aches or moods today?" to "żTap to note them.", shown())
  }

  private fun shown(): Pair<String, String> {
    val extras = shadowOf(manager).allNotifications.single().extras
    return extras.getCharSequence(Notification.EXTRA_TITLE).toString() to
        extras.getCharSequence(Notification.EXTRA_TEXT).toString()
  }
}
