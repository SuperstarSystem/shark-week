plugins {
    alias(libs.plugins.android.lint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(17)
}

lint {
    warningsAsErrors = true
    abortOnError = true
    // These fire when a newer version is published, with no change in the code. The third one
    // is off in the Android Lint of :app, but the plugin for a JVM module reports it, for every
    // library in the version catalog.
    informational +=
        setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.serialization.json)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
