package io.github.amahteru.locationspoofer.xposed.utils

import android.content.SharedPreferences
import io.github.amahteru.locationspoofer.model.ConfigEnvelope
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.FrameworkConfigChannel
import java.io.FileNotFoundException
import java.lang.reflect.Proxy
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FrameworkConfigReceiverTest {
    private class Preferences {
        @Volatile var snapshot: String? = null
        @Volatile var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
        val notifyingPrefs =
            Proxy.newProxyInstance(
                SharedPreferences::class.java.classLoader,
                arrayOf(SharedPreferences::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getString" -> snapshot
                    "registerOnSharedPreferenceChangeListener" -> {
                        listener = args!![0] as SharedPreferences.OnSharedPreferenceChangeListener
                        null
                    }
                    "unregisterOnSharedPreferenceChangeListener" -> {
                        listener = null
                        null
                    }
                    else -> null
                }
            } as SharedPreferences
    }

    private fun config(active: Boolean = true, lat: Double = 0.0) =
        Json.encodeToString(SpoofConfig(active = active, lat = lat))

    private fun snapshot(
        payload: String = config(),
        file: String? = null,
        publishedAt: Long = 123L,
        version: Int = FrameworkConfigChannel.VERSION,
    ): String =
        Json.encodeToString(
            ConfigEnvelope(
                version = version,
                id = UUID.randomUUID().toString(),
                publishedAt = publishedAt,
                payload = if (file == null) payload else null,
                file = file,
            )
        )

    @Test
    fun listenerDeliversStopAndCloseUnregistersIt() {
        val prefs = Preferences().apply { snapshot = snapshot() }
        val stopped = CountDownLatch(1)
        var active = false
        val receiver =
            FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                {
                    active = it.config.active
                    if (!active) stopped.countDown()
                },
                { throw AssertionError(it) },
            )
        try {
            receiver.refresh()
            assertTrue(active)
            prefs.snapshot = snapshot(config(active = false))
            prefs.listener!!.onSharedPreferenceChanged(
                prefs.notifyingPrefs,
                FrameworkConfigChannel.SNAPSHOT_KEY,
            )
            assertTrue(stopped.await(3, TimeUnit.SECONDS))
            assertFalse(active)
        } finally {
            receiver.close()
        }
        assertNull(prefs.listener)
    }

    @Test
    fun malformedUpdateKeepsValidConfigAndLaterUpdateRecovers() {
        val prefs = Preferences().apply { snapshot = snapshot() }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        val errors = mutableListOf<Exception>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                configs::add,
                errors::add,
            )
            .use {
                it.refresh()
                it.refresh()
                assertEquals(1, configs.size)
                prefs.snapshot = snapshot("not json")
                it.refresh()
                assertEquals(1, configs.size)
                assertEquals(1, errors.size)
                prefs.snapshot = snapshot(config(active = false))
                it.refresh()
                assertFalse(configs.last().config.active)
            }
    }

    @Test
    fun failedFileReadRetriesTheSameSnapshot() {
        val file = "${FrameworkConfigChannel.FILE_PREFIX}test.json"
        val prefs = Preferences().apply { snapshot = snapshot(file = file) }
        var fail = true
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                {
                    assertEquals(file, it)
                    if (fail) throw FileNotFoundException() else config(active = false, lat = 30.0)
                },
                configs::add,
                {},
            )
            .use {
                it.refresh()
                assertTrue(configs.isEmpty())
                fail = false
                it.refresh()
                assertEquals(30.0, configs.single().config.lat, 0.0)
                assertEquals("libxposed:remote-file", configs.single().source)
            }
    }

    @Test
    fun earlyBootFailureRetriesAndClosedReceiverCannotPublish() {
        val prefs = Preferences().apply { snapshot = snapshot() }
        var attempts = 0
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        val receiver =
            FrameworkConfigReceiver(
                {
                    if (++attempts == 1) throw IllegalStateException("Not ready")
                    prefs.notifyingPrefs
                },
                { error("Unexpected file") },
                configs::add,
                {},
            )
        receiver.refresh()
        receiver.refresh()
        assertEquals(1, configs.size)
        receiver.close()
        prefs.snapshot = snapshot(config(active = false))
        receiver.refresh()
        assertEquals(1, configs.size)
    }

    @Test
    fun headDeliversUpdatesWhenPreferencesAreStuck() {
        val prefs = Preferences().apply { snapshot = snapshot(config(), publishedAt = 100L) }
        var head: String? = null
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                configs::add,
                { throw AssertionError(it) },
                readHead = { head },
            )
            .use {
                it.refresh()
                assertTrue(configs.single().config.active)

                head = snapshot(config(active = false), publishedAt = 200L)
                it.refresh()
                assertFalse(configs.last().config.active)
                assertEquals(FrameworkConfigReceiver.HEAD_SOURCE, configs.last().source)

                head = snapshot(config(lat = 30.0), publishedAt = 300L)
                it.refresh()
                assertEquals(30.0, configs.last().config.lat, 0.0)
                assertEquals(3, configs.size)
            }
    }

    @Test
    fun sameSnapshotFromBothChannelsIsDeliveredOnce() {
        val text = snapshot()
        val prefs = Preferences().apply { snapshot = text }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                configs::add,
                { throw AssertionError(it) },
                readHead = { text },
            )
            .use {
                it.refresh()
                it.refresh()
                assertEquals(1, configs.size)
            }
    }

    @Test
    fun olderHeadNeverOverridesNewerPreferences() {
        val prefs =
            Preferences().apply { snapshot = snapshot(config(active = false), publishedAt = 200L) }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                configs::add,
                { throw AssertionError(it) },
                readHead = { snapshot(config(), publishedAt = 100L) },
            )
            .use {
                it.refresh()
                assertFalse(configs.single().config.active)
            }
    }

    @Test
    fun preferencesUpdateAppliesEvenAfterTheClockMovedBackwards() {
        val prefs = Preferences().apply { snapshot = snapshot(config(), publishedAt = 500L) }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                configs::add,
                { throw AssertionError(it) },
            )
            .use {
                it.refresh()
                prefs.snapshot = snapshot(config(active = false), publishedAt = 400L)
                it.refresh()
                assertFalse(configs.last().config.active)
            }
    }

    @Test
    fun tornHeadReadIsRetried() {
        val prefs = Preferences()
        var head: String? = snapshot(config(active = false), publishedAt = 200L).take(20)
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        val errors = mutableListOf<Exception>()
        FrameworkConfigReceiver(
                { prefs.notifyingPrefs },
                { error("Unexpected file") },
                configs::add,
                errors::add,
                readHead = { head },
            )
            .use {
                it.refresh()
                assertTrue(configs.isEmpty())
                assertEquals(1, errors.size)
                head = snapshot(config(active = false), publishedAt = 200L)
                it.refresh()
                assertFalse(configs.single().config.active)
            }
    }

    @Test
    fun unsupportedProtocolAndPathTraversalAreRejectedBeforeFileAccess() {
        val future = snapshot(version = 999)
        assertThrows(IllegalArgumentException::class.java) {
            FrameworkConfigSnapshot.decode(future) { error("Unexpected file") }
        }
        val traversal = snapshot(file = "${FrameworkConfigChannel.FILE_PREFIX}../other.json")
        assertThrows(IllegalArgumentException::class.java) {
            FrameworkConfigSnapshot.decode(traversal) { error("Unexpected file") }
        }
    }
}
