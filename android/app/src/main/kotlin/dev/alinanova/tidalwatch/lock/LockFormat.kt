package dev.alinanova.tidalwatch.lock

import dev.alinanova.tidalwatch.core.lock.Moment
import dev.alinanova.tidalwatch.core.lock.PinRecord
import dev.alinanova.tidalwatch.core.lock.Tries
import dev.alinanova.tidalwatch.core.lock.Wait
import org.json.JSONException
import org.json.JSONObject

private const val VERSION = 1
private const val VERSION_NAME = "version"
private const val PIN = "pin"
private const val SALT = "salt"
private const val ROUNDS = "rounds"
private const val HASH = "hash"
private const val BIOMETRIC = "biometric"
private const val HIDE = "hide"
private const val WRONG = "wrong"
private const val WAIT = "wait"
private const val MILLIS = "millis"
private const val BOOT = "boot"
private const val FROM = "from"

/**
 * The lock's file: a JSON object in UTF-8 with every field there, `null` where there is nothing.
 * Unlike the other files of the app, a damaged one gets no default, as that would open the lock.
 */
internal object LockFormat {
  fun write(record: LockRecord): ByteArray =
      JSONObject()
          .put(VERSION_NAME, VERSION)
          .put(PIN, record.pin?.let(::pinJson) ?: JSONObject.NULL)
          .put(BIOMETRIC, record.biometric)
          .put(HIDE, record.hide)
          .put(WRONG, record.tries.wrong)
          .put(ROUNDS, record.tries.rounds)
          .put(WAIT, record.tries.wait?.let(::waitJson) ?: JSONObject.NULL)
          .toString()
          .encodeToByteArray()

  /** Throws [JSONException] for anything but a whole file of a known version. */
  fun read(bytes: ByteArray): LockRecord {
    val json = JSONObject(bytes.decodeToString())
    if (json.count(VERSION_NAME) != VERSION) throw JSONException("Unknown version")
    return LockRecord(
        pin = json.objectOrNull(PIN)?.let(::pin),
        biometric = json.typed<Boolean>(BIOMETRIC),
        hide = json.typed<Boolean>(HIDE),
        tries = Tries(json.count(WRONG), json.count(ROUNDS), json.objectOrNull(WAIT)?.let(::wait)),
    )
  }

  private fun pinJson(pin: PinRecord) =
      JSONObject().put(SALT, pin.salt).put(ROUNDS, pin.rounds).put(HASH, pin.keyedHash)

  private fun pin(json: JSONObject) =
      PinRecord(json.typed<String>(SALT), json.count(ROUNDS), json.typed<String>(HASH))

  private fun waitJson(wait: Wait) =
      JSONObject().put(MILLIS, wait.millis).put(BOOT, wait.from.boot).put(FROM, wait.from.millis)

  private fun wait(json: JSONObject) =
      Wait(json.time(MILLIS), Moment(json.count(BOOT), json.time(FROM)))

  /** The value as it is: the getters of `JSONObject` would turn text into numbers. */
  private inline fun <reified T : Any> JSONObject.typed(name: String): T =
      get(name) as? T ?: throw JSONException("Wrong kind of value")

  private fun JSONObject.objectOrNull(name: String): JSONObject? =
      if (get(name) == JSONObject.NULL) null else typed<JSONObject>(name)

  private fun JSONObject.count(name: String): Int =
      typed<Int>(name).also { if (it < 0) throw JSONException("Below zero") }

  /** A small number is read as an Int and a large one as a Long. */
  private fun JSONObject.time(name: String): Long {
    val value = get(name)
    val time = if (value is Int) value.toLong() else value as? Long
    return time?.takeIf { it >= 0 } ?: throw JSONException("Not a time")
  }
}
