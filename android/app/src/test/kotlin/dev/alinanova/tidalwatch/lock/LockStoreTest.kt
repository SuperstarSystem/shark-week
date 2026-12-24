package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.PinRecord
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.core.lock.Wait
import dev.alinanova.tidalwatch.keys.KeystorePinHasher
import dev.alinanova.tidalwatch.keys.SoftwarePinKeys
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val RECORD =
    LockRecord(
        pin = PinRecord("c2FsdA==", 600_000, "aGFzaA=="),
        biometric = true,
        hide = false,
        tries = Tries(wrong = 2, rounds = 3, wait = Wait(120_000, Moment(7, 5_000_000_000))),
    )

private val NOTHING_ON = LockRecord(pin = null, biometric = false, hide = false, tries = Tries())

@RunWith(RobolectricTestRunner::class)
class LockStoreTest {
  private val app = RuntimeEnvironment.getApplication()
  private val file = File(app.noBackupFilesDir, LOCK_FILE_NAME)
  private val temporary = File(app.noBackupFilesDir, LOCK_TEMPORARY_FILE_NAME)
  private val store = LockStore(app, Dispatchers.Unconfined)

  @Test
  fun `with no file there is no lock`() = runTest { assertEquals(StoredLock.Absent, store.read()) }

  @Test
  fun `what is written is read back, by another process too`() = runTest {
    for (record in listOf(RECORD, NOTHING_ON, RECORD.copy(biometric = false, hide = true))) {
      store.write(record)

      assertEquals(StoredLock.Holds(record), LockStore(app, Dispatchers.Unconfined).read())
      assertTrue(file.exists())
      assertFalse(temporary.exists())
    }
  }

  private suspend fun assertUnreadable(bytes: ByteArray) {
    file.writeBytes(bytes)
    assertEquals(bytes.decodeToString(), StoredLock.Unreadable, store.read())
  }

  private suspend fun whole(): String {
    store.write(RECORD)
    return file.readText()
  }

  @Test
  fun `an empty, cut short or foreign file cannot be read`() = runTest {
    val whole = whole()

    assertUnreadable(ByteArray(0))
    for (length in 1 until whole.length) assertUnreadable(whole.take(length).encodeToByteArray())
    assertUnreadable("rubbish".encodeToByteArray())
    assertUnreadable(JSONObject(whole).put("version", 2).toString().encodeToByteArray())
  }

  @Test
  fun `a field that is missing or of the wrong kind cannot be read, and gets no default`() =
      runTest {
        val whole = whole()
        val top = JSONObject(whole)
        val paths =
            top.keys().asSequence().map { listOf(it) }.toList() +
                listOf("pin", "wait").flatMap { name ->
                  top.getJSONObject(name).keys().asSequence().map { listOf(name, it) }
                }

        for (path in paths) {
          for (value in listOf(null, "1", true, 1.5, -1)) {
            val changed = JSONObject(whole)
            val holder = path.dropLast(1).fold(changed) { json, name -> json.getJSONObject(name) }
            // Text and truth values are right for some fields: those are not wrong there.
            val kept = holder.get(path.last())
            if (value != null && value.javaClass == kept.javaClass && value != -1) continue
            holder.remove(path.last())
            value?.let { holder.put(path.last(), it) }
            assertUnreadable(changed.toString().encodeToByteArray())
          }
        }
      }

  @Test
  fun `a file that cannot be opened is not the same as none`() = runTest {
    file.mkdirs()

    assertEquals(StoredLock.Unreadable, store.read())
  }

  @Test
  fun `a write that is cut short leaves the old record`() = runTest {
    store.write(RECORD)
    val broken = LockStore(app, Dispatchers.Unconfined) { _, _ -> throw IOException("made up") }

    val failure = runCatching { broken.write(NOTHING_ON) }.exceptionOrNull()

    assertTrue("$failure", failure is IOException)
    assertEquals(StoredLock.Holds(RECORD), store.read())
    assertFalse(temporary.exists())
  }

  @Test
  fun `delete removes the file and what a cut-short write left`() = runTest {
    store.write(RECORD)
    temporary.writeText("half")

    store.delete()
    store.delete()

    assertFalse(file.exists())
    assertFalse(temporary.exists())
    assertEquals(StoredLock.Absent, store.read())
  }

  @Test
  fun `neither the PIN nor its unkeyed hash is kept or said`() = runTest {
    val pin = "83517264"
    val hasher = KeystorePinHasher(SoftwarePinKeys(), Dispatchers.Unconfined, 10)
    val record = checkNotNull(hasher.make(pin))
    val kept = LockRecord(record, biometric = false, hide = false, tries = Tries())
    store.write(kept)
    val bytes = file.readText()
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(pin.toCharArray(), Base64.getDecoder().decode(record.salt), 10, 256)
    val secrets =
        listOf(pin.encodeToByteArray(), factory.generateSecret(spec).encoded) +
            MessageDigest.getInstance("SHA-256").digest(pin.encodeToByteArray())
    val written = secrets.flatMap { secret ->
      listOf(
          secret.decodeToString(),
          Base64.getEncoder().withoutPadding().encodeToString(secret),
          secret.joinToString("") { "%02x".format(it) },
      )
    }
    val failing = LockStore(app, Dispatchers.Unconfined) { _, _ -> throw IOException("made up") }
    val failure = runCatching { failing.write(kept) }.exceptionOrNull()
    val said = listOf(bytes, "$record", "$kept", "${store.read()}", "$store", "$hasher", "$failure")

    for (text in said) {
      for (secret in written) assertFalse(text, secret in text.replace("\\/", "/"))
    }
    val again = checkNotNull(hasher.make(pin))
    assertNotEquals(record.keyedHash, again.keyedHash)
    store.write(kept.copy(pin = again))
    assertFalse(bytes.encodeToByteArray().contentEquals(file.readBytes()))
  }
}
