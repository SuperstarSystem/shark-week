import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.lint)
  alias(libs.plugins.dependency.analysis)
  alias(libs.plugins.detekt)
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kover)
  `java-library`
  // Fakes of the repositories, for the tests of :core and :app. They are not part of the app.
  `java-test-fixtures`
}

// Gradle runs on JDK 21; the code is still compiled for Java 17.
java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

// :core has no toolchain, so it is compiled with JDK 21: these keep it to the Java 17 API, which is
// what the phones have, and make a newer call fail to compile instead of at run time.
tasks.withType<JavaCompile>().configureEach { options.release = 17 }

kotlin {
  compilerOptions {
    jvmTarget = JvmTarget.JVM_17
    freeCompilerArgs.add("-Xjdk-release=17")
  }
}

lint {
  warningsAsErrors = true
  abortOnError = true
  // These fire when a newer version is published, with no change in the code.
  informational += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
}

kover {
  reports { verify { rule { minBound(90) } } }
}

detekt {
  buildUponDefaultConfig = true
  config.setFrom(rootProject.files("config/detekt/detekt.yml"))
  // Every source set: the default leaves out src/debug and src/release.
  source.setFrom("src")
  // A detekt-baseline.xml is otherwise picked up by itself and hides findings.
  baseline = null
}

dependencies {
  detektPlugins(libs.compose.rules.detekt)
  // Part of the public interface: the repositories return flows.
  api(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.core)
  implementation(libs.kotlinx.serialization.json)
  testImplementation(libs.junit.jupiter.api)
  testRuntimeOnly(libs.junit.jupiter.engine)
  testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
  useJUnitPlatform()
}
