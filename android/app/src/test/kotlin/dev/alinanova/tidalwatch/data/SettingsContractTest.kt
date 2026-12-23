package dev.alinanova.tidalwatch.data

import dev.alinanova.tidalwatch.core.repo.ContractCase
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepositoryContract
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The cases that the fake passes, on the real repository, each on a new and empty file. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class SettingsContractTest(
    private val name: String,
    private val case: ContractCase<SettingsRepository>,
) {
  @Test
  fun keepsTheContract() = runBlocking {
    val context = RuntimeEnvironment.getApplication()
    check(!settingsFile(context).exists()) { "Not a new file for: $name" }
    withSettingsStore(context) { case.run(DataStoreSettingsRepository(it)) }
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun cases() = SettingsRepositoryContract.cases.map { arrayOf(it.name, it) }
  }
}
