package io.github.amahteru.locationspoofer.utils

import io.github.amahteru.locationspoofer.model.ConfigEnvelope
import io.github.amahteru.locationspoofer.model.SpoofAddress
import io.github.amahteru.locationspoofer.model.SpoofConfig
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameworkConfigPublisherTest {
    private class Store : FrameworkConfigStore {
        var snapshot: String? = null
        var accept = true
        var failWrite = false
        var failHead = false
        var head: String? = null
        val files = linkedMapOf<String, ByteArray>()
        val events = mutableListOf<String>()

        override fun commit(snapshot: String): Boolean {
            events += "commit"
            if (accept) this.snapshot = snapshot
            return accept
        }

        override fun writeFile(name: String, payload: ByteArray) {
            events += "file"
            if (failWrite) error("File write failed")
            files[name] = payload
        }

        override fun writeHead(snapshot: String) {
            events += "head"
            if (failHead) error("Head write failed")
            head = snapshot
        }

        override fun listFiles(): List<String> = files.keys.toList()

        override fun deleteFile(name: String) {
            files.remove(name)
        }
    }

    private fun envelope(text: String?) = Json.decodeFromString<ConfigEnvelope>(text!!)

    private fun config(active: Boolean) =
        Json.encodeToString(SpoofConfig(active = active, lat = 30.0))

    @Test
    fun inlineConfigAndStopArePublishedAsCompleteSnapshots() {
        val store = Store()
        val publisher = FrameworkConfigPublisher()
        publisher.publish(config(true), store)
        val first = envelope(store.snapshot)
        assertEquals(FrameworkConfigChannel.VERSION, first.version)
        assertTrue(Json.decodeFromString<SpoofConfig>(first.payload!!).active)
        publisher.publish(config(false), store)
        val stopped = envelope(store.snapshot)
        assertFalse(Json.decodeFromString<SpoofConfig>(stopped.payload!!).active)
        assertNotEquals(first.id, stopped.id)
        assertTrue(store.files.isEmpty())
    }

    @Test
    fun utf8PayloadUsesFileBeforePublishingItsPointer() {
        val payload =
            Json.encodeToString(SpoofConfig(address = SpoofAddress(text = "中".repeat(50_000))))
        assertTrue(payload.length < FrameworkConfigChannel.INLINE_LIMIT_BYTES)
        val store = Store()
        FrameworkConfigPublisher().publish(payload, store)
        val envelope = envelope(store.snapshot)
        val file = envelope.file!!
        assertNull(envelope.payload)
        assertEquals(payload, store.files.getValue(file).toString(Charsets.UTF_8))
        assertEquals(listOf("file", "commit", "head"), store.events)
    }

    @Test
    fun headCopiesTheCommittedSnapshotAfterTheCommit() {
        val store = Store()
        val publisher = FrameworkConfigPublisher()
        publisher.publish(config(true), store)
        assertEquals(store.snapshot, store.head)
        publisher.publish(config(false), store)
        assertEquals(store.snapshot, store.head)
        assertEquals(listOf("commit", "head", "commit", "head"), store.events)
    }

    @Test
    fun headIsNotWrittenWhenTheCommitIsRejected() {
        val store = Store()
        val publisher = FrameworkConfigPublisher()
        publisher.publish(config(true), store)
        val previousHead = store.head
        store.accept = false
        assertThrows(IllegalStateException::class.java) { publisher.publish(config(false), store) }
        assertEquals(previousHead, store.head)
    }

    @Test
    fun failedHeadWriteDoesNotFailPublication() {
        val store = Store().apply { failHead = true }
        FrameworkConfigPublisher().publish(config(true), store)
        assertNotNull(store.snapshot)
        assertNull(store.head)
    }

    @Test
    fun headFileIsOutsideThePublicationCleanup() {
        assertFalse(FrameworkConfigChannel.isConfigFile(FrameworkConfigChannel.HEAD_FILE))
    }

    @Test
    fun failedPublicationPreservesPreviousSnapshotAndFile() {
        val store = Store()
        val publisher = FrameworkConfigPublisher()
        val payload = Json.encodeToString(SpoofConfig(simMode = "x".repeat(140_000)))
        publisher.publish(payload, store)
        val previous = store.snapshot
        val previousFiles = store.files.keys.toSet()
        store.accept = false
        assertThrows(IllegalStateException::class.java) { publisher.publish(payload, store) }
        assertEquals(previous, store.snapshot)
        assertTrue(store.files.keys.containsAll(previousFiles))
        store.accept = true
        publisher.publish(config(false), store)
        assertTrue(store.files.isEmpty())
    }

    @Test
    fun incompleteFileIsNeverPublished() {
        val store = Store()
        store.snapshot = "previous"
        store.failWrite = true
        assertThrows(IllegalStateException::class.java) {
            FrameworkConfigPublisher().publish("x".repeat(140_000), store)
        }
        assertEquals("previous", store.snapshot)
        assertEquals(listOf("file"), store.events)
    }

    @Test
    fun cleanupKeepsUnrelatedFrameworkFiles() {
        val store = Store()
        store.files["user-export.json"] = byteArrayOf(1)
        val publisher = FrameworkConfigPublisher()
        publisher.publish("x".repeat(140_000), store)
        assertEquals(2, store.files.size)
        publisher.publish(config(false), store)
        assertEquals(setOf("user-export.json"), store.files.keys)
    }
}
