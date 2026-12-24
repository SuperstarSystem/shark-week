package dev.alinanova.tidalwatch.remind

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import dev.alinanova.tidalwatch.MainActivity
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.TidalWatchApp
import dev.alinanova.tidalwatch.words.Message
import dev.alinanova.tidalwatch.words.loadOtherLanguage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private val MESSAGE = Message("A title", "A body that says a little more than one line holds.")
private val OTHER = Message("Another title", "Another body.")

@RunWith(RobolectricTestRunner::class)
class AndroidNotifierTest {
  private val app = RuntimeEnvironment.getApplication() as TidalWatchApp
  private val manager = app.getSystemService(NotificationManager::class.java)
  private val notifier = AndroidNotifier(app)

  @After fun close() = runBlocking { app.container.close() }

  private fun shown(): List<Notification> = shadowOf(manager).allNotifications

  private fun show(kind: Part): Notification {
    assertTrue(notifier.show(kind, MESSAGE))
    return shown().single { it.channelId == channel(kind) }
  }

  private fun channel(kind: Part) = if (kind == Part.HEADS_UP) "headsup" else "checkins"

  private fun tap(notification: Notification) = shadowOf(notification.contentIntent)

  @Test
  fun `the app's start makes the two channels, shown on the lock screen`() {
    val channels = manager.notificationChannels.associateBy { it.id }

    assertEquals(setOf("headsup", "checkins"), channels.keys)
    assertEquals("Heads-up", channels.getValue("headsup").name.toString())
    assertEquals("Check-ins", channels.getValue("checkins").name.toString())
    for (made in channels.values) {
      assertEquals(NotificationManager.IMPORTANCE_DEFAULT, made.importance)
      assertEquals(Notification.VISIBILITY_PUBLIC, made.lockscreenVisibility)
    }
  }

  @Test
  fun `a start in another language renames the channels and keeps what the user chose`() {
    manager.getNotificationChannel("checkins").importance = NotificationManager.IMPORTANCE_NONE
    loadOtherLanguage()

    // What the app does at each start.
    AndroidNotifier(app).createChannels()

    val channels = manager.notificationChannels.associateBy { it.id }
    assertEquals(setOf("headsup", "checkins"), channels.keys)
    assertEquals("żHeads-up", channels.getValue("headsup").name.toString())
    assertEquals("żCheck-ins", channels.getValue("checkins").name.toString())
    assertEquals(NotificationManager.IMPORTANCE_NONE, channels.getValue("checkins").importance)
    assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channels.getValue("headsup").importance)
  }

  @Test
  fun `title and body are exactly the message, and all of the body can be read`() {
    for (kind in Part.entries) {
      val notification = show(kind)

      val extras = notification.extras
      assertEquals(MESSAGE.title, extras.getCharSequence(Notification.EXTRA_TITLE).toString())
      assertEquals(MESSAGE.body, extras.getCharSequence(Notification.EXTRA_TEXT).toString())
      assertEquals(MESSAGE.body, extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
      assertEquals(Notification.BigTextStyle::class.java.name, extras.getString("android.template"))
    }
  }

  @Test
  fun `nothing else is in a notification`() {
    for (kind in Part.entries) {
      val notification = show(kind)

      val words =
          notification.extras
              .keySet()
              // The one string Android adds: the name of the style's class.
              .filter { it != "android.template" }
              .filter { notification.extras.getCharSequence(it) != null }
      assertEquals(
          setOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT),
          words.toSet(),
      )
      assertNull(notification.tickerText)
      assertEquals(0, notification.number)
      assertNull(notification.actions)
    }
  }

  @Test
  fun `it has the fin, is private and goes away when tapped`() {
    val notification = show(Part.HEADS_UP)

    assertEquals(R.drawable.ic_fin, notification.smallIcon.resId)
    // So that the phone's "show sensitive content only when unlocked" holds for it.
    assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
    assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
  }

  @Test
  fun `a new one takes the place of the one of its kind, and leaves the other`() {
    for (kind in Part.entries) notifier.show(kind, MESSAGE)

    notifier.show(Part.CHECK_IN, OTHER)

    assertEquals(2, shown().size)
    assertEquals(
        setOf(MESSAGE.title, OTHER.title),
        shown().map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }.toSet(),
    )
  }

  @Test
  fun `both taps open the app's one activity and cannot be changed by others`() {
    for (kind in Part.entries) {
      val notification = show(kind)
      val tap = tap(notification)

      assertTrue(notification.contentIntent.isActivity)
      assertTrue(tap.flags and PendingIntent.FLAG_IMMUTABLE != 0)
      assertEquals(ComponentName(app, MainActivity::class.java), tap.savedIntent.component)
      assertNull(tap.savedIntent.data)
    }
  }

  @Test
  fun `a heads-up is tapped like the launcher's icon`() {
    val intent = tap(show(Part.HEADS_UP)).savedIntent

    assertEquals(Intent.ACTION_MAIN, intent.action)
    assertEquals(setOf(Intent.CATEGORY_LAUNCHER), intent.categories)
    assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags)
    assertNull(intent.extras)
  }

  @Test
  fun `only a check-in asks for Log, with one flag, and Android tells the two taps apart`() {
    val headsUp = show(Part.HEADS_UP)
    val checkIn = show(Part.CHECK_IN)
    val intent = tap(checkIn).savedIntent

    val flag = intent.extras!!.keySet().single()
    assertTrue(intent.getBooleanExtra(flag, false))
    assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    assertTrue(intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
    // Extras do not count here, so a difference in them alone would not be enough.
    assertFalse(intent.filterEquals(tap(headsUp).savedIntent))
    assertNotEquals(headsUp.contentIntent, checkIn.contentIntent)
  }

  @Test
  fun `without the permission nothing is shown`() {
    shadowOf(manager).setNotificationsEnabled(false)

    for (kind in Part.entries) {
      assertFalse(notifier.canShow(kind))
      assertFalse(notifier.show(kind, MESSAGE))
    }
    assertEquals(emptyList<Notification>(), shown())
  }

  @Test
  fun `a kind whose channel is off is not shown, and the other one is`() {
    manager.getNotificationChannel("checkins").importance = NotificationManager.IMPORTANCE_NONE

    assertFalse(notifier.canShow(Part.CHECK_IN))
    assertFalse(notifier.show(Part.CHECK_IN, MESSAGE))
    assertTrue(notifier.show(Part.HEADS_UP, MESSAGE))
    assertEquals(1, shown().size)
  }

  @Test
  fun `a kind with no channel is not shown`() {
    manager.deleteNotificationChannel("headsup")

    assertFalse(notifier.canShow(Part.HEADS_UP))
    assertFalse(notifier.show(Part.HEADS_UP, MESSAGE))
  }

  @Test
  fun `all allowed, both kinds can show`() {
    for (kind in Part.entries) assertTrue(notifier.canShow(kind))
  }

  @Test
  fun `clearing takes away everything shown`() {
    for (kind in Part.entries) notifier.show(kind, MESSAGE)

    notifier.clearAll()

    assertEquals(emptyList<Notification>(), shown())
  }
}
