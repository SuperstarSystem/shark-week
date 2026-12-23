package dev.alinanova.tidalwatch

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.w3c.dom.Element

class ManifestTest {
    @Test
    fun mergedManifestAsksOnlyForThePrivateReceiverPermission() {
        val path = System.getProperty("mergedManifest")
        assertNotNull("The mergedManifest system property is not set", path)

        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(File(path!!))
        val permissions =
            listOf("uses-permission", "uses-permission-sdk-23").flatMap { tag ->
                val nodes = document.getElementsByTagName(tag)
                (0 until nodes.length).map { index ->
                    (nodes.item(index) as Element).getAttributeNS(ANDROID_NAMESPACE, "name")
                }
            }

        assertEquals(
            setOf("dev.alinanova.tidalwatch.debug.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"),
            permissions.toSet(),
        )
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
