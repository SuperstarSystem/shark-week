package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory

class FakeSettingsRepositoryContractTest {
  @TestFactory
  fun keepsTheContract() =
      SettingsRepositoryContract.cases.map { case ->
        dynamicTest(case.name) { runBlocking { case.run(FakeSettingsRepository()) } }
      }
}
