package dev.alinanova.tidalwatch.wording

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SOMEWHERE = "app/src/test/kotlin/Planted.kt"

class CaptureCallsTest {
  @get:Rule val folder = TemporaryFolder()

  private val library = listOf("com.github.takahirom", "roborazzi").joinToString(".")

  private val helper =
      """
      import $library.RoborazziOptions
      import $library.ThresholdValidator
      import $library.captureRoboImage

      fun captureGuarded(name: String) = onRoot().captureRoboImage(name)
      """
          .trimIndent()

  private fun plant(path: String, content: String): List<String> {
    File(folder.root, "app/build.gradle.kts").apply { parentFile?.mkdirs() }.createNewFile()
    File(folder.root, path).apply { parentFile?.mkdirs() }.writeText(content)
    return unguardedCaptures(folder.root)
  }

  @Test
  fun `only the guarded helper takes pictures`() =
      assertEquals(emptyList<String>(), unguardedCaptures(ANDROID_DIR))

  @Test
  fun `the helper as agreed passes`() =
      assertEquals(emptyList<String>(), plant(CAPTURE_HELPER, helper))

  @Test
  fun `every way of reaching the library from elsewhere is caught`() {
    val planted =
        listOf(
            "import $library.captureRoboImage",
            "import $library.captureScreenRoboImage as shoot",
            "import $library.*",
            "fun f() = $library.captureRoboGif()",
            "import ${library.replace("takahirom", "`takahirom`")}.captureRoboImage",
            "fun f() = ${library.replace(".", "\n    .")}.captureRoboImage()",
            "package $library\n\nfun f() = captureScreenRoboImage()",
        )

    for (code in planted) assertEquals(code, listOf(SOMEWHERE), plant(SOMEWHERE, code))
  }

  @Test
  fun `a second way to take a picture in the helper's file is caught`() {
    val planted =
        listOf(
            "$helper\nfun unguarded(name: String) = onRoot().captureRoboImage(name)",
            "import $library.captureScreenRoboImage\n$helper",
            "$helper\nfun unguarded() = $library.captureScreenRoboImage()",
        )

    for (code in planted) {
      assertEquals(code, listOf(CAPTURE_HELPER), plant(CAPTURE_HELPER, code))
    }
  }
}
