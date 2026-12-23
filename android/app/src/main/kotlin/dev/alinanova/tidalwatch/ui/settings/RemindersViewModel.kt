package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The choice that waits for the answer to Android's question: [PHONE], or a check-in's key. */
private const val WAITING = "reminders.waiting"
private const val PHONE = "phone"
private const val PHONE_SENTENCE = "reminders.sentence"
private const val CHECK_IN_SENTENCE = "reminders.checkInSentence"

/** What the reminder settings ask of the phone. `di` gives these: screens know no more of it. */
class PhoneAllows(
    /** Whether a heads-up would reach the user. */
    val headsUp: () -> Boolean,
    /** Whether a check-in would reach the user. */
    val checkIn: () -> Boolean,
    /** Whether the app has Android's permission to notify. */
    val permission: () -> Boolean,
    /** Opens Android's notification settings for this app. */
    val openSettings: () -> Unit,
)

/** What is said after a change, in place of that setting's note. */
enum class ReminderSentence(val words: Int) {
  REMINDERS_OFF(R.string.reminders_off),
  REMINDERS_NOT_ALLOWED(R.string.reminders_not_allowed),
  REMINDERS_ON(R.string.reminders_on),
  CHECK_INS_OFF(R.string.check_ins_off),
  CHECK_INS_NOT_ALLOWED(R.string.check_ins_not_allowed),
  CHECK_INS_ON(R.string.check_ins_on),
}

/** What the reminder settings show, which is off for whatever may not reach the user. */
data class RemindersState(
    val remindersOn: Boolean,
    val checkin: CheckinMode,
    val remindersSentence: ReminderSentence? = null,
    val checkinSentence: ReminderSentence? = null,
)

sealed interface RemindersEvent {
  /** The settings are drawn anew, not merely again after a rotation: old sentences go. */
  data object Arrived : RemindersEvent

  /** Settings came to the front, perhaps from Android's settings. */
  data object ToFront : RemindersEvent

  /** The "Phone reminders" switch. */
  data class RemindersSet(val on: Boolean) : RemindersEvent

  data class CheckinPicked(val mode: CheckinMode) : RemindersEvent

  /** The answer to Android's question. */
  data class PermissionAnswered(val granted: Boolean) : RemindersEvent

  /** "Notification settings". */
  data object NotificationSettingsTapped : RemindersEvent
}

private data class Reach(val headsUp: Boolean, val checkIn: Boolean)

private fun PhoneAllows.read() = Reach(headsUp(), checkIn())

/** Whether what [mode] stands for would reach the user: null is "Phone reminders". */
private fun PhoneAllows.reaches(mode: CheckinMode?) = if (mode == null) headsUp() else checkIn()

/** The reminders in the web app's "Heads-up" card: `setNotify` and `setCheckin`. */
class RemindersViewModel(
    private val settings: SettingsRepository,
    private val writes: Writes,
    private val allows: PhoneAllows,
    private val saved: SavedStateHandle,
) : ViewModel() {
  private val reach = MutableStateFlow(allows.read())

  /** Null until the repository has answered. */
  val state: StateFlow<RemindersState?> =
      combine(
              settings.settings,
              reach,
              saved.getStateFlow<String?>(PHONE_SENTENCE, null),
              saved.getStateFlow<String?>(CHECK_IN_SENTENCE, null),
          ) { chosen, reached, phone, checkIn ->
            val shown = shown(chosen, reached)
            // A sentence that is no longer true is not shown.
            shown.copy(
                remindersSentence = sentence(phone)?.takeIf { it.fits(shown) },
                checkinSentence = sentence(checkIn)?.takeIf { it.fits(shown) },
            )
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  /** True when the screen is to ask Android for the permission now. */
  fun onEvent(event: RemindersEvent): Boolean {
    var ask = false
    when (event) {
      RemindersEvent.Arrived -> {
        saved[PHONE_SENTENCE] = null
        saved[CHECK_IN_SENTENCE] = null
      }
      RemindersEvent.ToFront -> readAgain()
      is RemindersEvent.RemindersSet -> if (event.on) ask = switchOn(null) else switchOff(null)
      is RemindersEvent.CheckinPicked ->
          if (event.mode == CheckinMode.OFF) switchOff(event.mode) else ask = switchOn(event.mode)
      is RemindersEvent.PermissionAnswered -> answered(event.granted)
      RemindersEvent.NotificationSettingsTapped -> allows.openSettings()
    }
    return ask
  }

  /** [mode] is the check-in choice to switch on; null stands for "Phone reminders". */
  private fun switchOn(mode: CheckinMode?): Boolean {
    saved.remove<String>(WAITING)
    keepOtherAsShown(mode)
    val ask = !allows.permission()
    if (ask) saved[WAITING] = mode?.key ?: PHONE else settle(mode, allows.reaches(mode))
    return ask
  }

  private fun switchOff(mode: CheckinMode?) {
    saved.remove<String>(WAITING)
    if (mode == null) {
      say(mode, ReminderSentence.REMINDERS_OFF) { it.copy(remindersOn = false) }
    } else {
      say(mode, ReminderSentence.CHECK_INS_OFF) { it.copy(checkin = CheckinMode.OFF) }
    }
  }

  /**
   * Before one is switched on, the other is stored as it is shown, so that allowing notifications
   * does not quietly revive it. What may reach the user is read now, ahead of any answer.
   */
  private fun keepOtherAsShown(mode: CheckinMode?) {
    if (mode == null) {
      if (!allows.checkIn()) save { it.copy(checkin = CheckinMode.OFF) }
    } else if (!allows.headsUp()) {
      save { it.copy(remindersOn = false) }
    }
  }

  private fun answered(granted: Boolean) {
    val waiting = saved.remove<String>(WAITING) ?: return
    readAgain()
    val mode = CheckinMode.fromKey(waiting)
    settle(mode, granted && allows.reaches(mode))
  }

  private fun settle(mode: CheckinMode?, allowed: Boolean) {
    if (mode == null) {
      val sentence =
          if (allowed) ReminderSentence.REMINDERS_ON else ReminderSentence.REMINDERS_NOT_ALLOWED
      say(mode, sentence) { it.copy(remindersOn = allowed) }
    } else {
      val sentence =
          if (allowed) ReminderSentence.CHECK_INS_ON else ReminderSentence.CHECK_INS_NOT_ALLOWED
      say(mode, sentence) { it.copy(checkin = if (allowed) mode else CheckinMode.OFF) }
    }
  }

  private fun save(change: (Settings) -> Settings) = writes.write { settings.update(change) }

  /** Saves, and then says so: the sentence is about what is stored. */
  private fun say(mode: CheckinMode?, sentence: ReminderSentence, change: (Settings) -> Settings) {
    val written = save(change)
    viewModelScope.launch {
      written.join()
      if (mode == null) {
        saved[PHONE_SENTENCE] = sentence.name
      } else {
        saved[CHECK_IN_SENTENCE] = sentence.name
        // The web app draws the card anew after a check-in choice.
        saved[PHONE_SENTENCE] = null
      }
    }
  }

  /** Reads what may reach the user, and drops for good a sentence that this makes untrue. */
  private fun readAgain() {
    reach.value = allows.read()
    viewModelScope.launch {
      val shown = shown(settings.settings.first(), reach.value)
      for (key in listOf(PHONE_SENTENCE, CHECK_IN_SENTENCE)) {
        if (sentence(saved[key])?.fits(shown) == false) saved[key] = null
      }
    }
  }
}

private fun shown(chosen: Settings, reach: Reach) =
    RemindersState(
        remindersOn = chosen.remindersOn && reach.headsUp,
        checkin = if (reach.checkIn) chosen.checkin else CheckinMode.OFF,
    )

private fun sentence(name: String?) = ReminderSentence.entries.firstOrNull { it.name == name }

private fun ReminderSentence.fits(shown: RemindersState) =
    when (this) {
      ReminderSentence.REMINDERS_ON -> shown.remindersOn
      ReminderSentence.REMINDERS_OFF,
      ReminderSentence.REMINDERS_NOT_ALLOWED -> !shown.remindersOn
      ReminderSentence.CHECK_INS_ON -> shown.checkin != CheckinMode.OFF
      ReminderSentence.CHECK_INS_OFF,
      ReminderSentence.CHECK_INS_NOT_ALLOWED -> shown.checkin == CheckinMode.OFF
    }
