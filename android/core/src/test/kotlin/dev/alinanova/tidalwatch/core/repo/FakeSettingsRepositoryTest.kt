package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.Settings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FakeSettingsRepositoryTest {
  @Test
  fun startsWithTheDefaultsOrWithWhatItIsGiven() {
    val given = Settings(tide = false)

    assertEquals(Settings(), now(FakeSettingsRepository()))
    assertEquals(given, now(FakeSettingsRepository(given)))
  }

  @Test
  fun emitsAfterEachChange() {
    val repo = FakeSettingsRepository()
    val loaded = Settings(gear = listOf("binder"), includeNotes = true)

    val seen =
        emissions(repo.settings) {
          repo.update { it.copy(remindersOn = true) }
          repo.update { it.copy(headsUpDays = 5) }
          repo.replaceAll(loaded)
          repo.reset()
        }

    assertEquals(
        listOf(
            Settings(),
            Settings(remindersOn = true),
            Settings(remindersOn = true, headsUpDays = 5),
            loaded,
            Settings(),
        ),
        seen,
    )
  }

  @Test
  fun anUpdateThatThrowsChangesNothing() {
    val repo = FakeSettingsRepository(Settings(tide = false))

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repo.update { it.copy(headsUpDays = 8) } }
    }
    assertEquals(Settings(tide = false), now(repo))
  }

  private fun now(repo: SettingsRepository): Settings = runBlocking { repo.settings.first() }
}
