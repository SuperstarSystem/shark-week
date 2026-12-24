package dev.alinanova.tidalwatch.core.lock

private val DIGITS = 0..9

/**
 * The digits of a PIN as they are typed. They cannot be seen from outside except through [read], so
 * that they are never put in a state, a log or an exception by accident.
 */
class PinEntry private constructor(private val digits: String) {
  constructor() : this("")

  val size: Int
    get() = digits.length

  val longEnough: Boolean
    get() = size >= PIN_MIN

  /** With [n], from 0 to 9, typed after the others. At [PIN_MAX] digits nothing more is taken. */
  fun digit(n: Int): PinEntry {
    require(n in DIGITS) { "Not a digit" }
    return if (size < PIN_MAX) PinEntry(digits + n) else this
  }

  fun deleted(): PinEntry = PinEntry(digits.dropLast(1))

  /** The PIN itself, for the one who checks or keeps it. */
  fun read(): String = digits

  override fun toString(): String = "PinEntry"
}
