package dev.alinanova.tidalwatch.keys

import dev.alinanova.tidalwatch.core.lock.GateAnswer
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.Mac
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class KeystoreBiometricGateTest {
  private val keys = SoftwareGateKeys()
  private val prompt = FakeBiometricPrompt()
  private var secure = true
  private var enrolled = true
  private val gate =
      KeystoreBiometricGate(prompt, keys, { secure }, { enrolled }, Dispatchers.Unconfined)

  @Test
  fun `whether it can be offered is the phone's answer`() {
    assertTrue(gate.canOffer())
    enrolled = false
    assertTrue(!gate.canOffer())
  }

  @Test
  fun `a prompt that unlocks the key proves it`() = runTest {
    assertEquals(GateAnswer.PROVEN, gate.ask(orScreenLock = false))
    assertEquals(GateAnswer.PROVEN, gate.ask(orScreenLock = true))

    assertEquals(listOf(false, true), prompt.shown)
    assertEquals(1, keys.created)
  }

  @Test
  fun `a prompt that failed or was cancelled proves nothing`() = runTest {
    prompt.answer = { null }

    assertEquals(GateAnswer.NOT_PROVEN, gate.ask(orScreenLock = false))
  }

  @Test
  fun `success without an unlocked key proves nothing`() = runTest {
    prompt.answer = { Mac.getInstance("HmacSHA256") }

    assertEquals(GateAnswer.NOT_PROVEN, gate.ask(orScreenLock = false))
  }

  @Test
  fun `with no screen lock there is nothing to ask`() = runTest {
    secure = false

    assertEquals(GateAnswer.NO_SCREEN_LOCK, gate.ask(orScreenLock = true))
    assertTrue(prompt.shown.isEmpty())
    assertEquals(0, keys.created)
  }

  @Test
  fun `an invalidated key on a secure phone is made anew and the prompt asked`() = runTest {
    gate.ask(orScreenLock = false)
    keys.invalidate()

    assertEquals(GateAnswer.PROVEN, gate.ask(orScreenLock = false))
    assertEquals(2, keys.created)
    assertEquals(2, prompt.shown.size)
  }

  @Test
  fun `a new key that is invalid too is not replaced again`() = runTest {
    keys.makes = { InvalidatedKey() }
    keys.create()

    assertEquals(GateAnswer.NOT_PROVEN, gate.ask(orScreenLock = false))
    assertEquals(2, keys.created)
    assertTrue(prompt.shown.isEmpty())
  }

  @Test
  fun `any other error proves nothing and makes no new key`() = runTest {
    gate.ask(orScreenLock = false)
    val failures =
        listOf(
            KeyStoreException("made up"),
            ProviderException("made up"),
            IllegalStateException("made up"),
            IllegalArgumentException("made up"),
            SecurityException("made up"),
        )

    for (failure in failures) {
      keys.getFailure = failure
      assertEquals(GateAnswer.NOT_PROVEN, gate.ask(orScreenLock = false))
      keys.getFailure = null
      prompt.answer = { throw failure }
      assertEquals(GateAnswer.NOT_PROVEN, gate.ask(orScreenLock = false))
      prompt.answer = { it }
    }
    assertEquals(1, keys.created)
  }

  @Test
  fun `an asker that is cancelled gets no answer`() = runTest {
    val never = CompletableDeferred<Mac?>()
    prompt.answer = { never.await() }
    var answer: GateAnswer? = null
    val asking = launch { answer = gate.ask(orScreenLock = false) }
    runCurrent()

    asking.cancelAndJoin()

    assertEquals(null, answer)
  }

  @Test
  fun `delete removes the key`() = runTest {
    gate.ask(orScreenLock = false)

    gate.delete()

    assertEquals(null, keys.get())
  }
}
