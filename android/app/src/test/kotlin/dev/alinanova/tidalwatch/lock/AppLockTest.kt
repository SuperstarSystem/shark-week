package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.PinEntry
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.core.lock.WindowSettings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

private const val PIN = "1234"
private const val WRONG = "9999"
private const val SECOND = 1000L

/** The lock itself, over its real file, with a hasher, a gate and a clock given by hand. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppLockTest {
  private val app = RuntimeEnvironment.getApplication()
  private val lockFile = File(app.noBackupFilesDir, LOCK_FILE_NAME)
  private val mark = File(app.filesDir, LOCK_MARK_FILE_NAME)
  private val note = File(app.noBackupFilesDir, LOCK_NOTE_FILE_NAME)
  private val hasher = FakePinHasher()
  private val gate = FakeBiometricGate()
  private var now = Moment(boot = 1, millis = 1_000_000)

  /** One process of the app. A second one over the same phone is another of these. */
  private inner class Process(private val test: TestScope) {
    private val dispatcher = StandardTestDispatcher(test.testScheduler)
    val scope = CoroutineScope(dispatcher + SupervisorJob())
    var writeFails = false
    val store =
        LockStore(app, dispatcher) { from, to ->
          if (writeFails) throw IOException("made up")
          check(from.renameTo(to))
        }
    var delete: suspend () -> Boolean = { true }
    var deletes = 0
    val lock: AppLock =
        AppLock(LockParts(store, hasher, gate) { now }, scope) {
          deletes++
          delete()
        }

    val state: LockState
      get() = lock.screen.value

    val phase: Phase
      get() = lock.phase.value

    fun start(deleteFailed: Boolean = false): Process {
      lock.start(deleteFailed)
      test.runCurrent()
      return this
    }

    fun send(event: LockEvent) {
      lock.onEvent(event)
      test.runCurrent()
    }

    fun type(pin: String) {
      pin.forEach { send(LockEvent.Digit(it.digitToInt())) }
      send(LockEvent.Ok)
    }

    fun pass(millis: Long) {
      now = now.copy(millis = now.millis + millis)
      test.advanceTimeBy(millis)
      test.runCurrent()
    }

    fun leaveFor(millis: Long): Boolean {
      lock.wentAway()
      pass(millis)
      val locked = lock.cameBack()
      test.runCurrent()
      return locked
    }

    suspend fun stored() = (store.read() as StoredLock.Holds).record
  }

  private fun test(body: suspend TestScope.(() -> Process) -> Unit) = runTest {
    val processes = mutableListOf<Process>()
    try {
      body { Process(this).also { processes += it } }
    } finally {
      processes.forEach { it.scope.cancel() }
    }
  }

  private suspend fun Process.keep(
      pin: Boolean = true,
      biometric: Boolean = false,
      hide: Boolean = false,
  ) = store.write(LockRecord(if (pin) hasher.make(PIN) else null, biometric, hide, Tries()))

  private fun entry(pin: String) =
      pin.fold(PinEntry()) { entry, digit -> entry.digit(digit.digitToInt()) }

  @Test
  fun `with no file the app opens, and nothing is kept to itself`() = test { process ->
    val first = process()
    assertEquals(Phase.UNKNOWN, first.phase)
    assertEquals(WindowSettings(secure = true, recentsPicture = false), first.lock.window.value)

    first.start()

    assertEquals(Phase.OPEN, first.phase)
    assertEquals(WindowSettings(secure = false, recentsPicture = true), first.lock.window.value)
    assertFalse(first.leaveFor(600 * SECOND))
    assertFalse(lockFile.exists())
  }

  @Test
  fun `a file that cannot be read keeps the app locked until it can be`() = test { process ->
    lockFile.writeText("{")
    val first = process().start()

    assertEquals(Phase.LOCKED, first.phase)
    assertEquals(LockSentence.Unreadable, first.state.says)
    assertFalse(first.state.readable)
    first.type(PIN)
    first.send(LockEvent.NoticeRead)
    first.leaveFor(SECOND)
    assertEquals(Phase.LOCKED, first.phase)
    assertEquals("{", lockFile.readText())

    check(lockFile.delete())
    first.leaveFor(SECOND)

    assertEquals(Phase.OPEN, first.phase)
  }

  @Test
  fun `more than a minute away locks, and a minute does not`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    assertEquals(Phase.LOCKED, first.phase)
    first.type(PIN)
    assertEquals(Phase.OPEN, first.phase)
    assertEquals(WindowSettings(secure = false, recentsPicture = false), first.lock.window.value)

    assertFalse(first.leaveFor(60 * SECOND))
    assertEquals(Phase.OPEN, first.phase)
    assertTrue(first.leaveFor(61 * SECOND))
    assertEquals(Phase.LOCKED, first.phase)
    assertEquals(WindowSettings(secure = true, recentsPicture = false), first.lock.window.value)
  }

  @Test
  fun `the count and the wait are there in the next process, and in full after a restart`() =
      test { process ->
        val first = process()
        first.keep()
        first.start()
        repeat(5) { first.type(WRONG) }
        assertEquals(LockSentence.TooManyTries(30), first.state.says)
        first.type(PIN)
        assertEquals(Phase.LOCKED, first.phase)
        assertEquals(0, first.state.typed)
        first.pass(10 * SECOND)
        assertEquals(LockSentence.TooManyTries(20), first.state.says)

        val second = process().start()
        assertEquals(LockSentence.TooManyTries(20), second.state.says)

        now = Moment(boot = 2, millis = 5 * SECOND)
        val third = process().start()
        assertEquals(LockSentence.TooManyTries(30), third.state.says)
        third.pass(29 * SECOND)
        assertEquals(LockSentence.TooManyTries(1), third.state.says)
        third.pass(SECOND)
        assertEquals(LockSentence.TryAgainNow, third.state.says)
        assertNull(third.stored().tries.wait)
        assertEquals(1, third.stored().tries.rounds)

        // A wait that is over stays over after another restart.
        now = Moment(boot = 3, millis = SECOND)
        val fourth = process().start()
        assertNull(fourth.state.says)
        fourth.type(PIN)
        assertEquals(Phase.OPEN, fourth.phase)
        assertEquals(Tries(), fourth.stored().tries)
      }

  @Test
  fun `a try is written down before the check, so ending the app gives none back`() =
      test { process ->
        val first = process()
        first.keep()
        first.start()
        hasher.held = CompletableDeferred()

        first.type(WRONG)

        assertTrue(first.state.busy)
        assertEquals(1, first.stored().tries.wrong)
        first.scope.cancel()
        assertEquals(1, process().start().stored().tries.wrong)
      }

  @Test
  fun `a try that cannot be written down is not checked`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    first.writeFails = true

    first.type(PIN)

    assertEquals(Phase.LOCKED, first.phase)
    assertEquals(LockSentence.NotChecked, first.state.says)
    assertEquals(0, hasher.checks)
  }

  @Test
  fun `a PIN that could not be checked uses no try and opens nothing`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    hasher.broken = true

    repeat(7) { first.type(PIN) }

    assertEquals(Phase.LOCKED, first.phase)
    assertEquals(LockSentence.NotChecked, first.state.says)
    assertEquals(Tries(), first.stored().tries)
  }

  @Test
  fun `the questions of Settings and the lock screen share the count`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    first.type(PIN)
    var last: Proving? = null
    repeat(4) {
      launch { last = first.lock.changes.provePin(entry(WRONG)) }
      runCurrent()
    }
    assertEquals(Proving.Refused(LockSentence.DidNotMatch), last)
    first.leaveFor(61 * SECOND)

    first.type(WRONG)

    assertEquals(LockSentence.TooManyTries(30), first.state.says)
  }

  @Test
  fun `fingerprint or face alone asks by itself, with the screen lock as fallback`() =
      test { process ->
        val first = process()
        first.keep(pin = false, biometric = true)
        gate.answer = GateAnswer.NOT_PROVEN
        first.start()
        assertEquals(listOf(true), gate.asked)
        assertEquals(Phase.LOCKED, first.phase)
        assertEquals(LockSentence.PromptFailed, first.state.says)

        first.leaveFor(SECOND)
        assertEquals(2, gate.asked.size)

        gate.answer = GateAnswer.PROVEN
        first.send(LockEvent.BiometricTapped)
        assertEquals(Phase.OPEN, first.phase)
      }

  @Test
  fun `with both on, the prompt has no fallback and either way opens`() = test { process ->
    val first = process()
    first.keep(biometric = true)
    gate.answer = GateAnswer.NOT_PROVEN
    first.start()
    assertEquals(listOf(false), gate.asked)
    assertEquals(Phase.LOCKED, first.phase)
    first.type(PIN)
    assertEquals(Phase.OPEN, first.phase)

    gate.answer = GateAnswer.PROVEN
    first.leaveFor(61 * SECOND)

    assertEquals(Phase.OPEN, first.phase)
    assertEquals(2, gate.asked.size)
  }

  @Test
  fun `a gate or a hasher that throws leaves the app locked`() = test { process ->
    val first = process()
    first.keep(biometric = true)
    gate.held = CompletableDeferred<Unit>().apply { completeExceptionally(RuntimeException()) }
    first.start()
    assertEquals(LockSentence.PromptFailed, first.state.says)

    hasher.held = CompletableDeferred<Unit>().apply { completeExceptionally(RuntimeException()) }
    first.type(PIN)

    assertEquals(LockSentence.NotChecked, first.state.says)
    assertEquals(Phase.LOCKED, first.phase)
  }

  @Test
  fun `leaving during the prompt is no unlock, and a proof given later counts`() = test { process ->
    val first = process()
    first.keep(pin = false, biometric = true)
    val held = CompletableDeferred<Unit>()
    gate.held = held
    first.start()

    first.lock.wentAway()
    first.pass(300 * SECOND)
    assertEquals(Phase.LOCKED, first.phase)
    held.complete(Unit)
    runCurrent()

    assertEquals(Phase.OPEN, first.phase)
    assertFalse(first.lock.cameBack())
    assertEquals(Phase.OPEN, first.phase)
  }

  @Test
  fun `with no screen lock any more the option goes off and the PIN still applies`() =
      test { process ->
        val first = process()
        first.keep(biometric = true)
        gate.answer = GateAnswer.NO_SCREEN_LOCK
        first.start()

        assertEquals(LockSentence.NoScreenLock, first.state.says)
        assertFalse(first.state.biometric)
        assertFalse(first.stored().biometric)
        first.send(LockEvent.NoticeRead)
        assertEquals(Phase.LOCKED, first.phase)
        first.type(PIN)
        assertEquals(Phase.OPEN, first.phase)
      }

  @Test
  fun `with no screen lock and no PIN, OK under the sentence opens`() = test { process ->
    val first = process()
    first.keep(pin = false, biometric = true)
    first.send(LockEvent.NoticeRead)
    gate.answer = GateAnswer.NO_SCREEN_LOCK
    first.start()
    assertEquals(Phase.LOCKED, first.phase)

    first.send(LockEvent.NoticeRead)

    assertEquals(Phase.OPEN, first.phase)
  }

  @Test
  fun `starting over opens only when everything was deleted`() = test { process ->
    val first = process()
    first.keep(biometric = true)
    gate.answer = GateAnswer.NOT_PROVEN
    first.start()
    first.send(LockEvent.DeleteConfirmed)
    first.send(LockEvent.DeleteTapped)
    first.send(LockEvent.ForgotTapped)
    first.send(LockEvent.DeleteConfirmed)
    assertEquals(0, first.deletes)
    first.send(LockEvent.KeepTrying)
    assertNull(first.state.forgot)
    first.send(LockEvent.ForgotTapped)
    first.send(LockEvent.DeleteTapped)
    first.send(LockEvent.DeleteCancelled)
    assertNull(first.state.forgot)

    for (failing in listOf<suspend () -> Boolean>({ false }, { throw IOException() })) {
      first.delete = failing
      first.send(LockEvent.ForgotTapped)
      first.send(LockEvent.DeleteTapped)
      first.send(LockEvent.DeleteConfirmed)
      assertEquals(Phase.LOCKED, first.phase)
      assertEquals(ForgotQuestion.SURE, first.state.forgot)
      assertTrue(lockFile.exists())
      first.send(LockEvent.DeleteCancelled)
    }

    first.delete = {
      first.lock.remove()
      true
    }
    first.send(LockEvent.ForgotTapped)
    first.send(LockEvent.DeleteTapped)
    first.send(LockEvent.DeleteConfirmed)

    assertEquals(Phase.OPEN, first.phase)
    assertFalse(lockFile.exists())
    assertEquals(1, hasher.deleted)
    assertEquals(1, gate.deleted)
    assertEquals(WindowSettings(secure = false, recentsPicture = true), first.lock.window.value)
  }

  @Test
  fun `a delete cut short and failed again shows the last question over the lock`() =
      test { process ->
        val first = process()
        first.keep()
        first.start(deleteFailed = true)

        assertEquals(Phase.LOCKED, first.phase)
        assertEquals(ForgotQuestion.SURE, first.state.forgot)
      }

  @Test
  fun `a change of the lock needs a proof, good once`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    val changes = first.lock.changes
    val results = mutableListOf<Boolean>()
    suspend fun tried(change: suspend () -> Boolean) {
      results.clear()
      launch { results += change() }
      runCurrent()
    }
    tried { changes.setHide(true) }
    assertEquals(listOf(false), results)
    first.type(PIN)
    tried { changes.removePin(null) }
    assertEquals(listOf(false), results)
    tried { changes.setBiometric(true, LockProof()) }
    assertEquals(listOf(false), results)
    assertNotNull(first.stored().pin)

    var proving: Proving? = null
    launch { proving = changes.provePin(entry(PIN)) }
    runCurrent()
    val proof = (proving as Proving.Proven).proof
    tried { changes.setBiometric(true, proof) }
    assertEquals(listOf(true), results)
    assertEquals(listOf(false), gate.asked)
    tried { changes.removePin(proof) }
    assertEquals(listOf(false), results)

    launch { proving = changes.proveBiometric() }
    runCurrent()
    tried { changes.removePin((proving as Proving.Proven).proof) }
    assertEquals(listOf(true), results)
    assertNull(first.stored().pin)
    assertTrue(first.stored().biometric)
    tried { changes.setHide(true) }
    assertTrue(first.stored().hide)
    assertEquals(WindowSettings(secure = true, recentsPicture = false), first.lock.window.value)
  }

  @Test
  fun `what waits for the open app runs after unlocking, once for each time the app is opened`() =
      test { process ->
        val first = process()
        first.keep()
        first.start()
        var ran = 0
        first.lock.whenOpen { ran++ }
        runCurrent()
        assertEquals(0, ran)
        first.type(PIN)
        assertEquals(1, ran)

        // A stay long enough for the process to be told that the app is gone: it is told again
        // when the app is back, and that request is the one that counts.
        first.leaveFor(61 * SECOND)
        first.lock.whenOpen { ran += 10 }
        runCurrent()
        first.leaveFor(SECOND)
        first.lock.whenOpen { ran += 100 }
        first.type(PIN)
        assertEquals(101, ran)
      }

  @Test
  fun `what waits for the open app is kept through a stay too short for the process to notice`() =
      test { process ->
        val first = process()
        first.keep()
        first.start()
        var ran = 0
        first.lock.whenOpen { ran++ }
        runCurrent()
        // Under 700 ms: ProcessLifecycleOwner says nothing, so nothing asks again.
        first.leaveFor(300)
        assertEquals(0, ran)
        first.type(PIN)
        assertEquals(1, ran)
      }

  @Test
  fun `what waits for the open app does not run while the app is off the screen`() =
      test { process ->
        val first = process()
        first.keep()
        first.start()
        first.type(PIN)
        var ran = 0
        first.lock.wentAway()
        first.lock.whenOpen { ran++ }
        runCurrent()
        assertEquals(0, ran)
        first.lock.cameBack()
        runCurrent()
        assertEquals(1, ran)
      }

  @Test
  fun `a delete that ends after the app has locked opens it`() = test { process ->
    val first = process()
    first.keep(hide = true)
    first.start()
    first.type(PIN)
    val slow = CompletableDeferred<Unit>()
    gate.heldDelete = slow
    launch { first.lock.remove() }
    runCurrent()
    assertTrue(first.leaveFor(61 * SECOND))
    assertEquals(Phase.LOCKED, first.phase)

    slow.complete(Unit)
    runCurrent()

    assertEquals(Phase.OPEN, first.phase)
    assertFalse(lockFile.exists())
    assertEquals(WindowSettings(secure = false, recentsPicture = true), first.lock.window.value)
  }

  @Test
  fun `a delete that fails after the app has locked leaves it locked`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    first.type(PIN)
    val slow = CompletableDeferred<Unit>()
    gate.heldDelete = slow
    gate.deleteFailure = IOException("made up")
    var failed = false
    launch { failed = runCatching { first.lock.remove() }.isFailure }
    runCurrent()
    first.leaveFor(61 * SECOND)

    slow.complete(Unit)
    runCurrent()

    assertTrue(failed)
    assertEquals(Phase.LOCKED, first.phase)
    assertTrue(first.state.pin)
  }

  @Test
  fun `a change asked for during a delete does not bring the file back`() = test { process ->
    val first = process()
    first.keep()
    first.start()
    first.type(PIN)
    var proving: Proving? = null
    launch { proving = first.lock.changes.provePin(entry(PIN)) }
    runCurrent()
    val proof = (proving as Proving.Proven).proof
    val slow = CompletableDeferred<Unit>()
    gate.heldDelete = slow
    launch { first.lock.remove() }
    runCurrent()
    val results = mutableListOf<Boolean>()
    launch { results += first.lock.changes.setHide(true) }
    launch { results += first.lock.changes.setPin(entry(WRONG), proof) }
    runCurrent()
    assertEquals(emptyList<Boolean>(), results)

    slow.complete(Unit)
    runCurrent()

    assertEquals(listOf(false, false), results)
    assertFalse(lockFile.exists())
    assertFalse(first.lock.card.state.value.pinOn)
  }

  /** As after the phone's own backup: the mark is back, and the lock's file is not. */
  private fun restored() {
    app.filesDir.mkdirs()
    mark.createNewFile()
  }

  /** While [block] runs, nothing can be made or removed where the mark is. */
  private fun <R> withMarkStuck(block: () -> R): R {
    app.filesDir.mkdirs()
    check(app.filesDir.setWritable(false))
    return try {
      block()
    } finally {
      app.filesDir.setWritable(true)
    }
  }

  private suspend fun Process.told() = lock.notRestored.first()

  @Test
  fun `a lock that is on with no mark gets it at the start`() = test { process ->
    val first = process()
    first.keep()
    assertFalse(mark.exists())

    first.start()

    assertTrue(mark.exists())
    assertEquals(0L, mark.length())
  }

  @Test
  fun `a mark beside a lock that is switched off goes at the start`() = test { process ->
    val first = process()
    first.keep(pin = false, hide = true)
    restored()

    first.start()

    assertEquals(Phase.OPEN, first.phase)
    assertFalse(mark.exists())
  }

  @Test
  fun `a lock file that cannot be read leaves the mark, and is treated as before`() =
      test { process ->
        lockFile.writeText("{")
        restored()

        val first = process().start()

        assertEquals(LockSentence.Unreadable, first.state.says)
        assertFalse(first.state.restored)
        assertTrue(mark.exists())
      }

  @Test
  fun `after a restore the app starts locked, and the screen lock opens it for good`() =
      test { process ->
        restored()
        gate.held = CompletableDeferred()
        val first = process().start()
        assertEquals(Phase.LOCKED, first.phase)
        assertTrue(first.state.restored)
        assertFalse(first.state.pin)
        assertFalse(first.state.biometric)
        assertEquals(WindowSettings(secure = true, recentsPicture = false), first.lock.window.value)
        assertEquals(listOf(true), gate.asked)

        gate.held?.complete(Unit)
        runCurrent()

        assertEquals(Phase.OPEN, first.phase)
        assertEquals(WindowSettings(secure = false, recentsPicture = true), first.lock.window.value)
        assertFalse(mark.exists())
        assertFalse(lockFile.exists())
        assertFalse(first.leaveFor(61 * SECOND))
        assertEquals(Phase.OPEN, process().start().phase)
      }

  @Test
  fun `after a restore a prompt that fails leaves the app locked, and it can be asked again`() =
      test { process ->
        restored()
        gate.answer = GateAnswer.NOT_PROVEN
        val first = process().start()
        assertEquals(Phase.LOCKED, first.phase)
        assertEquals(LockSentence.PromptFailed, first.state.says)
        assertTrue(mark.exists())

        gate.answer = GateAnswer.PROVEN
        first.send(LockEvent.BiometricTapped)

        assertEquals(Phase.OPEN, first.phase)
      }

  @Test
  fun `after a restore, a screen lock that cannot be asked about keeps the app locked`() =
      test { process ->
        restored()
        gate.screenLockFailure = IllegalStateException("made up")
        gate.answer = GateAnswer.NOT_PROVEN

        val first = process().start()

        assertEquals(Phase.LOCKED, first.phase)
        assertTrue(mark.exists())
      }

  @Test
  fun `a mark that cannot be removed does not keep the app shut, and asks again next time`() =
      test { process ->
        restored()
        gate.held = CompletableDeferred()
        val first = process().start()

        withMarkStuck {
          gate.held?.complete(Unit)
          runCurrent()
        }

        assertEquals(Phase.OPEN, first.phase)
        assertFalse(first.leaveFor(61 * SECOND))
        gate.held = null
        gate.answer = GateAnswer.NOT_PROVEN
        assertEquals(Phase.LOCKED, process().start().phase)
      }

  @Test
  fun `after a restore with no screen lock the app opens, and says so until OK`() =
      test { process ->
        restored()
        gate.screenLock = false

        val first = process().start()

        assertEquals(Phase.OPEN, first.phase)
        assertTrue(gate.asked.isEmpty())
        assertTrue(first.told())
        assertFalse(mark.exists())
        // It is remembered when the process ends before OK, also with a screen lock set since.
        gate.screenLock = true
        val second = process().start()
        assertEquals(Phase.OPEN, second.phase)
        assertTrue(second.told())

        second.lock.dismissNotRestored()

        assertFalse(second.told())
        assertFalse(process().start().told())
      }

  @Test
  fun `a screen lock taken away while it is asked for opens the app, with the sentence`() =
      test { process ->
        restored()
        gate.answer = GateAnswer.NO_SCREEN_LOCK

        val first = process().start()

        assertEquals(Phase.OPEN, first.phase)
        assertTrue(first.told())
        assertFalse(mark.exists())
      }

  @Test
  fun `starting over after a restore removes the mark and the sentence`() = test { process ->
    restored()
    note.createNewFile()
    gate.answer = GateAnswer.NOT_PROVEN
    val first = process()
    first.delete = {
      first.lock.remove()
      true
    }
    first.start()

    first.send(LockEvent.ForgotTapped)
    first.send(LockEvent.DeleteTapped)
    first.send(LockEvent.DeleteConfirmed)

    assertEquals(Phase.OPEN, first.phase)
    assertFalse(mark.exists())
    assertFalse(note.exists())
    assertFalse(first.told())
  }
}
