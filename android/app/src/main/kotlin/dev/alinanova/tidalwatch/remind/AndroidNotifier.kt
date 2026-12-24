package dev.alinanova.tidalwatch.remind

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.alinanova.tidalwatch.MainActivity
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.lists.Message

/**
 * The [Notifier] on the phone: one channel and one notification for each kind, so that a new one
 * takes the place of the old. A notification holds the message and nothing else, as it shows on the
 * lock screen unless the user has told Android to hide it.
 */
class AndroidNotifier(context: Context) : Notifier {
  private val app = context.applicationContext
  private val manager = app.getSystemService(NotificationManager::class.java)

  /**
   * Makes the two channels, at each start of the app: Android's settings then list them before the
   * first reminder. A channel that is there keeps what the user chose for it.
   */
  fun createChannels() {
    manager.createNotificationChannels(
        Part.entries.map { kind ->
          NotificationChannel(
                  channelOf(kind),
                  app.getString(nameOf(kind)),
                  NotificationManager.IMPORTANCE_DEFAULT,
              )
              // The words are discreet, and the user can hide them in Android's settings.
              .apply { lockscreenVisibility = Notification.VISIBILITY_PUBLIC }
        }
    )
  }

  override fun canShow(kind: Part): Boolean {
    val channel = manager.getNotificationChannel(channelOf(kind))
    return manager.areNotificationsEnabled() &&
        channel != null &&
        channel.importance != NotificationManager.IMPORTANCE_NONE
  }

  override fun show(kind: Part, message: Message): Boolean {
    // Android drops what it may not show without saying so, so it is asked first.
    if (!canShow(kind)) return false
    val notification =
        Notification.Builder(app, channelOf(kind))
            .setSmallIcon(R.drawable.ic_fin)
            .setContentTitle(message.title)
            .setContentText(message.body)
            // One line cuts the sentence short.
            .setStyle(Notification.BigTextStyle().bigText(message.body))
            // Not public, which would show it over a phone-wide "only when unlocked".
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(tapOf(kind))
            .build()
    manager.notify(idOf(kind), notification)
    return true
  }

  override fun clearAll() = manager.cancelAll()

  private fun tapOf(kind: Part): PendingIntent {
    val intent: Intent =
        when (kind) {
          Part.HEADS_UP -> MainActivity.comeForwardIntent(app)
          Part.CHECK_IN -> MainActivity.openLogIntent(app)
        }
    return PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_IMMUTABLE)
  }

  private fun channelOf(kind: Part) =
      when (kind) {
        Part.HEADS_UP -> "headsup"
        Part.CHECK_IN -> "checkins"
      }

  private fun nameOf(kind: Part) =
      when (kind) {
        Part.HEADS_UP -> R.string.channel_heads_up
        Part.CHECK_IN -> R.string.channel_check_ins
      }

  private fun idOf(kind: Part) =
      when (kind) {
        Part.HEADS_UP -> 1
        Part.CHECK_IN -> 2
      }
}
