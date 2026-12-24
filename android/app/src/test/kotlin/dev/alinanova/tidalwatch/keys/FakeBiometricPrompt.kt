package dev.alinanova.tidalwatch.keys

import javax.crypto.Mac

/** The system's prompt, answered by the test: by default the finger is the right one. */
internal class FakeBiometricPrompt : BiometricPrompting {
  /** The `orScreenLock` of every time it was shown. */
  val shown = mutableListOf<Boolean>()

  /** What comes back: the Mac that was unlocked, or null for a prompt that failed. */
  var answer: suspend (Mac) -> Mac? = { it }

  override suspend fun ask(mac: Mac, orScreenLock: Boolean): Mac? {
    shown += orScreenLock
    return answer(mac)
  }
}
