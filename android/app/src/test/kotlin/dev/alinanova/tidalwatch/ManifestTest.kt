package dev.alinanova.tidalwatch

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

class ManifestTest {
  @Test
  fun debugBuildAsksOnlyForAllowedPermissions() {
    assertEquals(emptySet<String>(), permissionsOf("debug") - allowed)
  }

  @Test
  fun releaseBuildAsksOnlyForAllowedPermissions() {
    assertEquals(emptySet<String>(), permissionsOf("release") - allowed)
  }

  @Test
  fun everyAllowedPermissionIsAskedForBySomeBuild() {
    assertEquals(emptySet<String>(), allowed - permissionsOf("debug") - permissionsOf("release"))
  }

  // The screens mirror in a right to left language, and Android lists the shipped languages in its
  // own setting for the app's language.
  @Test
  fun bothBuildsMirrorAndListTheirLanguages() {
    for (buildType in listOf("debug", "release")) {
      val application = manifestOf(buildType).getElementsByTagName("application").item(0) as Element
      assertEquals(buildType, "true", application.getAttributeNS(ANDROID_NAMESPACE, "supportsRtl"))
      val languages = application.getAttributeNS(ANDROID_NAMESPACE, "localeConfig")
      assertTrue(buildType, languages.startsWith("@xml/"))
    }
  }

  // The made-up languages are for looking at screens while building, and never ship.
  @Test
  fun onlyTheDebugBuildHasTheMadeUpLanguages() {
    assertEquals("true", System.getProperty("pseudoLocales.debug"))
    assertEquals("false", System.getProperty("pseudoLocales.release"))
  }

  @Test
  fun neitherBuildAllowsClearTextTraffic() {
    for (buildType in listOf("debug", "release")) {
      val application = manifestOf(buildType).getElementsByTagName("application").item(0) as Element
      val allowed = application.getAttributeNS(ANDROID_NAMESPACE, "usesCleartextTraffic")
      assertEquals(buildType, "false", allowed)
    }
  }

  @Test
  fun neitherBuildStartsWorkManagerWithTheApp() {
    for (buildType in listOf("debug", "release")) {
      val entries = manifestOf(buildType).getElementsByTagName("meta-data")
      val names =
          (0 until entries.length).map { index ->
            (entries.item(index) as Element).getAttributeNS(ANDROID_NAMESPACE, "name")
          }
      assertFalse(buildType, "androidx.work.WorkManagerInitializer" in names)
      // The provider itself stays: the app follows the front through lifecycle's entry.
      assertTrue(buildType, "androidx.lifecycle.ProcessLifecycleInitializer" in names)
    }
  }

  // A tapped check-in reaches the activity that is up, and does not stack a second one on it.
  @Test
  fun bothBuildsKeepOneMainActivityOnTop() {
    for (buildType in listOf("debug", "release")) {
      val entries = manifestOf(buildType).getElementsByTagName("activity")
      val main =
          (0 until entries.length)
              .map { entries.item(it) as Element }
              .single {
                it.getAttributeNS(ANDROID_NAMESPACE, "name") ==
                    "dev.alinanova.tidalwatch.MainActivity"
              }
      assertEquals(buildType, "singleTop", main.getAttributeNS(ANDROID_NAMESPACE, "launchMode"))
    }
  }

  // The database and its log are whole only if nothing writes to them while they are copied.
  @Test
  fun bothBuildsAreShutDownWhileTheyAreBackedUp() {
    for (buildType in listOf("debug", "release")) {
      val entries = manifestOf(buildType).getElementsByTagName("property")
      val property =
          (0 until entries.length)
              .map { entries.item(it) as Element }
              .single { it.getAttributeNS(ANDROID_NAMESPACE, "name") == RESTRICTED_BACKUP }
      assertEquals(buildType, "application", property.parentNode.nodeName)
      assertEquals(buildType, "true", property.getAttributeNS(ANDROID_NAMESPACE, "value"))
    }
  }

  @Test
  fun bothBuildsBackUpByTheRuleFile() {
    for (buildType in listOf("debug", "release")) {
      val application = manifestOf(buildType).getElementsByTagName("application").item(0) as Element
      assertEquals(
          buildType,
          "@xml/data_extraction_rules",
          application.getAttributeNS(ANDROID_NAMESPACE, "dataExtractionRules"),
      )
      assertEquals(
          buildType,
          "true",
          application.getAttributeNS(ANDROID_NAMESPACE, "allowBackup"),
      )
    }
  }

  @Test
  fun theCloudBackupIsMadeOnlyEncrypted() {
    val cloud = backupRules("cloud-backup")

    assertEquals("true", cloud.getAttribute("disableIfNoEncryptionCapabilities"))
  }

  // A section that names nothing takes everything, but for what Android always leaves out.
  @Test
  fun neitherWayOfBackingUpLeavesAnythingOutOrPicksWhatGoesIn() {
    for (way in listOf("cloud-backup", "device-transfer")) {
      val section = backupRules(way)
      assertEquals(way, 0, section.getElementsByTagName("*").length)
    }
  }

  /** The one section of the rule file with this name. */
  private fun backupRules(section: String): Element {
    // Unit tests run in the module's own directory.
    val sections =
        parse(File("src/main/res/xml/data_extraction_rules.xml")).getElementsByTagName(section)
    assertEquals(section, 1, sections.length)
    return sections.item(0) as Element
  }

  private fun parse(file: File): Document {
    val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
    return factory.newDocumentBuilder().parse(file)
  }

  private fun manifestOf(buildType: String): Document {
    val path = System.getProperty("mergedManifest.$buildType")
    assertNotNull("The mergedManifest.$buildType system property is not set", path)

    return parse(File(path!!))
  }

  private fun permissionsOf(buildType: String): Set<String> {
    val document = manifestOf(buildType)
    return PERMISSION_TAGS.flatMap { tag ->
          val nodes = document.getElementsByTagName(tag)
          (0 until nodes.length).map { index ->
            (nodes.item(index) as Element).getAttributeNS(ANDROID_NAMESPACE, "name")
          }
        }
        .toSet()
  }

  /**
   * Every permission the app may ask for, in either build. A new one needs the maintainer's say-so
   * (HANDOFF.md section 9). Each entry says which plan added it and why.
   */
  private val allowed =
      setOf(
          // Skeleton plan (ALI-6698): androidx.core declares and asks for this private, signature
          // level permission to keep other apps away from receivers registered at run time. It is
          // named after the app ID, so the release and the debug build each have their own.
          "dev.alinanova.tidalwatch.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
          "dev.alinanova.tidalwatch.debug.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
          // Tips plan (ALI-6797): the tips request and, since ALI-6818, the list of models for the
          // user's key. Both go to api.anthropic.com and are the app's only network calls.
          "android.permission.INTERNET",
          // Reminders plan (ALI-6787): the heads-up and the check-ins, both off until switched on.
          "android.permission.POST_NOTIFICATIONS",
          // Reminders plan (ALI-6787): WorkManager, so that the daily job is set up again after a
          // restart of the phone.
          "android.permission.RECEIVE_BOOT_COMPLETED",
          // App lock plan (ALI-6838): Android's own fingerprint or face prompt. A normal
          // permission, which the user is never asked for.
          "android.permission.USE_BIOMETRIC",
      )

  private companion object {
    const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    const val RESTRICTED_BACKUP = "android.app.backup.PROPERTY_USE_RESTRICTED_BACKUP_MODE"
    val PERMISSION_TAGS =
        listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")
  }
}
