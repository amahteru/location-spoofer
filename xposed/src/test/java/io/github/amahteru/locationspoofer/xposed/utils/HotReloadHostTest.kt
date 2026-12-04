package io.github.amahteru.locationspoofer.xposed.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class HotReloadHostTest {
    private val loader = ClassLoader.getSystemClassLoader()

    @Test
    fun newGenerationReinstallsUsingSavedHostWithoutPackageCallbackReplay() {
        val oldGeneration = HotReloadHost("android", loader)
        val events = mutableListOf<String>()
        var newGenerationHost: HotReloadHost? = null
        reinstallAfterHotReload(
            oldGeneration.save(),
            { events += "unhook" },
            { host ->
                newGenerationHost = host
                events += "install"
            },
        )
        assertEquals(listOf("unhook", "install"), events)
        assertEquals("android", newGenerationHost?.packageName)
        assertSame(loader, newGenerationHost?.classLoader)
        assertNull(
            "No old module-defined state object crosses the boundary",
            oldGeneration.save().javaClass.classLoader,
        )
    }

    @Test
    fun missingOrInvalidStateCannotRemoveWorkingHooks() {
        val invalid =
            listOf(
                null,
                HotReloadHost("android", loader),
                arrayOf("", loader),
                arrayOf("android", "not a loader"),
                emptyArray<Any>(),
            )
        invalid.forEach { state ->
            var removed = false
            try {
                reinstallAfterHotReload(state, { removed = true }, { fail("No valid host") })
                fail("Expected an explicit reload failure")
            } catch (_: IllegalStateException) {
                assertFalse(removed)
            }
        }
    }
}
