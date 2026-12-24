package dev.alinanova.tidalwatch.data

/**
 * What is done to the bytes of a file on their way to the disk ([encode]) and back ([decode]), so
 * that the app lock plan can encrypt a file without changing who uses it.
 *
 * For bytes that are damaged, [decode] throws `BadPaddingException` (which covers the
 * `AEADBadTagException` of AES-GCM), `IllegalArgumentException` or `BufferUnderflowException`, so
 * it checks the length before it cuts the bytes up. The file then reads as if nothing had been set,
 * and the next change writes over it. Anything else it throws, such as a key that cannot be used
 * now, fails the read and leaves the file as it is. A wrong key gives the same
 * `AEADBadTagException` as damage does, so [decode] must not be given one.
 */
internal class ByteTransform(
    val encode: (ByteArray) -> ByteArray,
    val decode: (ByteArray) -> ByteArray,
) {
  companion object {
    /** The bytes go to the disk as they are. */
    val NONE = ByteTransform(encode = { it }, decode = { it })
  }
}
