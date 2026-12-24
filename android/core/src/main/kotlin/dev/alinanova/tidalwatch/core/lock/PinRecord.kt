package dev.alinanova.tidalwatch.core.lock

/**
 * What is kept of a PIN, never the PIN itself: the random [salt], the [rounds] of the slow hash and
 * that hash [keyedHash] with a key of the phone. Salt and hash are Base64.
 */
data class PinRecord(val salt: String, val rounds: Int, val keyedHash: String) {
  override fun toString(): String = "PinRecord"
}
