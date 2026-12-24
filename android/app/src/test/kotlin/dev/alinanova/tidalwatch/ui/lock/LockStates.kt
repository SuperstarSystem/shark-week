package dev.alinanova.tidalwatch.ui.lock

import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState

/** Made-up states of the lock screen, for its tests. */
internal fun lockState(
    pin: Boolean = true,
    biometric: Boolean = false,
    typed: Int = 0,
    busy: Boolean = false,
    says: LockSentence? = null,
    forgot: ForgotQuestion? = null,
    readable: Boolean = true,
    restored: Boolean = false,
) = LockState(pin, biometric, typed, busy, says, forgot, readable, restored)
