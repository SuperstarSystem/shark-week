package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.model.TipsModel
import java.time.LocalDate
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Every setting away from its default. */
private val EVERY =
    Settings(
        headsUpDays = 6,
        remindersOn = true,
        lastNotified = LocalDate.parse("2026-03-01"),
        checkin = CheckinMode.MORE,
        lastCheckin = LocalDate.parse("2026-02-28"),
        gear = listOf("tape", "binder"),
        customGear = listOf("a \"thing\"\nof two lines 🌊"),
        customSymptoms = listOf("tired", "achy"),
        tipsModel = TipsModel.HAIKU,
        includeNotes = true,
        tipsOnOpen = true,
        theme = ThemeName.KELP,
        tide = false,
    )

/** What every [SettingsRepository] must do. */
object SettingsRepositoryContract {
  val cases: List<ContractCase<SettingsRepository>> =
      listOf(
          ContractCase("a new repository holds the defaults") { repo ->
            repo.settings.await(Settings())
          },
          ContractCase("update changes the current settings") { repo ->
            repo.update { it.copy(remindersOn = true) }
            repo.update { it.copy(headsUpDays = 5) }
            repo.settings.await(Settings(remindersOn = true, headsUpDays = 5))
          },
          ContractCase("replaceAll keeps every setting") { repo ->
            repo.replaceAll(EVERY)
            repo.settings.await(EVERY)
          },
          ContractCase("replaceAll leaves nothing of what was there") { repo ->
            repo.replaceAll(EVERY)
            repo.settings.await(EVERY)
            repo.replaceAll(Settings(remindersOn = true))
            repo.settings.await(Settings(remindersOn = true))
          },
          ContractCase("reset puts every setting back") { repo ->
            repo.replaceAll(EVERY)
            repo.settings.await(EVERY)
            repo.reset()
            repo.settings.await(Settings())
          },
          ContractCase("an update that throws changes nothing") { repo ->
            repo.replaceAll(EVERY)
            val thrown = "made up"
            val failure = runCatching { repo.update { error(thrown) } }.exceptionOrNull()
            check(failure?.message == thrown) { "Expected what was thrown, got $failure" }
            // A further change shows what was there before it.
            repo.update { it.copy(tide = true) }
            repo.settings.await(EVERY.copy(tide = true))
          },
          ContractCase("a collector sees a change made while it collects") { repo ->
            coroutineScope {
              val seen = MutableStateFlow<Settings?>(null)
              val collecting = launch { repo.settings.collect { seen.value = it } }
              seen.filterNotNull().await(Settings())
              repo.update { it.copy(tide = false) }
              seen.filterNotNull().await(Settings(tide = false))
              collecting.cancel()
            }
          },
      )
}
