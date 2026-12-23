package dev.alinanova.tidalwatch.arch

import com.lemonappdev.konsist.api.Konsist
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureTest {
    @Test
    fun readsTheProductionSourcesOfBothModules() {
        val files = Konsist.scopeFromProduction().files

        for (module in listOf("app", "core")) {
            val moduleFiles = files.filter { "/android/$module/src/main/" in it.path }
            assertTrue(
                "Konsist found no declarations in :$module",
                moduleFiles.any { it.declarations().isNotEmpty() },
            )
        }
    }
}
