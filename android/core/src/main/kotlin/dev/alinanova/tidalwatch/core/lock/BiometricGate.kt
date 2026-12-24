package dev.alinanova.tidalwatch.core.lock

/** The answer to asking for fingerprint or face. */
enum class GateAnswer {
  PROVEN,
  NOT_PROVEN,
  /** The phone has no screen lock any more, so there is nothing to ask. */
  NO_SCREEN_LOCK,
}

/** Asks for fingerprint or face, and proves the answer with a key that needs them. */
interface BiometricGate {
  /** Whether the phone has a fingerprint or face that can be asked for. */
  fun canOffer(): Boolean

  /** Whether the phone has a screen lock that can be asked for. */
  fun hasScreenLock(): Boolean

  /** Asks now. With [orScreenLock], the phone's screen lock will do as well. */
  suspend fun ask(orScreenLock: Boolean): GateAnswer

  /** Removes the key. */
  suspend fun delete()
}
