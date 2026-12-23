import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
}

android {
    namespace = "dev.alinanova.tidalwatch"
    compileSdk {
        // The installed platform is android-37.0, so the minor level is named.
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = "dev.alinanova.tidalwatch"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        // These fire when a newer version is published, with no change in the code.
        informational += setOf("GradleDependency", "AndroidGradlePluginVersion")
    }
}

kotlin {
    jvmToolchain(17)
}

/** Hands ManifestTest the merged manifest, and makes the test task depend on it. */
abstract class MergedManifestArgument : CommandLineArgumentProvider {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    override fun asArguments() = listOf("-DmergedManifest=" + manifest.get().asFile.absolutePath)
}

androidComponents {
    onVariants(selector().withName("debug")) { variant ->
        val mergedManifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        tasks.withType<Test>().configureEach {
            if (name == "testDebugUnitTest") {
                val argument = objects.newInstance<MergedManifestArgument>()
                argument.manifest.set(mergedManifest)
                jvmArgumentProviders.add(argument)
            }
        }
    }
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
    implementation(project(":core"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    testImplementation(libs.junit4)
}
