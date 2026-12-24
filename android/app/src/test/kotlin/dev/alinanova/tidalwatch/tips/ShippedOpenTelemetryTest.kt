package dev.alinanova.tidalwatch.tips

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first release without GHSA-ccrj-gw8r-854m (CVE-2026-118259). */
private val FIXED = KotlinVersion(1, 67, 0)

private val OPEN_TELEMETRY = Regex("""io\.opentelemetry:[a-z-]+:(\d+)\.(\d+)\.(\d+)""")

/**
 * Anthropic's library asks for an OpenTelemetry with a known hole. The app never runs that code,
 * and ships no such version all the same. The list read here is what `dependencyGuard` holds the
 * release build to.
 */
class ShippedOpenTelemetryTest {
  @Test
  fun `every OpenTelemetry library that ships has the fix`() {
    val shipped =
        File("dependencies/releaseRuntimeClasspath.txt")
            .readLines()
            .mapNotNull(OPEN_TELEMETRY::matchEntire)

    assertTrue("None listed: does this test still have a job?", shipped.isNotEmpty())
    for (library in shipped) {
      val (major, minor, patch) = library.destructured
      assertTrue(library.value, KotlinVersion(major.toInt(), minor.toInt(), patch.toInt()) >= FIXED)
    }
  }
}
