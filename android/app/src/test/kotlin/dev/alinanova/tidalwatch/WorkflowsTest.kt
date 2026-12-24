package dev.alinanova.tidalwatch

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The GitHub workflows, read as text by their indentation. The repository is public and a release
 * is signed there, so these hold where the signing key can be and who may write.
 */
class WorkflowsTest {
  private val workflows: Map<String, List<String>> =
      // Unit tests run in the module's own directory.
      File("../../.github/workflows")
          .listFiles { file -> file.extension == "yml" }
          .orEmpty()
          .associate { file -> file.name to file.readLines().map(::withoutComment) }

  private val release
    get() = workflows.getValue(RELEASE)

  // The rules below, and actionlint in "mise run check", read only the .yml files.
  @Test
  fun everyWorkflowIsAYmlFile() {
    val files = File("../../.github/workflows").listFiles().orEmpty()

    assertEquals(emptyList<String>(), files.map { it.name }.filterNot { it.endsWith(".yml") })
  }

  @Test
  fun everyActionIsPinnedToACommitWithItsVersion() {
    val files = File("../../.github/workflows").listFiles().orEmpty()
    val uses = files.flatMap { it.readLines() }.filter { USES.containsMatchIn(it) }

    assertTrue(uses.isNotEmpty())
    assertEquals(emptyList<String>(), uses.filterNot { PINNED.containsMatchIn(it) })
  }

  @Test
  fun onlyTheSigningJobReadsSecrets() {
    val elsewhere = outsideTheSigningJob()

    assertEquals(emptyList<String>(), elsewhere.filter { SECRET.containsMatchIn(it) })
    // In that job too, a secret reaches a step only as an environment variable.
    val read = release.filter { SECRET.containsMatchIn(it) }
    assertTrue(read.isNotEmpty())
    assertEquals(emptyList<String>(), read.filterNot { SECRET_VARIABLE.matches(it) })
    for ((name, lines) in workflows - RELEASE) {
      assertEquals(name, emptyList<String>(), lines.filter { SECRET.containsMatchIn(it) })
    }
  }

  @Test
  fun noStepPrintsASecret() {
    val variables = release.mapNotNull { SECRET_VARIABLE.matchEntire(it)?.groupValues?.get(1) }
    val expanded = Regex("""\$\{?(!|(${variables.joinToString("|")})\b)""")
    val printing = release.filter { line ->
      PRINTS.containsMatchIn(line) && expanded.containsMatchIn(line) && KEYSTORE !in line
    }

    assertEquals(emptyList<String>(), printing)
    for ((name, lines) in workflows) {
      assertEquals(name, emptyList<String>(), lines.filter { TRACES.containsMatchIn(it) })
    }
  }

  @Test
  fun onlyTheSigningJobMayWriteAndUsesTheReleaseEnvironment() {
    val jobs = jobsOf(release)
    val sign = jobs.getValue("sign")
    val elsewhere = outsideTheSigningJob()

    // Without this the token would start with whatever the repository's settings give it.
    assertTrue("permissions:" in release)
    assertEquals(emptyList<String>(), elsewhere.filter { WRITES.containsMatchIn(it) })
    assertEquals(emptyList<String>(), elsewhere.filter { "environment:" in it })
    assertTrue("    environment: release" in sign)
    assertTrue("      contents: write" in sign)
  }

  // A cache can be filled by a run of another branch, and what is built here gets signed.
  @Test
  fun theBuildForAReleaseRestoresNoCache() {
    val build = jobsOf(release).getValue("build")

    assertEquals(
        emptyList<String>(),
        build.filter { "actions/cache" in it || "setup-gradle" in it },
    )
    val settings = build.map(String::trim).filter { it.startsWith("cache") }
    assertEquals(listOf("cache: false"), settings)
    assertTrue(build.any { "jdx/mise-action@" in it })
  }

  // By position: a line of the signing job may be written elsewhere too, word for word.
  private fun outsideTheSigningJob(): List<String> {
    val start = release.indexOf("  sign:")
    return release.take(start) + release.drop(start + jobsOf(release).getValue("sign").size)
  }

  /** The lines of each job, by its name: a job starts two spaces in under "jobs:". */
  private fun jobsOf(lines: List<String>): Map<String, List<String>> {
    val jobs = mutableMapOf<String, MutableList<String>>()
    var job: String? = null
    for (line in lines.dropWhile { it != "jobs:" }.drop(1)) {
      if (line.isNotEmpty() && !line.startsWith("  ")) break
      JOB.matchEntire(line)?.let { job = it.groupValues[1] }
      job?.let { jobs.getOrPut(it) { mutableListOf() }.add(line) }
    }
    return jobs
  }

  private fun withoutComment(line: String) = line.replace(COMMENT, "")

  private companion object {
    const val RELEASE = "android-release.yml"

    // The one line that may print a secret: the keystore, decoded straight into its file.
    const val KEYSTORE = "| base64 --decode > \"\$keystore\""

    val COMMENT = Regex("""(^\s*|\s+)#.*$""")
    val USES = Regex("""^\s*(- )?uses:""")
    val PINNED = Regex("""uses: [\w./-]+@[0-9a-f]{40} # v\d+(\.\d+)*$""")
    val JOB = Regex("""^ {2}([\w-]+):$""")

    // "secrets.NAME", "secrets[...]", "toJSON(secrets)" or a "secrets:" passed to another workflow.
    val SECRET = Regex("""\bsecrets\s*[.\[):}]""")
    val SECRET_VARIABLE = Regex("""\s+([A-Z0-9_]+): \$\{\{ secrets\.[A-Z0-9_]+ }}""")
    val PRINTS = Regex("""\b(echo|printf|cat|tee|printenv)\b""")

    // A shell that shows each command, or a list of the whole environment.
    val TRACES =
        Regex("""\bset\s+-[a-z]*x|\bxtrace\b|\b(ba)?sh\s+-[a-z]*x|^\s*(printenv|env)\s*($|\|)""")
    val WRITES = Regex(""":\s*write(-all)?\b""")
  }
}
