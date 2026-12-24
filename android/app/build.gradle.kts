import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.dependency.analysis)
  alias(libs.plugins.dependency.guard)
  alias(libs.plugins.detekt)
  alias(libs.plugins.kover)
  alias(libs.plugins.ksp)
  alias(libs.plugins.room)
  alias(libs.plugins.roborazzi)
}

// The app's version, MAJOR.MINOR.PATCH, set by hand here alone. versionCode is worked out from it.
val appVersion = "0.1.0"

/** The version scheme. An object, so that a task can use it under the configuration cache. */
object Versions {
  private val form = Regex("""(0|[1-9]\d{0,4})\.(0|[1-9]\d?)\.(0|[1-9]\d?)""")

  /** major * 10000 + minor * 100 + patch, which only goes up as the version does. */
  fun codeOf(name: String): Int {
    val code =
        form.matchEntire(name)?.destructured?.let { (major, minor, patch) ->
          major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
        }
    require(code != null && code > 0) {
      "\"$name\" is not a version: it must be MAJOR.MINOR.PATCH with no leading zeros, " +
          "minor and patch up to 99, and above 0.0.0."
    }
    return code
  }

  /** What is wrong with releasing [versionName] given the repository's v* [tags], or null. */
  fun releaseProblem(versionName: String, tags: List<String>): String? {
    val code = codeOf(versionName)
    val tag = "v$versionName"
    if (tag in tags) return "The tag $tag exists already: raise appVersion in app/build.gradle.kts."
    for (other in tags) {
      val otherCode =
          runCatching { codeOf(other.removePrefix("v")) }.getOrNull()
              ?: return "The tag $other is not vMAJOR.MINOR.PATCH, so it cannot be compared."
      if (otherCode >= code) {
        return "The tag $other is not below $versionName: versionCode only goes up."
      }
    }
    return null
  }

  /** Below 1.0.0 the app is an alpha. The name and the tag never say so; the release title does. */
  fun isPreRelease(versionName: String): Boolean = codeOf(versionName) < 10_000

  fun releaseTitle(versionName: String): String =
      if (isPreRelease(versionName)) "Tidal Watch $versionName (alpha)"
      else "Tidal Watch $versionName"
}

android {
  namespace = "dev.alinanova.tidalwatch"
  compileSdk {
    // The minor level is named: it picks platform android-37.1.
    version =
        release(37) {
          minorApiLevel = 1
        }
  }

  defaultConfig {
    applicationId = "dev.alinanova.tidalwatch"
    minSdk = 36
    targetSdk = 37
    versionCode = Versions.codeOf(appVersion)
    versionName = appVersion
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".debug"
      // Android's two made-up languages, accented and right to left English, to see how the screens
      // hold up with no translation. Never in the release build: ManifestTest and the gate below.
      isPseudoLocalesEnabled = true
    }
    // The app as it is released. It has no signing config, so its APK stays unsigned.
    release {
      isDebuggable = false
      // Shrinks the code and the resources. The app's own rules are in src/main/keepRules.
      optimization { enable = true }
    }
    // The release build in every setting, under an ID and a name of its own, so that it can be
    // installed beside the real app and is never in its way. Signed with this machine's debug key.
    create("preview") {
      initWith(getByName("release"))
      applicationIdSuffix = ".preview"
      versionNameSuffix = "-preview"
      signingConfig = signingConfigs.getByName("debug")
      isProfileable = false
    }
  }

  // The list of libraries that Google Play reads. The app is not on the Play Store, so neither the
  // APK nor a bundle carries it.
  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  // Writes the list of the shipped languages, the values folders, for Android's own per-app
  // language setting. res/resources.properties names the language of the plain values folder.
  androidResources { generateLocaleConfig = true }

  buildFeatures {
    compose = true
  }

  // Another of the shipped languages can be chosen at any time, in Android's per-app language
  // setting, and its words must already be on the phone: the app downloads nothing.
  // So a bundle does not split them off.
  bundle { language { enableSplit = false } }

  // A unit test reads the debug app's assets, which is where the migration tests look for the
  // exported schemas. The release app does not get them.
  sourceSets { getByName("debug") { assets.directories.add("schemas") } }

  // Robolectric reads the app's merged resources and manifest.
  testOptions { unitTests { isIncludeAndroidResources = true } }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  lint {
    warningsAsErrors = true
    abortOnError = true
    // These fire when a newer version is published, with no change in the code.
    informational +=
        setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
  }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

// Room writes the schema of each version here. The files are committed.
room3 { schemaDirectory("$projectDir/schemas") }

// The debug assets take the schemas, so they are merged after Room has written them. Without this a
// new version's file is missing from the tests of the first run.
tasks.named { it == "mergeDebugAssets" }.configureEach { mustRunAfter("copyRoomSchemas") }

detekt {
  buildUponDefaultConfig = true
  config.setFrom(rootProject.files("config/detekt/detekt.yml"))
  // Every source set: the default leaves out src/debug and src/release.
  source.setFrom("src")
  // A detekt-baseline.xml is otherwise picked up by itself and hides findings.
  baseline = null
}

kover {
  reports {
    filters {
      excludes {
        // Screens are proved by screenshot tests, so composables do not count as lines to cover.
        annotatedBy("androidx.compose.runtime.Composable")
        // Only the Android system can start an activity, so no unit test reaches its lines.
        classes("dev.alinanova.tidalwatch.MainActivity")
        // Generated by the Android Gradle Plugin, not written by hand.
        classes("dev.alinanova.tidalwatch.BuildConfig")
        classes("dev.alinanova.tidalwatch.R", "dev.alinanova.tidalwatch.R\$*")
        // Generated by the Compose compiler, one for each file that has composable lambdas.
        classes("*.ComposableSingletons\$*")
        // Generated by Room, one for the database and one for each DAO. detekt's ClassNaming rule
        // keeps underscores out of the names of classes written by hand.
        classes("dev.alinanova.tidalwatch.data.*_Impl", "dev.alinanova.tidalwatch.data.*_Impl\$*")
      }
    }
    // The floor is set on the debug variant alone, the one with unit tests. Rules outside this
    // block would also apply to the "total" report, which counts release classes that no test runs.
    variant("debug") { verify { rule { minBound(70) } } }
  }
}

// Plain koverVerify, which check runs, reports on the "total" variant and has no rule of its own
// here. This makes it apply the debug floor.
tasks.named { it == "koverVerify" }.configureEach { dependsOn("koverVerifyDebug") }

tasks.withType<Test>().configureEach {
  // The screens' tests keep about 500 MB alive by the end of a full run, which is all that Gradle
  // gives them by itself, and the tall pictures need more on top.
  maxHeapSize = "2g"
  // Anthropic's library takes its logging from this unless told otherwise: the tests run with it
  // on,
  // so that they show it is told.
  environment("ANTHROPIC_LOG", "debug")
  // A test reads the versions that ship from the dependency list. dependencyGuard checks or writes
  // that file, so the tests come after it.
  mustRunAfter("dependencyGuard", "dependencyGuardBaseline")
  inputs
      .file(layout.projectDirectory.file("dependencies/releaseRuntimeClasspath.txt"))
      .withPropertyName("shippedLibraries")
      .withPathSensitivity(PathSensitivity.RELATIVE)
  // A test compares the headers that leave with the table in this file.
  inputs
      .file(rootProject.file("CONSTRAINTS.md"))
      .withPropertyName("constraints")
      .withPathSensitivity(PathSensitivity.RELATIVE)
}

// The committed pictures of the screenshot tests. "mise run screenshots" records them again.
roborazzi { outputDir = layout.projectDirectory.dir("src/test/screenshots") }

/**
 * Tells ManifestTest whether a setting, the made-up languages or shrinking, is on in a build type.
 */
abstract class SettingArgument : CommandLineArgumentProvider {
  @get:Input abstract val setting: Property<String>

  @get:Input abstract val buildType: Property<String>

  @get:Input abstract val enabled: Property<Boolean>

  override fun asArguments() = listOf("-D${setting.get()}.${buildType.get()}=${enabled.get()}")
}

/** Hands ManifestTest one build type's merged manifest, and makes the test task depend on it. */
abstract class MergedManifestArgument : CommandLineArgumentProvider {
  @get:Input abstract val buildType: Property<String>

  @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val manifest: RegularFileProperty

  override fun asArguments() =
      listOf("-DmergedManifest.${buildType.get()}=" + manifest.get().asFile.absolutePath)
}

// Only the debug build has unit tests, so its task checks the manifest of every build type.
androidComponents {
  onVariants { variant ->
    val variantName = variant.name
    val mergedManifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
    val pseudoLocales = variant.pseudoLocalesEnabled
    val shrunk = variant.isMinifyEnabled
    tasks.withType<Test>().configureEach {
      if (name == "testDebugUnitTest") {
        val shrinking = objects.newInstance<SettingArgument>()
        shrinking.setting.set("shrunk")
        shrinking.buildType.set(variantName)
        shrinking.enabled.set(shrunk)
        jvmArgumentProviders.add(shrinking)
        val languages = objects.newInstance<SettingArgument>()
        languages.setting.set("pseudoLocales")
        languages.buildType.set(variantName)
        languages.enabled.set(pseudoLocales)
        jvmArgumentProviders.add(languages)
        val argument = objects.newInstance<MergedManifestArgument>()
        argument.buildType.set(variantName)
        argument.manifest.set(mergedManifest)
        jvmArgumentProviders.add(argument)
      }
    }
  }
}

// VersionTest cannot call the build script, so the script runs its own functions over these cases
// and hands the answers to the tests. The test says what each answer must be.
tasks.withType<Test>().configureEach {
  val names =
      listOf(appVersion, "0.0.1", "0.1.0", "0.1.99", "0.2.0", "1.0.0", "1.2.3", "12.34.56") +
          listOf("0.0.0", "1.0", "1.0.0.0", "v1.0.0", "1.0.0-preview", "01.0.0", "1.02.0") +
          listOf("1.0.03", "1.100.0", "1.0.100", "-1.0.0", "")
  for (name in names) {
    val answer = runCatching { Versions.codeOf(name).toString() }.getOrDefault("refused")
    systemProperty("versionCodeOf:$name", answer)
  }
  // The versionName and the v* tags of the repository.
  val releaseCases =
      listOf(
          "0.2.0;",
          "0.2.0;v0.1.0",
          "0.10.0;v0.9.0,v0.1.5",
          "0.2.0;v0.2.0",
          "0.2.0;v0.3.0",
          "0.2.0;v0.1.0,v1.0.0",
          "0.2.0;vnext",
          "0.2.0;v0.1",
      )
  for (case in releaseCases) {
    val (name, others) = case.split(";")
    val tags = others.split(",").filter { it.isNotEmpty() }
    systemProperty("releaseProblem:$case", Versions.releaseProblem(name, tags) ?: "none")
  }
  for (name in listOf("0.1.0", "0.10.3", "1.0.0", "12.0.1")) {
    systemProperty("isPreRelease:$name", Versions.isPreRelease(name).toString())
    systemProperty("releaseTitle:$name", Versions.releaseTitle(name))
  }
}

// WorkflowsTest reads the GitHub workflows, which are outside the Gradle build.
tasks.withType<Test>().configureEach {
  inputs
      .files(rootProject.fileTree("../.github/workflows"))
      .withPropertyName("workflows")
      .withPathSensitivity(PathSensitivity.RELATIVE)
}

/** Fails unless this version is new and above every tag; says what the release is called. */
abstract class CheckReleaseVersion : DefaultTask() {
  @get:Input abstract val versionName: Property<String>

  /** What "git tag --list v*" prints. */
  @get:Input abstract val tags: Property<String>

  /** A file to append the answers to, such as the workflow's $GITHUB_OUTPUT. */
  @get:Input @get:Optional abstract val outputFile: Property<String>

  @TaskAction
  fun check() {
    val name = versionName.get()
    val others = tags.get().lines().filter { it.isNotBlank() }
    Versions.releaseProblem(name, others)?.let { throw GradleException(it) }
    outputFile.orNull?.let {
      File(it)
          .appendText(
              "version=$name\ntag=v$name\nprerelease=${Versions.isPreRelease(name)}\n" +
                  "title=${Versions.releaseTitle(name)}\n"
          )
    }
  }
}

// For the release workflow and pull requests into release:
// ./gradlew :app:checkReleaseVersion [-PreleaseOutput=<file>]
tasks.register<CheckReleaseVersion>("checkReleaseVersion") {
  versionName.set(appVersion)
  tags.set(providers.exec { commandLine("git", "tag", "--list", "v*") }.standardOutput.asText)
  outputFile.set(providers.gradleProperty("releaseOutput"))
}

// ArchitectureTest reads the production sources of both modules from disk. Declared as inputs, a
// change there re-runs the tests even when the compiled classes come out the same.
tasks.withType<Test>().configureEach {
  for (module in listOf(project, project(":core"))) {
    inputs
        .files(module.fileTree("src") { exclude("test*/**", "androidTest*/**") })
        .withPropertyName("${module.name}ProductionSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
  }
}

// CaptureCallsTest reads the test sources of :core, which are not :app's own and so are no input of
// its test task: a change there alone must still run the guard again.
tasks.withType<Test>().configureEach {
  inputs
      .files(project(":core").fileTree("src") { include("test*/**", "androidTest*/**") })
      .withPropertyName("coreTestSources")
      .withPathSensitivity(PathSensitivity.RELATIVE)
}

// What ships in the release app, as a committed list: app/dependencies/releaseRuntimeClasspath.txt.
dependencyGuard { configuration("releaseRuntimeClasspath") }

// dependencyGuard passes, and writes a new list, when there is none. Not so here: only
// dependencyGuardBaseline ("mise run deps") may create it.
val requireDependencyList =
    tasks.register("requireDependencyList") {
      val list = layout.projectDirectory.file("dependencies/releaseRuntimeClasspath.txt").asFile
      doLast { check(list.isFile) { "Missing $list. Restore it, or run \"mise run deps\"." } }
    }

tasks.named { it == "dependencyGuard" }.configureEach { dependsOn(requireDependencyList) }

/** Fails when the preview build would ship other libraries than the release build. */
abstract class SameClasspathCheck : DefaultTask() {
  @get:Input abstract val release: SetProperty<String>

  @get:Input abstract val preview: SetProperty<String>

  @TaskAction
  fun compare() {
    val onlyRelease = release.get() - preview.get()
    val onlyPreview = preview.get() - release.get()
    check(onlyRelease.isEmpty() && onlyPreview.isEmpty()) {
      "The preview and release builds ship different libraries. " +
          "Only in release: $onlyRelease. Only in preview: $onlyPreview."
    }
  }
}

fun artifactNames(configuration: String) =
    configurations
        .named(configuration)
        .flatMap { it.incoming.artifacts.resolvedArtifacts }
        .map { artifacts -> artifacts.map { it.id.displayName }.toSet() }

// The dependency list is kept for release only; this holds the preview to it.
val previewShipsTheSame =
    tasks.register<SameClasspathCheck>("previewShipsTheSame") {
      release.set(artifactNames("releaseRuntimeClasspath"))
      preview.set(artifactNames("previewRuntimeClasspath"))
    }

// The default "lint" reads the debug variant only, so a resource of another build would go
// unchecked.
tasks
    .named { it == "check" }
    .configureEach {
      dependsOn("dependencyGuard", previewShipsTheSame, "lintRelease", "lintPreview")
    }

// Without this the unit tests of "check" take no pictures and compare nothing.
tasks.named { it == "check" }.configureEach { dependsOn("verifyRoborazziDebug") }

dependencies {
  detektPlugins(libs.compose.rules.detekt)
  ksp(libs.androidx.room3.compiler)
  implementation(project(":core"))
  implementation(libs.androidx.activity)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.annotation)
  implementation(libs.androidx.core)
  constraints {
    // Compose asks for 1.18.0, which still holds classes that 1.19.0 of core has itself.
    implementation(libs.androidx.core.ktx)
  }
  implementation(libs.androidx.datastore)
  implementation(libs.androidx.datastore.core)
  implementation(libs.androidx.lifecycle.common)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel)
  implementation(libs.androidx.lifecycle.viewmodel.savedstate)
  implementation(libs.androidx.room3.common)
  implementation(libs.androidx.room3.runtime)
  implementation(libs.androidx.sqlite)
  implementation(libs.androidx.sqlite.framework)
  implementation(libs.androidx.work.runtime)
  implementation(libs.anthropic.java.core)
  constraints {
    // Anthropic's library asks for a version with a known hole (GHSA-ccrj-gw8r-854m). The app does
    // not run that code, and does not ship it either. ShippedOpenTelemetryTest holds this.
    implementation(libs.opentelemetry.api)
    implementation(libs.opentelemetry.common)
    implementation(libs.opentelemetry.context)
  }
  implementation(libs.okhttp)
  implementation(libs.okio)
  implementation(platform(libs.compose.bom))
  implementation(libs.compose.animation.core)
  implementation(libs.compose.foundation)
  implementation(libs.compose.foundation.layout)
  implementation(libs.compose.material3)
  implementation(libs.compose.runtime)
  implementation(libs.compose.runtime.saveable)
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.geometry)
  implementation(libs.compose.ui.graphics)
  implementation(libs.compose.ui.text)
  implementation(libs.compose.ui.unit)
  implementation(libs.compose.ui.util)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.listenablefuture)
  testImplementation(testFixtures(project(":core")))
  testImplementation(libs.junit4)
  testImplementation(libs.androidx.lifecycle.runtime)
  testImplementation(libs.androidx.room3.testing)
  testImplementation(libs.androidx.test.monitor)
  testImplementation(libs.androidx.work.testing)
  testImplementation(libs.konsist)
  testImplementation(libs.compose.ui.test)
  testImplementation(libs.compose.ui.test.junit4)
  testImplementation(libs.robolectric)
  testImplementation(libs.robolectric.annotations)
  testImplementation(libs.robolectric.shadows)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.core)
  testImplementation(libs.differ)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.turbine)
  // Regenerates the light colour sets, so that the constants are proved to come from their seeds.
  testImplementation(libs.material.color.utilities)
  debugRuntimeOnly(libs.compose.ui.test.manifest)
}
