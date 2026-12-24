package dev.alinanova.tidalwatch.arch

import com.lemonappdev.konsist.api.Konsist
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules of dependency (spec, section 2) over the production sources of both modules: every
 * source set that is not a test one, so src/main and also src/debug and src/release.
 */
class ArchitectureTest {
  private val files =
      Konsist.scopeFromProduction().files.map {
        SourceFile(it.path, it.packagee?.name.orEmpty(), it.text)
      }

  @Test
  fun readsTheProductionSourcesOfBothModules() {
    for (module in listOf("app", "core")) {
      val moduleFiles = files.filter { "/android/$module/src/main/" in it.path }
      assertTrue("Konsist found no files in :$module", moduleFiles.isNotEmpty())

      // Konsist reads Kotlin only, so a Java file would slip past every rule below.
      val sources = File(moduleFiles.first().path.substringBefore("/src/main/"), "src")
      val java =
          sources
              .listFiles()
              .orEmpty()
              .filterNot { it.name.startsWith("test") || it.name.startsWith("androidTest") }
              .flatMap { sourceSet -> sourceSet.walk().filter { it.extension == "java" } }
      assertTrue("The rules cannot read Java; write these in Kotlin: $java", java.isEmpty())
    }
  }

  @Test
  fun coreImportsNothingFromAndroid() {
    check(
        rule = ":core uses nothing from android.* or androidx.*",
        names = banned("android.*", "androidx.*"),
    ) {
      it.isCore || it.isUnder("$ROOT_PACKAGE.core")
    }
  }

  @Test
  fun coreReadsNoClockAndDoesNoIo() {
    val dateTypes =
        listOf("Instant", "LocalDate", "LocalDateTime", "LocalTime", "MonthDay") +
            listOf("OffsetDateTime", "OffsetTime", "Year", "YearMonth", "ZonedDateTime")
    val clocks =
        banned(
            "Clock.system*",
            "Clock.System",
            "InstantSource.system",
            "System.currentTimeMillis",
            "System.nanoTime",
            "TimeSource",
            "measureTime",
            "measureTimedValue",
            "measureTimeMillis",
            "measureNanoTime",
        ) + dateTypes.map { bannedName("$it.now") }
    val inputAndOutput =
        banned(
            "java.io",
            "java.net",
            "java.nio.channels",
            "java.nio.file",
            "java.sql",
            "javax.net",
            "kotlin.io.path",
            "kotlin.io.print*",
            "kotlin.io.read*",
            "System.in",
            "System.out",
            "System.err",
        )
    check(
        rule = ":core reads no clock and does no I/O; the date and the data are passed in",
        names = clocks + inputAndOutput + CONSOLE_CALLS,
    ) {
      it.isCore
    }
  }

  @Test
  fun uiDoesNotImportDataKeysTipsRemindOrBackup() {
    val layers = listOf("data", "keys", "tips", "remind", "backup", "lock")
    check(
        rule = "a ui package sees only :core, never data, keys, tips, remind, backup or lock",
        names = layers.map { bannedName("$ROOT_PACKAGE.$it") },
    ) {
      it.isUnder("$ROOT_PACKAGE.ui")
    }
  }

  @Test
  fun onlyTipsUsesTheNetwork() {
    check(
        rule = "only $ROOT_PACKAGE.tips may use a network class",
        names =
            banned(
                "java.net",
                "javax.net",
                "android.net.http",
                "android.webkit",
                "android.app.DownloadManager",
                "okhttp3",
                "com.anthropic",
                "io.ktor",
            ),
    ) {
      !it.isUnder("$ROOT_PACKAGE.tips")
    }
  }

  @Test
  fun onlyKeysUsesTheKeystore() {
    check(
        rule = "only $ROOT_PACKAGE.keys may use the Android Keystore",
        names = banned("android.security.keystore", "java.security.KeyStore"),
    ) {
      !it.isUnder("$ROOT_PACKAGE.keys")
    }
  }

  @Test
  fun onlyRemindUsesNotifications() {
    check(
        rule = "only $ROOT_PACKAGE.remind may post a notification",
        names = banned("android.app.Notification*", "androidx.core.app.Notification*"),
    ) {
      !it.isUnder("$ROOT_PACKAGE.remind")
    }
  }

  @Test
  fun onlyBackupTalksToDocumentProviders() {
    check(
        rule = "only $ROOT_PACKAGE.backup may use ContentResolver or DocumentsContract",
        names = PROVIDER_ACCESS,
    ) {
      !it.isUnder("$ROOT_PACKAGE.backup")
    }
  }

  @Test
  fun onlySafeLogWritesToLogcat() {
    // Android sends System.out and System.err to Logcat too.
    val toLogcat =
        banned(
            "android.util.Log",
            "System.out",
            "System.err",
            "kotlin.io.print*",
            "printStackTrace",
        )
    check(
        rule =
            "nothing writes to Logcat except $ROOT_PACKAGE.SafeLog, which takes fixed strings only",
        names = toLogcat + PRINT_CALLS,
    ) {
      !(it.packageName == ROOT_PACKAGE && it.name == "SafeLog.kt")
    }
  }

  @Test
  fun datesAreLocalDateNotDateCalendarOrCoreInstant() {
    val everywhere =
        banned(
            "java.util.Date",
            "java.util.Calendar",
            "java.util.GregorianCalendar",
            "android.icu.util.Calendar",
            "android.icu.util.GregorianCalendar",
            "java.sql.Date",
            "java.sql.Time",
            "java.sql.Timestamp",
        )
    val inCore = everywhere + banned("java.time.Instant", "kotlin.time.Instant")
    report(
        rule = "dates are LocalDate: no Date or Calendar anywhere, and no Instant in :core",
        found = files.flatMap { it.uses(if (it.isCore) inCore else everywhere) },
    )
  }

  /** Fails with one line for each use of a banned name in the files the rule covers. */
  private fun check(rule: String, names: List<BannedName>, covers: (SourceFile) -> Boolean) {
    report(rule, files.filter(covers).flatMap { it.uses(names) })
  }

  private fun report(rule: String, found: List<String>) {
    val hint = "A name inside a string counts too: if that is all it is, reword the string."
    assertTrue("Broken rule: $rule\n${found.joinToString("\n")}\n$hint", found.isEmpty())
  }
}
