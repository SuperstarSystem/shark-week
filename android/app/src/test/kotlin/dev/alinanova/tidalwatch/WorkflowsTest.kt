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

  @Test
  fun theReleaseStartsOnlyByAPushToTheReleaseBranch() {
    val on =
        release.dropWhile { it != "on:" }.drop(1).takeWhile { it.isEmpty() || it.startsWith(" ") }

    assertEquals(listOf("  push:", "    branches: [release]", ""), on)
  }

  @Test
  fun aReleaseThatHasStartedIsNeverCancelled() {
    val concurrency =
        release.dropWhile { it != "concurrency:" }.drop(1).takeWhile { it.startsWith(" ") }

    assertEquals(listOf("  group: android-release", "  cancel-in-progress: false"), concurrency)
  }

  @Test
  fun theSigningJobChecksTheCertificateOfTheReleaseKey() {
    val sign = jobsOf(release).getValue("sign")
    val constants = release.filter { it.trim().startsWith("CERTIFICATE_SHA256:") }

    assertEquals(listOf("      CERTIFICATE_SHA256: $CERTIFICATE"), constants)
    assertTrue(constants.single() in sign)
    assertTrue(sign.any { "\"\$digest\" != \"\$CERTIFICATE_SHA256\"" in it })
  }

  @Test
  fun theNotesReachGhAsAFileAndNoScriptTakesAnExpression() {
    assertTrue(release.any { "--notes-file " in it })
    assertEquals(emptyList<String>(), release.filter { "--notes " in it })
    // The reviewer's part of the pull request text, in an HTML comment, is left out of the notes.
    assertTrue(release.any { "perl -0pe 's/<!--.*?-->//gs'" in it && "notes.md" in it })
    val scripts = scriptLines(release)

    assertTrue(scripts.isNotEmpty())
    assertEquals(emptyList<String>(), scripts.filter { "\${{" in it })
  }

  @Test
  fun onlyTheSigningJobMayReadPullRequests() {
    val jobs = jobsOf(release)

    for ((name, lines) in jobs - "sign") {
      assertEquals(name, emptyList<String>(), lines.filter { "pull-requests" in it })
    }
    assertTrue("      pull-requests: read" in jobs.getValue("sign"))
    assertEquals(emptyList<String>(), release.filter { "pull-requests: write" in it })
  }

  @Test
  fun theChecksReportOnEveryPullRequestAndCheckTheVersionOfARelease() {
    val android = workflows.getValue("android.yml")
    val on =
        android.dropWhile { it != "on:" }.drop(1).takeWhile { it.isEmpty() || it.startsWith(" ") }
    val pullRequest =
        on.dropWhile { it != "  pull_request:" }.drop(1).takeWhile { it.startsWith("    ") }
    val check = jobsOf(android).getValue("check")
    val start = check.indexOfFirst { "name: Check the release version" in it }
    val step = check.drop(start).drop(1).takeWhile { !it.trimStart().startsWith("- ") }

    assertTrue("  pull_request:" in on)
    assertEquals(emptyList<String>(), pullRequest)
    assertTrue(start >= 0)
    assertTrue("        if: github.base_ref == 'release'" in step)
    assertTrue(step.any { "checkReleaseVersion" in it })
    // Gradle's cache is restored before Gradle first runs: setup-gradle skips it otherwise.
    assertTrue(check.indexOfFirst { "gradle/actions/setup-gradle@" in it } in 0 until start)
  }

  /** The lines of every script: a "run: |" block by its indentation, and a one-line "run:". */
  private fun scriptLines(lines: List<String>): List<String> {
    val scripts = mutableListOf<String>()
    var indent = -1
    for (line in lines) {
      val depth = line.length - line.trimStart().length
      val run = RUN.matchEntire(line)
      if (indent >= 0 && (line.isEmpty() || depth > indent)) {
        scripts += line
      } else if (run != null && run.groupValues[2] == "|") {
        indent = run.groupValues[1].length
      } else {
        indent = -1
        run?.let { scripts += it.groupValues[2] }
      }
    }
    return scripts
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

    // The release key's certificate, which is not secret.
    const val CERTIFICATE = "38e07c579db4e8aaba6224a24a2c64803dda3bbabab27ad3afc98847d5e5f244"

    val RUN = Regex("""^(\s*(?:- )?)run: (.*)$""")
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
