plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.android.lint) apply false
  // Applied to the root and to each module. The Android and Kotlin plugins above and below must be
  // loaded in this same block, so that it can see their classes.
  alias(libs.plugins.dependency.analysis)
  alias(libs.plugins.dependency.guard) apply false
  alias(libs.plugins.detekt) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.kotlin.jvm) apply false
  alias(libs.plugins.kover) apply false
  alias(libs.plugins.ksp) apply false
  alias(libs.plugins.room) apply false
  alias(libs.plugins.roborazzi) apply false
  alias(libs.plugins.spotless)
}

// One Spotless block for the whole build, so that no module and no build file is missed.
// The targets are each module's src folder and the named build files, never a pattern over the
// whole tree: such a tree contains what other tasks write (dependencyGuard writes
// app/dependencies), and Gradle then fails the build when it happens to run both without an order
// between them.
spotless {
  kotlin {
    target(subprojects.map { module -> module.fileTree("src") { include("**/*.kt") } })
    ktfmt(libs.versions.ktfmt.get())
  }
  kotlinGradle {
    target(buildFile, file("settings.gradle.kts"), subprojects.map { it.buildFile })
    ktfmt(libs.versions.ktfmt.get())
  }
}

// Unused and misdeclared dependencies. The default only warns, so every kind of advice is set to
// fail.
dependencyAnalysis {
  issues {
    all {
      // Dependency, plugin and module structure advice.
      onAny { severity("fail") }
      // Not covered by onAny.
      onDuplicateClassWarnings { severity("fail") }
    }
  }
  reporting { printBuildHealth(true) }
}

tasks.named("check") { dependsOn("buildHealth") }
