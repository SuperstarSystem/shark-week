package dev.alinanova.tidalwatch.lock

import android.util.Log
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.PadKey
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.core.lock.WindowSettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.PrintStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLog

private const val PIN = "1234"
private const val OTHER = "56789"
private const val WRONG = "9999"
private const val SECOND = 1000L

private val OPEN_WINDOW = WindowSettings(secure = false, recentsPicture = true)

/** What the card of Settings does, over the lock and its real file. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LockCardTest {
  private val app = RuntimeEnvironment.getApplication()
  private val hasher = FakePinHasher()
  private val gate = FakeBiometricGate()
  private val mark = File(app.filesDir, LOCK_MARK_FILE_NAME)

  /** Whether the mark was there each time the lock's file was written. */
  private val markAtWrite = mutableListOf<Boolean>()
  private var now = Moment(boot = 1, millis = 1_000_000)

  private inner class Process(private val test: TestScope) {
    private val dispatcher = StandardTestDispatcher(test.testScheduler)
    val scope = CoroutineScope(dispatcher + SupervisorJob())
    var writeFails = false
    val store =
        LockStore(app, dispatcher) { from, to ->
          if (writeFails) throw IOException("made up")
          markAtWrite += mark.exists()
          check(from.renameTo(to))
        }
    val lock = AppLock(LockParts(store, hasher, gate) { now }, scope) { true }

    val card: LockCardState
      get() = lock.card.state.value

    val window: WindowSettings
      get() = lock.window.value

    fun send(vararg events: LockCardEvent) {
      for (event in events) {
        lock.card.onEvent(event)
        test.runCurrent()
      }
    }

    private fun key(key: PadKey) = send(LockCardEvent.Key(key))

    fun type(pin: String) {
      pin.forEach { key(LockEvent.Digit(it.digitToInt())) }
      key(LockEvent.Ok)
    }

    fun digits(pin: String) = pin.forEach { key(LockEvent.Digit(it.digitToInt())) }

    fun unlock() {
      PIN.forEach { lock.onEvent(LockEvent.Digit(it.digitToInt())) }
      lock.onEvent(LockEvent.Ok)
      test.runCurrent()
    }

    fun pass(millis: Long) {
      now = now.copy(millis = now.millis + millis)
      test.advanceTimeBy(millis)
      test.runCurrent()
    }

    fun leaveFor(millis: Long) {
      lock.wentAway()
      pass(millis)
      lock.cameBack()
      test.runCurrent()
    }

    suspend fun stored() = (store.read() as StoredLock.Holds).record

    suspend fun storedPin() = checkNotNull(stored().pin)
  }

  /** An app that is open, with what is asked for already set. */
  private fun test(
      pin: Boolean = false,
      biometric: Boolean = false,
      body: suspend TestScope.(Process) -> Unit,
  ) = runTest {
    val process = Process(this)
    try {
      if (pin || biometric) {
        val record = if (pin) hasher.make(PIN) else null
        process.store.write(LockRecord(record, biometric, false, Tries()))
      }
      process.lock.start(deleteFailed = false)
      runCurrent()
      if (pin) process.unlock()
      if (process.lock.phase.value != Phase.OPEN) {
        process.lock.onEvent(LockEvent.BiometricTapped)
        runCurrent()
      }
      assertEquals(Phase.OPEN, process.lock.phase.value)
      gate.asked.clear()
      process.send(LockCardEvent.Arrived)
      body(process)
    } finally {
      process.scope.cancel()
    }
  }

  @Test
  fun `the card shows what is stored and what can be offered`() = test { process ->
    assertEquals(LockCardState(biometricOffered = true), process.card)
    gate.offered = false

    process.send(LockCardEvent.ToFront)

    assertFalse(process.card.biometricOffered)
    process.send(LockCardEvent.BiometricSet(true))
    assertTrue(gate.asked.isEmpty())
    assertFalse(process.card.biometricOn)
  }

  @Test
  fun `a new PIN is typed twice, and the switch is on only once it is stored`() = test { process ->
    process.send(LockCardEvent.PinSet(true))
    assertEquals(LockSheet.NewPin(), process.card.sheet)
    assertEquals(WindowSettings(secure = true, recentsPicture = false), process.window)
    process.type("12")
    assertEquals(LockSheet.NewPin(typed = 2, says = LockSentence.TooShort), process.card.sheet)
    process.type("34")
    assertEquals(LockSheet.NewPin(again = true), process.card.sheet)
    assertFalse(process.card.pinOn)

    process.type(PIN)

    assertNull(process.card.sheet)
    assertTrue(process.card.pinOn)
    assertNotNull(process.stored().pin)
    assertEquals(WindowSettings(secure = false, recentsPicture = false), process.window)
  }

  @Test
  fun `a second entry that differs starts again from the first`() = test { process ->
    process.send(LockCardEvent.PinSet(true))
    process.type(PIN)

    process.type(OTHER)

    assertEquals(LockSheet.NewPin(says = LockSentence.NewPinsDiffer), process.card.sheet)
    process.type(OTHER)
    assertFalse(process.card.pinOn)
    process.type(OTHER)
    assertTrue(process.card.pinOn)
  }

  @Test
  fun `a PIN that cannot be kept is said, and the switch stays off`() = test { process ->
    process.send(LockCardEvent.PinSet(true))
    process.writeFails = true
    process.type(PIN)
    process.type(PIN)

    assertNull(process.card.sheet)
    assertFalse(process.card.pinOn)
    assertEquals(LockSentence.NotChecked, process.card.says)
    process.send(LockCardEvent.Arrived)
    assertNull(process.card.says)
  }

  @Test
  fun `changing and switching off the PIN ask for it, and a wrong one changes nothing`() =
      test(pin = true) { process ->
        val before = process.storedPin()
        for (event in listOf(LockCardEvent.ChangePin, LockCardEvent.PinSet(false))) {
          process.send(event)
          assertEquals(LockSheet.CurrentPin(), process.card.sheet)
          process.type(WRONG)
          assertEquals(
              LockSheet.CurrentPin(says = LockSentence.DidNotMatch),
              process.card.sheet,
          )
          process.send(LockCardEvent.Closed)
          assertNull(process.card.sheet)
          assertEquals(before, process.storedPin())
        }

        process.send(LockCardEvent.ChangePin)
        process.type(PIN)
        assertEquals(LockSheet.NewPin(), process.card.sheet)
        process.type(OTHER)
        process.type(OTHER)
        assertTrue(before != process.storedPin())

        process.send(LockCardEvent.PinSet(false))
        process.type(OTHER)
        assertNull(process.card.sheet)
        assertFalse(process.card.pinOn)
        assertNull(process.stored().pin)
        assertEquals(OPEN_WINDOW, process.window)
      }

  @Test
  fun `the count and the wait show in the sheet, and nothing is checked while it runs`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.PinSet(false))
        repeat(3) { process.type(WRONG) }
        process.send(LockCardEvent.Closed, LockCardEvent.PinSet(false))
        repeat(2) { process.type(WRONG) }

        assertEquals(
            LockSheet.CurrentPin(says = LockSentence.TooManyTries(30)),
            process.card.sheet,
        )
        process.type(PIN)
        assertNotNull(process.stored().pin)
        process.pass(10 * SECOND)
        assertEquals(LockSentence.TooManyTries(20), process.card.sheet?.says)

        process.send(LockCardEvent.Closed, LockCardEvent.ChangePin)
        assertEquals(LockSentence.TooManyTries(20), process.card.sheet?.says)
        process.pass(20 * SECOND)
        assertEquals(LockSentence.TryAgainNow, process.card.sheet?.says)
        process.type(PIN)
        assertEquals(LockSheet.NewPin(), process.card.sheet)
      }

  @Test
  fun `the sheet and the lock screen share one count`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.PinSet(false))
        repeat(3) { process.type(WRONG) }
        process.send(LockCardEvent.Closed)
        process.leaveFor(61 * SECOND)

        repeat(2) {
          WRONG.forEach { digit -> process.lock.onEvent(LockEvent.Digit(digit.digitToInt())) }
          process.lock.onEvent(LockEvent.Ok)
          runCurrent()
        }

        assertEquals(LockSentence.TooManyTries(30), process.lock.screen.value.says)
      }

  @Test
  fun `fingerprint or face on asks the prompt once, after the PIN when one is on`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.BiometricSet(true))
        assertEquals(LockSheet.CurrentPin(), process.card.sheet)
        process.type(WRONG)
        assertTrue(gate.asked.isEmpty())
        assertFalse(process.card.biometricOn)

        process.type(PIN)

        assertNull(process.card.sheet)
        assertEquals(listOf(false), gate.asked)
        assertTrue(process.card.biometricOn)
        assertTrue(process.stored().biometric)
      }

  @Test
  fun `a prompt that fails leaves the switch off and says so`() = test { process ->
    gate.answer = GateAnswer.NOT_PROVEN
    process.send(LockCardEvent.BiometricSet(true))

    assertEquals(listOf(true), gate.asked)
    assertFalse(process.card.biometricOn)
    assertNull(process.card.sheet)
    assertEquals(LockSentence.TryAgainNow, process.card.says)

    gate.answer = GateAnswer.PROVEN
    process.send(LockCardEvent.BiometricSet(true))
    assertTrue(process.card.biometricOn)
    assertNull(process.card.says)
  }

  @Test
  fun `with only fingerprint or face, the prompt comes at once and without it nothing changes`() =
      test(biometric = true) { process ->
        gate.answer = GateAnswer.NOT_PROVEN
        process.send(LockCardEvent.BiometricSet(false), LockCardEvent.PinSet(true))
        assertEquals(2, gate.asked.size)
        assertNull(process.card.sheet)
        assertEquals(LockSentence.TryAgainNow, process.card.says)
        assertTrue(process.stored().biometric)
        assertNull(process.stored().pin)

        gate.answer = GateAnswer.PROVEN
        process.send(LockCardEvent.PinSet(true))
        assertEquals(LockSheet.NewPin(), process.card.sheet)
        process.send(LockCardEvent.Closed)
        // It can be switched off when it could no longer be offered.
        gate.offered = false
        process.send(LockCardEvent.BiometricSet(false))
        assertFalse(process.card.biometricOn)
      }

  @Test
  fun `with both on, either proof does, and the prompt does not open by itself`() =
      test(pin = true, biometric = true) { process ->
        process.send(LockCardEvent.PinSet(false))
        assertEquals(LockSheet.CurrentPin(biometric = true), process.card.sheet)
        assertTrue(gate.asked.isEmpty())
        gate.answer = GateAnswer.NOT_PROVEN
        process.send(LockCardEvent.UseBiometric)
        assertEquals(LockSentence.PromptFailed, process.card.sheet?.says)
        assertNotNull(process.stored().pin)

        gate.answer = GateAnswer.PROVEN
        process.send(LockCardEvent.UseBiometric)

        assertNull(process.card.sheet)
        assertNull(process.stored().pin)
        assertTrue(process.stored().biometric)
      }

  @Test
  fun `with both on, the PIN switches fingerprint or face off without a prompt`() =
      test(pin = true, biometric = true) { process ->
        process.send(LockCardEvent.BiometricSet(false))
        process.type(PIN)

        assertTrue(gate.asked.isEmpty())
        assertFalse(process.card.biometricOn)
      }

  @Test
  fun `a phone with no screen lock switches the option off and says so in the card`() =
      test(biometric = true) { process ->
        gate.answer = GateAnswer.NO_SCREEN_LOCK
        process.send(LockCardEvent.PinSet(true))

        assertEquals(LockSentence.NoScreenLock, process.card.says)
        assertFalse(process.card.biometricOn)
        assertNull(process.card.sheet)
      }

  @Test
  fun `a short time away keeps the question for the PIN, and drops the digits`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.ChangePin)
        process.digits("12")
        process.leaveFor(SECOND)
        assertEquals(LockSheet.CurrentPin(), process.card.sheet)
      }

  @Test
  fun `leaving after the PIN was given closes the sheet, so no one else chooses the next`() =
      test(pin = true) { process ->
        val before = process.storedPin()
        process.send(LockCardEvent.ChangePin)
        process.type(PIN)
        process.type(OTHER)

        process.leaveFor(SECOND)

        assertNull(process.card.sheet)
        process.type(OTHER)
        assertEquals(before, process.storedPin())
        process.send(LockCardEvent.ChangePin)
        assertEquals(LockSheet.CurrentPin(), process.card.sheet)
      }

  @Test
  fun `leaving after fingerprint or face was given closes the sheet too`() =
      test(biometric = true) { process ->
        process.send(LockCardEvent.PinSet(true))
        assertEquals(LockSheet.NewPin(), process.card.sheet)

        process.leaveFor(SECOND)

        assertNull(process.card.sheet)
        assertNull(process.stored().pin)
      }

  @Test
  fun `leaving while the PIN is checked opens no choice of a new one`() =
      test(pin = true) { process ->
        val held = CompletableDeferred<Unit>()
        hasher.held = held
        process.send(LockCardEvent.ChangePin)
        process.type(PIN)

        process.leaveFor(SECOND)
        held.complete(Unit)
        runCurrent()

        assertNull(process.card.sheet)
      }

  @Test
  fun `a first PIN keeps its sheet through a short time away, and starts from the first entry`() =
      test { process ->
        process.send(LockCardEvent.PinSet(true))
        process.type(OTHER)
        process.digits("5")

        process.leaveFor(SECOND)

        assertEquals(LockSheet.NewPin(), process.card.sheet)
        process.type(OTHER)
        process.type(OTHER)
        assertNull(process.card.sheet)
        assertTrue(process.card.pinOn)
      }

  @Test
  fun `a new PIN that is being stored when the app is left is still stored`() =
      test(pin = true) { process ->
        val before = process.storedPin()
        process.send(LockCardEvent.ChangePin)
        process.type(PIN)
        process.type(OTHER)
        val held = CompletableDeferred<Unit>()
        hasher.heldMake = held
        process.type(OTHER)

        process.leaveFor(SECOND)
        held.complete(Unit)
        runCurrent()

        assertNull(process.card.sheet)
        assertTrue(before != process.storedPin())
      }

  @Test
  fun `locking drops the sheet and the proof`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.ChangePin)
        process.type(PIN)
        process.type(OTHER)
        val before = process.storedPin()

        process.leaveFor(61 * SECOND)

        assertNull(process.card.sheet)
        process.send(LockCardEvent.PinSet(false))
        assertNull(process.card.sheet)
        process.unlock()
        process.type(OTHER)
        assertEquals(before, process.storedPin())
        process.send(LockCardEvent.ChangePin)
        assertEquals(LockSheet.CurrentPin(), process.card.sheet)
      }

  @Test
  fun `a prompt answered within the minute still counts, and one after a lock does not`() =
      test(biometric = true) { process ->
        val held = CompletableDeferred<Unit>()
        gate.held = held
        process.send(LockCardEvent.PinSet(true))
        process.leaveFor(SECOND)
        held.complete(Unit)
        runCurrent()
        assertEquals(LockSheet.NewPin(), process.card.sheet)
        process.send(LockCardEvent.Closed)

        val late = CompletableDeferred<Unit>()
        gate.held = late
        process.send(LockCardEvent.BiometricSet(false))
        gate.held = null
        gate.answer = GateAnswer.NOT_PROVEN
        process.leaveFor(61 * SECOND)
        gate.answer = GateAnswer.PROVEN
        late.complete(Unit)
        runCurrent()

        assertTrue(process.stored().biometric)
        assertNull(process.card.sheet)
      }

  @Test
  fun `closing the sheet while a PIN is checked opens nothing after`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.PinSet(false))
        val held = CompletableDeferred<Unit>()
        hasher.held = held
        process.type(PIN)
        assertEquals(true, process.card.sheet?.busy)
        process.send(LockCardEvent.Closed)
        held.complete(Unit)
        runCurrent()

        assertNull(process.card.sheet)
        assertNotNull(process.stored().pin)
      }

  @Test
  fun `hide in recent apps reaches the window, with the lock and without`() = test { process ->
    process.send(LockCardEvent.HideSet(true))
    assertTrue(process.card.hideOn)
    assertEquals(WindowSettings(secure = true, recentsPicture = false), process.window)
    process.send(LockCardEvent.HideSet(false))
    assertEquals(OPEN_WINDOW, process.window)

    process.writeFails = true
    process.send(LockCardEvent.HideSet(true))
    assertFalse(process.card.hideOn)
  }

  @Test
  fun `after everything is deleted the card shows nothing on`() =
      test(pin = true, biometric = true) { process ->
        process.send(LockCardEvent.HideSet(true))

        process.lock.remove()

        assertEquals(LockCardState(biometricOffered = true), process.card)
        assertEquals(OPEN_WINDOW, process.window)
      }

  @Test
  fun `a gate that cannot say offers nothing`() = test { process ->
    gate.offerFailure = IllegalStateException("made up")

    assertFalse(process.lock.canOffer)
  }

  @Test
  fun `a first PIN is not stored once its sheet is closed during the save`() = test { process ->
    val slow = CompletableDeferred<Unit>()
    process.send(LockCardEvent.PinSet(true))
    process.type(PIN)
    hasher.heldMake = slow
    process.type(PIN)

    process.send(LockCardEvent.Closed)
    slow.complete(Unit)
    runCurrent()

    assertEquals(StoredLock.Absent, process.store.read())
    assertFalse(process.card.pinOn)
    assertNull(process.card.sheet)
    assertNull(process.card.says)
  }

  @Test
  fun `a changed PIN is not stored once its sheet is closed during the save`() =
      test(pin = true) { process ->
        val before = process.stored()
        val slow = CompletableDeferred<Unit>()
        process.send(LockCardEvent.ChangePin)
        process.type(PIN)
        process.type(OTHER)
        hasher.heldMake = slow
        process.type(OTHER)

        process.send(LockCardEvent.Closed)
        slow.complete(Unit)
        runCurrent()

        assertEquals(before, process.stored())
        assertNull(process.card.says)
      }

  @Test
  fun `no line of the log holds a PIN, when it is set or tried`() = test { process ->
    val pin = "48151623"
    val logged = ByteArrayOutputStream()
    ShadowLog.stream = PrintStream(logged, true)
    process.send(LockCardEvent.PinSet(true))
    process.type(pin)
    process.type(pin)
    assertTrue(process.card.pinOn)
    process.leaveFor(61 * SECOND)
    for (tried in listOf(WRONG + WRONG, pin)) {
      tried.forEach { process.lock.onEvent(LockEvent.Digit(it.digitToInt())) }
      process.lock.onEvent(LockEvent.Ok)
      runCurrent()
    }
    assertEquals(Phase.OPEN, process.lock.phase.value)

    Log.i("LockCardTest", "the log is caught")
    val lines = logged.toString()
    assertTrue("the log is caught" in lines)
    assertFalse(pin in lines)
    assertFalse(WRONG + WRONG in lines)
  }

  private fun Process.setPin() {
    send(LockCardEvent.PinSet(true))
    type(PIN)
    type(PIN)
  }

  private fun Process.removePin() {
    send(LockCardEvent.PinSet(false))
    type(PIN)
  }

  @Test
  fun `setting a lock writes the file and then the mark, switching it off the other way round`() =
      test { process ->
        process.setPin()
        assertEquals(listOf(false), markAtWrite)
        assertTrue(mark.exists())
        markAtWrite.clear()

        process.removePin()

        assertEquals(false, markAtWrite.last())
        assertFalse(mark.exists())
      }

  @Test
  fun `fingerprint or face sets the mark and takes it away too`() = test { process ->
    process.send(LockCardEvent.BiometricSet(true))
    assertTrue(mark.exists())

    process.send(LockCardEvent.BiometricSet(false))

    assertFalse(mark.exists())
  }

  @Test
  fun `a lock that could not be switched off keeps its mark`() =
      test(pin = true) { process ->
        process.send(LockCardEvent.PinSet(false))
        process.writeFails = true

        process.type(PIN)

        assertTrue(process.card.pinOn)
        assertTrue(mark.exists())
      }

  @Test
  fun `a mark that cannot be written does not stop a lock from being set`() = test { process ->
    app.filesDir.mkdirs()
    check(app.filesDir.setWritable(false))
    try {
      process.setPin()

      assertFalse(mark.exists())
      assertTrue(process.card.pinOn)
      assertNull(process.card.says)
    } finally {
      app.filesDir.setWritable(true)
    }
  }

  @Test
  fun `setting a lock takes away the sentence that the last one did not come back`() =
      test { process ->
        File(app.noBackupFilesDir, LOCK_NOTE_FILE_NAME).createNewFile()
        process.send(LockCardEvent.HideSet(true))
        assertTrue(process.lock.notRestored.first())

        process.setPin()

        assertFalse(process.lock.notRestored.first())
      }
}
