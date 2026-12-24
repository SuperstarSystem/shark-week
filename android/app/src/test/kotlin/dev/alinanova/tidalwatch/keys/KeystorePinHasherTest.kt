package dev.alinanova.tidalwatch.keys

import dev.alinanova.tidalwatch.core.lock.PinAnswer
import dev.alinanova.tidalwatch.core.lock.PinRecord
import java.security.KeyStoreException
import java.security.ProviderException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Few rounds, so that the tests are quick. One test uses the real number. */
private const val ROUNDS = 10
private const val PIN = "49271"

class KeystorePinHasherTest {
  private val keys = SoftwarePinKeys()
  private val hasher = KeystorePinHasher(keys, Dispatchers.Unconfined, ROUNDS)

  private suspend fun made(pin: String = PIN): PinRecord = checkNotNull(hasher.make(pin))

  @Test
  fun `the right PIN is right and any other is wrong`() = runTest {
    val record = made()

    assertEquals(PinAnswer.RIGHT, hasher.check(PIN, record))
    assertEquals(PinAnswer.WRONG, hasher.check("49272", record))
    assertEquals(PinAnswer.WRONG, hasher.check("4927", record))
    assertEquals(1, keys.created)
  }

  @Test
  fun `the same PIN twice is kept differently`() = runTest {
    val first = made()
    val second = made()

    assertNotEquals(first.salt, second.salt)
    assertNotEquals(first.keyedHash, second.keyedHash)
    assertEquals(16, Base64.getDecoder().decode(first.salt).size)
    assertEquals(32, Base64.getDecoder().decode(first.keyedHash).size)
  }

  @Test
  fun `unless told otherwise the slow hash runs 600,000 rounds`() = runTest {
    val real = KeystorePinHasher(keys, Dispatchers.Unconfined)

    assertEquals(600_000, checkNotNull(real.make(PIN)).rounds)
  }

  @Test
  fun `a check uses the rounds that were stored`() = runTest {
    val record = made()
    val raised = KeystorePinHasher(keys, Dispatchers.Unconfined, ROUNDS * 2)

    assertEquals(ROUNDS, record.rounds)
    assertEquals(PinAnswer.RIGHT, raised.check(PIN, record))
    assertEquals(PinAnswer.WRONG, raised.check(PIN, record.copy(rounds = ROUNDS + 1)))
  }

  @Test
  fun `a key that is gone means not checked, and no new one is made`() = runTest {
    val record = made()
    keys.lose()

    assertEquals(PinAnswer.NOT_CHECKED, hasher.check(PIN, record))
    assertEquals(1, keys.created)
  }

  @Test
  fun `a key that was replaced never says right`() = runTest {
    val record = made()
    keys.lose()
    made("0000")

    assertEquals(PinAnswer.WRONG, hasher.check(PIN, record))
  }

  @Test
  fun `a failing Keystore means not checked, and nothing is made`() = runTest {
    val record = made()

    for (failure in listOf(KeyStoreException("made up"), ProviderException("made up"))) {
      keys.getFailure = failure
      assertEquals(PinAnswer.NOT_CHECKED, hasher.check(PIN, record))
      assertNull(hasher.make(PIN))
    }
    // A key that could not be loaded is not replaced: the old record must still be good.
    assertEquals(1, keys.created)
    keys.getFailure = null
    keys.invalidate()
    assertEquals(PinAnswer.NOT_CHECKED, hasher.check(PIN, record))
    assertNull(hasher.make(PIN))

    keys.lose()
    keys.createFailure = ProviderException("made up")
    assertNull(hasher.make(PIN))
  }

  @Test
  fun `a record that makes no sense means not checked`() = runTest {
    val record = made()
    val bad =
        listOf(
            record.copy(salt = "not base64!"),
            record.copy(salt = ""),
            record.copy(keyedHash = "not base64!"),
            record.copy(rounds = 0),
        )

    for (each in bad) assertEquals(PinAnswer.NOT_CHECKED, hasher.check(PIN, each))
  }

  @Test
  fun `delete removes the key, and says when it could not`() = runTest {
    val record = made()

    hasher.delete()

    assertEquals(PinAnswer.NOT_CHECKED, hasher.check(PIN, record))
    keys.deleteFailure = KeyStoreException("made up")
    assertThrows(KeyStoreException::class.java) {
      kotlinx.coroutines.runBlocking { hasher.delete() }
    }
  }
}
