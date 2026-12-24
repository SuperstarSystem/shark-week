package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory

class FakeLogRepositoryContractTest {
  @TestFactory
  fun keepsTheContract() =
      LogRepositoryContract.cases.map { case ->
        dynamicTest(case.name) { runBlocking { case.run(FakeLogRepository()) } }
      }
}
