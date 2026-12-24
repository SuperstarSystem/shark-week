package dev.alinanova.tidalwatch.di

import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.cert.Certificate
import java.util.Collections
import java.util.Date

/**
 * An Android Keystore with nothing in it, for tests of the app as it is put together: Robolectric
 * has none, and "Delete everything" rightly fails when the key cannot be removed. Add it with
 * `Security.addProvider`, and remove it afterwards.
 */
class EmptyAndroidKeyStore : Provider("AndroidKeyStore", 1.0, "For tests") {
  init {
    put("KeyStore.AndroidKeyStore", Spi::class.java.name)
  }

  class Spi : KeyStoreSpi() {
    override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit

    override fun engineGetKey(alias: String?, password: CharArray?): Key? = null

    override fun engineDeleteEntry(alias: String?) = Unit

    override fun engineContainsAlias(alias: String?) = false

    override fun engineAliases() = Collections.emptyEnumeration<String>()

    override fun engineSize() = 0

    override fun engineIsKeyEntry(alias: String?) = false

    override fun engineIsCertificateEntry(alias: String?) = false

    override fun engineGetCertificate(alias: String?): Certificate? = null

    override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null

    override fun engineGetCertificateAlias(cert: Certificate?): String? = null

    override fun engineGetCreationDate(alias: String?): Date? = null

    override fun engineSetKeyEntry(
        alias: String?,
        key: Key?,
        password: CharArray?,
        chain: Array<out Certificate>?,
    ) = throw UnsupportedOperationException()

    override fun engineSetKeyEntry(
        alias: String?,
        key: ByteArray?,
        chain: Array<out Certificate>?,
    ) = throw UnsupportedOperationException()

    override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) =
        throw UnsupportedOperationException()

    override fun engineStore(stream: OutputStream?, password: CharArray?) =
        throw UnsupportedOperationException()
  }
}
