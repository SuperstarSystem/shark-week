package dev.alinanova.tidalwatch.keys

import android.security.keystore.KeyProperties

/**
 * A key that needs a strong fingerprint or face, or the phone's screen lock, for each use. With the
 * screen lock accepted, a newly added fingerprint does not make it invalid.
 */
internal class KeystoreGateKeys :
    KeystoreHmacKey(
        "tidalwatch.app-lock-gate",
        {
          setUserAuthenticationRequired(true)
          setUserAuthenticationParameters(
              0,
              KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
          )
        },
    ),
    GateKeys
