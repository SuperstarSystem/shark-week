package dev.alinanova.tidalwatch.data

import dev.alinanova.tidalwatch.core.repo.ContractCase
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.LogRepositoryContract
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment

/** The same cases as the fake runs in :core, each on a new, empty database file. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class RoomLogRepositoryContractTest(
    @Suppress("unused") private val name: String,
    private val case: ContractCase<LogRepository>,
) {
  @Test
  fun keepsTheContract() = runBlocking {
    val database = appDatabase(RuntimeEnvironment.getApplication())
    try {
      case.run(RoomLogRepository(database))
    } finally {
      database.close()
    }
  }

  companion object {
    @JvmStatic
    @Parameters(name = "{0}")
    fun cases(): List<Array<Any>> {
      val cases = LogRepositoryContract.cases
      check(cases.isNotEmpty()) { "The contract has no cases" }
      return cases.map { arrayOf(it.name, it) }
    }
  }
}
