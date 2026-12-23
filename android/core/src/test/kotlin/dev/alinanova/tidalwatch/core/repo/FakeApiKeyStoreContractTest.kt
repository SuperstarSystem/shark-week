package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory

class FakeApiKeyStoreContractTest {
  @TestFactory
  fun keepsTheContract() =
      ApiKeyStoreContract.cases<FakeApiKeyStore>().map { case ->
        dynamicTest(case.name) { runBlocking { case.run(FakeApiKeyStore()) } }
      }
}
