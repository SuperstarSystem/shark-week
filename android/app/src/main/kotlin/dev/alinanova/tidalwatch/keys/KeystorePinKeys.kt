package dev.alinanova.tidalwatch.keys

/**
 * The PIN's key. It asks for no authentication and no unlocked phone, so that removing the phone's
 * screen lock does not touch it.
 */
internal class KeystorePinKeys : KeystoreHmacKey("tidalwatch.app-lock-pin"), PinKeys
