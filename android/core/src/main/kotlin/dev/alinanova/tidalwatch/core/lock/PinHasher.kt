package dev.alinanova.tidalwatch.core.lock

/** The answer to a check of a PIN. */
enum class PinAnswer {
  RIGHT,
  WRONG,
  /** The phone's key could not be used, so nothing is known about the PIN. It counts as no try. */
  NOT_CHECKED,
}

/** Makes and checks what is kept of a PIN, with a key that cannot leave the phone. */
interface PinHasher {
  /** What to keep for [pin], or null when the Keystore failed. */
  suspend fun make(pin: String): PinRecord?

  suspend fun check(pin: String, record: PinRecord): PinAnswer

  /** Removes the key. Records made with it can no longer be checked. */
  suspend fun delete()
}
