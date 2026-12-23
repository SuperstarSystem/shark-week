package dev.alinanova.tidalwatch.keys

import dev.alinanova.tidalwatch.core.repo.ApiKeyStoreContract
import dev.alinanova.tidalwatch.core.repo.ContractCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The cases that the fake passes, on the real store with a software key. */
@RunWith(ParameterizedRobolectricTestRunner::class)
internal class EncryptedApiKeyStoreContractTest(
    private val name: String,
    private val case: ContractCase<EncryptedApiKeyStore>,
) {
  @Test
  fun keepsTheContract() = runBlocking {
    val context = RuntimeEnvironment.getApplication()
    check(!context.noBackupFilesDir.resolve(KEY_FILE_NAME).exists()) { "Not new for: $name" }
    case.run(EncryptedApiKeyStore(context, SoftwareSecretKeys(), Dispatchers.IO))
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun cases() = ApiKeyStoreContract.cases<EncryptedApiKeyStore>().map { arrayOf(it.name, it) }
  }
}
