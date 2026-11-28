package io.github.amahteru.locationspoofer.xposed.utils

import android.content.SharedPreferences
import io.github.amahteru.locationspoofer.utils.FrameworkConfigChannel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FrameworkConfigReceiverTest {
    private class Preferences {
        @Volatile var snapshot: String? = null
        @Volatile var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
        val notifyingPrefs = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getString" -> snapshot
                "registerOnSharedPreferenceChangeListener" -> { listener = args!![0] as SharedPreferences.OnSharedPreferenceChangeListener; null }
                "unregisterOnSharedPreferenceChangeListener" -> { listener = null; null }
                else -> null
            }
        } as SharedPreferences
    }

    private fun snapshot(
        payload: String = "{\"active\":true}",
        file: String? = null,
        publishedAt: Long = 123L
    ): String = JSONObject().apply {
        put("version", FrameworkConfigChannel.VERSION)
        put("id", UUID.randomUUID().toString())
        put("published_at", publishedAt)
        if (file == null) put("payload", payload) else put("file", file)
    }.toString()

    @Test fun listenerDeliversStopAndCloseUnregistersIt() {
        val prefs = Preferences().apply { snapshot = snapshot() }
        val stopped = CountDownLatch(1)
        var active = false
        val receiver = FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, {
            active = it.config.getBoolean("active")
            if (!active) stopped.countDown()
        }, { throw AssertionError(it) })
        try {
            receiver.refresh()
            assertTrue(active)
            prefs.snapshot = snapshot("{\"active\":false}")
            prefs.listener!!.onSharedPreferenceChanged(prefs.notifyingPrefs, FrameworkConfigChannel.SNAPSHOT_KEY)
            assertTrue(stopped.await(3, TimeUnit.SECONDS))
            assertFalse(active)
        } finally { receiver.close() }
        assertNull(prefs.listener)
    }

    @Test fun malformedUpdateKeepsValidConfigAndLaterUpdateRecovers() {
        val prefs = Preferences().apply { snapshot = snapshot() }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        val errors = mutableListOf<Exception>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, configs::add, errors::add).use {
            it.refresh()
            it.refresh()
            assertEquals(1, configs.size)
            prefs.snapshot = snapshot("not json")
            it.refresh()
            assertEquals(1, configs.size)
            assertEquals(1, errors.size)
            prefs.snapshot = snapshot("{\"active\":false}")
            it.refresh()
            assertFalse(configs.last().config.getBoolean("active"))
        }
    }

    @Test fun failedFileReadRetriesTheSameSnapshot() {
        val file = "${FrameworkConfigChannel.FILE_PREFIX}test.json"
        val prefs = Preferences().apply { snapshot = snapshot(file = file) }
        var fail = true
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, {
            assertEquals(file, it)
            if (fail) throw java.io.FileNotFoundException() else "{\"lat\":30}"
        }, configs::add, {}).use {
            it.refresh()
            assertTrue(configs.isEmpty())
            fail = false
            it.refresh()
            assertEquals(30, configs.single().config.getInt("lat"))
            assertEquals("libxposed:remote-file", configs.single().source)
        }
    }

    @Test fun earlyBootFailureRetriesAndClosedReceiverCannotPublish() {
        val prefs = Preferences().apply { snapshot = snapshot() }
        var attempts = 0
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        val receiver = FrameworkConfigReceiver({
            if (++attempts == 1) throw IllegalStateException("Not ready")
            prefs.notifyingPrefs
        }, { error("Unexpected file") }, configs::add, {})
        receiver.refresh()
        receiver.refresh()
        assertEquals(1, configs.size)
        receiver.close()
        prefs.snapshot = snapshot("{\"active\":false}")
        receiver.refresh()
        assertEquals(1, configs.size)
    }

    @Test fun headDeliversUpdatesWhenPreferencesAreStuck() {
        val prefs = Preferences().apply { snapshot = snapshot("{\"active\":true}", publishedAt = 100L) }
        var head: String? = null
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, configs::add,
            { throw AssertionError(it) }, readHead = { head }).use {
            it.refresh()
            assertTrue(configs.single().config.getBoolean("active"))

            head = snapshot("{\"active\":false}", publishedAt = 200L)
            it.refresh()
            assertFalse(configs.last().config.getBoolean("active"))
            assertEquals(FrameworkConfigReceiver.HEAD_SOURCE, configs.last().source)

            head = snapshot("{\"active\":true,\"lat\":30}", publishedAt = 300L)
            it.refresh()
            assertEquals(30, configs.last().config.getInt("lat"))
            assertEquals(3, configs.size)
        }
    }

    @Test fun sameSnapshotFromBothChannelsIsDeliveredOnce() {
        val text = snapshot()
        val prefs = Preferences().apply { snapshot = text }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, configs::add,
            { throw AssertionError(it) }, readHead = { text }).use {
            it.refresh()
            it.refresh()
            assertEquals(1, configs.size)
        }
    }

    @Test fun olderHeadNeverOverridesNewerPreferences() {
        val prefs = Preferences().apply { snapshot = snapshot("{\"active\":false}", publishedAt = 200L) }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, configs::add,
            { throw AssertionError(it) }, readHead = { snapshot("{\"active\":true}", publishedAt = 100L) }).use {
            it.refresh()
            assertFalse(configs.single().config.getBoolean("active"))
        }
    }

    @Test fun preferencesUpdateAppliesEvenAfterTheClockMovedBackwards() {
        val prefs = Preferences().apply { snapshot = snapshot("{\"active\":true}", publishedAt = 500L) }
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, configs::add,
            { throw AssertionError(it) }).use {
            it.refresh()
            prefs.snapshot = snapshot("{\"active\":false}", publishedAt = 400L)
            it.refresh()
            assertFalse(configs.last().config.getBoolean("active"))
        }
    }

    @Test fun tornHeadReadIsRetried() {
        val prefs = Preferences()
        var head: String? = snapshot("{\"active\":false}", publishedAt = 200L).take(20)
        val configs = mutableListOf<FrameworkConfigSnapshot>()
        val errors = mutableListOf<Exception>()
        FrameworkConfigReceiver({ prefs.notifyingPrefs }, { error("Unexpected file") }, configs::add,
            errors::add, readHead = { head }).use {
            it.refresh()
            assertTrue(configs.isEmpty())
            assertEquals(1, errors.size)
            head = snapshot("{\"active\":false}", publishedAt = 200L)
            it.refresh()
            assertFalse(configs.single().config.getBoolean("active"))
        }
    }

    @Test fun unsupportedProtocolAndPathTraversalAreRejectedBeforeFileAccess() {
        val future = JSONObject(snapshot()).put("version", 999).toString()
        assertThrows(IllegalArgumentException::class.java) { FrameworkConfigSnapshot.decode(future) { error("Unexpected file") } }
        val traversal = snapshot(file = "${FrameworkConfigChannel.FILE_PREFIX}../other.json")
        assertThrows(IllegalArgumentException::class.java) { FrameworkConfigSnapshot.decode(traversal) { error("Unexpected file") } }
    }
}
