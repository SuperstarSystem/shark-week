package dev.alinanova.tidalwatch.words

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import dev.alinanova.tidalwatch.R

/** The words of one notification. */
data class Message(val title: String, val body: String)

/** The lists a message is picked from. */
enum class ReminderKind {
  HEADS_UP,
  CHECKIN_SHARK,
  CHECKIN_OTHER,
}

/**
 * The messages of the reminders. [array] reads a string array each time it is asked, so that a
 * message is in the app's language of that moment.
 */
class ReminderTexts(private val array: (Int) -> Array<String>) {
  /**
   * Reads through the application context. Android updates its resources when the phone's language
   * or the app's own is changed, so nothing has to be made again.
   */
  constructor(context: Context) : this(context.applicationContext.resources::getStringArray)

  fun count(kind: ReminderKind): Int = array(titles(kind)).size

  fun at(kind: ReminderKind, index: Int): Message =
      Message(array(titles(kind))[index], array(bodies(kind))[index])

  @ArrayRes
  private fun titles(kind: ReminderKind) =
      when (kind) {
        ReminderKind.HEADS_UP -> R.array.heads_up_titles
        ReminderKind.CHECKIN_SHARK -> R.array.checkin_shark_titles
        ReminderKind.CHECKIN_OTHER -> R.array.checkin_other_titles
      }

  @ArrayRes
  private fun bodies(kind: ReminderKind) =
      when (kind) {
        ReminderKind.HEADS_UP -> R.array.heads_up_bodies
        ReminderKind.CHECKIN_SHARK -> R.array.checkin_shark_bodies
        ReminderKind.CHECKIN_OTHER -> R.array.checkin_other_bodies
      }
}

@Composable
fun reminderTexts(): ReminderTexts {
  val resources = LocalResources.current
  return ReminderTexts(resources::getStringArray)
}
