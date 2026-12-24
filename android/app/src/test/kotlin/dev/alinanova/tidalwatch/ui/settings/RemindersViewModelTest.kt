package dev.alinanova.tidalwatch.ui.settings

import androidx.lifecycle.SavedStateHandle
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.FakeSettingsRepository
import dev.alinanova.tidalwatch.ui.common.Writes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val BOTH_ON = Settings(remindersOn = true, checkin = CheckinMode.MORE)

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {
  private var settings = FakeSettingsRepository()
  private val phone = FakePhone()
  private val saved = SavedStateHandle()

  @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  private fun TestScope.model(stored: Settings = Settings()): RemindersViewModel {
    settings = FakeSettingsRepository(stored)
    return again()
  }

  /** Another view model over what is kept, as after the process was ended. */
  private fun TestScope.again(): RemindersViewModel {
    val eager = UnconfinedTestDispatcher(testScheduler)
    val model = RemindersViewModel(settings, Writes(CoroutineScope(eager)), phone.allows, saved)
    backgroundScope.launch(eager) { model.state.collect {} }
    return model
  }

  private suspend fun stored() = settings.settings.first()

  private fun RemindersViewModel.shown() = state.value!!

  private fun RemindersViewModel.switch(on: Boolean) = onEvent(RemindersEvent.RemindersSet(on))

  private fun RemindersViewModel.pick(mode: CheckinMode) =
      onEvent(RemindersEvent.CheckinPicked(mode))

  private fun RemindersViewModel.answer(granted: Boolean) {
    phone.permission = granted
    onEvent(RemindersEvent.PermissionAnswered(granted))
  }

  @Test
  fun `with everything allowed, what is kept is shown, with no sentence`() = runTest {
    assertEquals(RemindersState(true, CheckinMode.MORE), model(BOTH_ON).shown())
  }

  @Test
  fun `switching on without the permission asks, and granted switches on`() = runTest {
    phone.permission = false
    val model = model()

    assertTrue(model.switch(true))
    assertFalse(stored().remindersOn)
    model.answer(true)

    assertTrue(stored().remindersOn)
    assertEquals(
        RemindersState(true, CheckinMode.OFF, ReminderSentence.REMINDERS_ON),
        model.shown(),
    )
  }

  @Test
  fun `refused, it stays off and says so`() = runTest {
    phone.permission = false
    val model = model()

    model.switch(true)
    model.answer(false)

    assertFalse(stored().remindersOn)
    assertEquals(ReminderSentence.REMINDERS_NOT_ALLOWED, model.shown().remindersSentence)
  }

  @Test
  fun `a check-in choice asks too, and each answer has its sentence`() = runTest {
    for (mode in listOf(CheckinMode.SHARK, CheckinMode.MORE)) {
      for (granted in listOf(true, false)) {
        phone.permission = false
        val model = model()

        assertTrue(model.pick(mode))
        model.answer(granted)

        val kept = if (granted) mode else CheckinMode.OFF
        assertEquals(kept, stored().checkin)
        assertEquals(kept, model.shown().checkin)
        assertEquals(
            if (granted) ReminderSentence.CHECK_INS_ON else ReminderSentence.CHECK_INS_NOT_ALLOWED,
            model.shown().checkinSentence,
        )
      }
    }
  }

  @Test
  fun `with the permission there nothing is asked`() = runTest {
    val model = model()

    assertFalse(model.switch(true))
    assertFalse(model.pick(CheckinMode.SHARK))

    assertEquals(Settings(remindersOn = true, checkin = CheckinMode.SHARK), stored())
    assertEquals(ReminderSentence.CHECK_INS_ON, model.shown().checkinSentence)
  }

  @Test
  fun `Off and switching off never ask`() = runTest {
    phone.permission = false
    val model = model(BOTH_ON)

    assertFalse(model.pick(CheckinMode.OFF))
    assertEquals(BOTH_ON.copy(checkin = CheckinMode.OFF), stored())
    assertEquals(ReminderSentence.CHECK_INS_OFF, model.shown().checkinSentence)
    assertFalse(model.switch(false))

    assertEquals(Settings(), stored())
    assertEquals(ReminderSentence.REMINDERS_OFF, model.shown().remindersSentence)
  }

  @Test
  fun `what may not reach the user is shown off and left as it was stored`() = runTest {
    phone.permission = false
    assertEquals(RemindersState(false, CheckinMode.OFF), model(BOTH_ON).shown())
    assertEquals(BOTH_ON, stored())

    phone.permission = true
    phone.headsUpChannel = false
    assertEquals(RemindersState(false, CheckinMode.MORE), model(BOTH_ON).shown())

    phone.headsUpChannel = true
    phone.checkInChannel = false
    assertEquals(RemindersState(true, CheckinMode.OFF), model(BOTH_ON).shown())
    assertEquals(BOTH_ON, stored())
  }

  @Test
  fun `allowing one does not revive the other`() = runTest {
    phone.permission = false
    val reminders = model(BOTH_ON)
    reminders.switch(true)
    reminders.answer(true)
    assertEquals(BOTH_ON.copy(checkin = CheckinMode.OFF), stored())

    phone.permission = false
    val checkIns = model(BOTH_ON)
    checkIns.pick(CheckinMode.SHARK)
    checkIns.answer(true)

    assertEquals(Settings(checkin = CheckinMode.SHARK), stored())
  }

  @Test
  fun `switching on keeps the other when it was shown on`() = runTest {
    val model = model(Settings(checkin = CheckinMode.MORE))

    model.switch(true)

    assertEquals(BOTH_ON, stored())
  }

  @Test
  fun `with only the channel off it does not ask, and says so`() = runTest {
    phone.headsUpChannel = false
    phone.checkInChannel = false
    val model = model(BOTH_ON)

    assertFalse(model.switch(true))
    assertEquals(ReminderSentence.REMINDERS_NOT_ALLOWED, model.shown().remindersSentence)
    assertFalse(model.pick(CheckinMode.SHARK))

    assertEquals(Settings(), stored())
    assertEquals(ReminderSentence.CHECK_INS_NOT_ALLOWED, model.shown().checkinSentence)
  }

  @Test
  fun `granted with the channel off is not allowed`() = runTest {
    phone.permission = false
    phone.checkInChannel = false
    val model = model()

    model.pick(CheckinMode.SHARK)
    model.answer(true)

    assertEquals(CheckinMode.OFF, stored().checkin)
    assertEquals(ReminderSentence.CHECK_INS_NOT_ALLOWED, model.shown().checkinSentence)
  }

  @Test
  fun `an answer that nothing waits for does nothing`() = runTest {
    val model = model(BOTH_ON)

    model.answer(false)

    assertEquals(BOTH_ON, stored())
    assertNull(model.shown().remindersSentence)
  }

  @Test
  fun `an answer counts once, and not after the switch was put back off`() = runTest {
    phone.permission = false
    val model = model()
    model.switch(true)
    model.switch(false)

    model.answer(true)

    assertFalse(stored().remindersOn)
  }

  @Test
  fun `the waiting choice and the sentence are in saved state`() = runTest {
    phone.permission = false
    model().pick(CheckinMode.MORE)

    again().answer(true)

    assertEquals(CheckinMode.MORE, stored().checkin)
    assertEquals(ReminderSentence.CHECK_INS_ON, again().shown().checkinSentence)
  }

  @Test
  fun `a new arrival has no sentences`() = runTest {
    val model = model()
    model.pick(CheckinMode.SHARK)
    model.switch(true)

    model.onEvent(RemindersEvent.Arrived)

    assertEquals(RemindersState(true, CheckinMode.SHARK), model.shown())
  }

  @Test
  fun `a check-in choice takes the switch's sentence away, as the web app redraws`() = runTest {
    val model = model()
    model.switch(true)

    model.pick(CheckinMode.SHARK)

    assertNull(model.shown().remindersSentence)
  }

  @Test
  fun `coming to the front reads again, and drops an untrue sentence for good`() = runTest {
    val model = model()
    model.switch(true)

    phone.headsUpChannel = false
    model.onEvent(RemindersEvent.ToFront)
    assertEquals(RemindersState(false, CheckinMode.OFF), model.shown())
    phone.headsUpChannel = true
    model.onEvent(RemindersEvent.ToFront)

    assertEquals(RemindersState(true, CheckinMode.OFF), model.shown())
    assertTrue(stored().remindersOn)
  }

  @Test
  fun `a sentence goes when what is kept changes under it`() = runTest {
    val model = model()
    model.switch(true)
    model.pick(CheckinMode.SHARK)

    settings.reset()

    assertEquals(RemindersState(false, CheckinMode.OFF), model.shown())
  }

  @Test
  fun `Notification settings opens Android's`() = runTest {
    assertFalse(model().onEvent(RemindersEvent.NotificationSettingsTapped))

    assertEquals(1, phone.opened)
  }
}
