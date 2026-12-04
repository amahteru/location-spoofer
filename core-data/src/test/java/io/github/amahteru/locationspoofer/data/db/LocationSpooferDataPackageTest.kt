package io.github.amahteru.locationspoofer.data.db

import io.github.amahteru.locationspoofer.data.model.SavedLocation
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSpooferDataPackageTest {
    @Test
    fun `未勾选密钥时导出的 JSON 不包含任何密钥内容`() {
        val pkg =
            LocationSpooferDataPackage(
                savedLocations = listOf(SavedLocation("家", 31.0, 121.0)),
                settings = ExportedSettings(altitude = "25.0", satelliteCount = "20"),
                apiKeys = null,
            )

        val text = DataPackageCodec.encode(pkg)

        assertTrue(text.contains("\"apiKeys\": null"))
        listOf(
                "amapApiKey",
                "baiduApiKey",
                "googleApiKey",
                "wigleApiToken",
                "opencellidApiToken",
            )
            .forEach { field ->
                assertFalse("导出文件里不应出现密钥字段 $field", text.contains(field))
            }
    }

    @Test
    fun `勾选密钥时导出的 JSON 才会带上密钥`() {
        val pkg =
            LocationSpooferDataPackage(apiKeys = ExportedApiKeys(amapApiKey = "test-amap-key"))
        val text = DataPackageCodec.encode(pkg)
        assertTrue(text.contains("amapApiKey"))
        assertTrue(text.contains("test-amap-key"))
    }

    @Test
    fun `新格式可以完整往返序列化`() {
        val original =
            LocationSpooferDataPackage(
                savedLocations = listOf(SavedLocation("家", 31.0, 121.0)),
                settings =
                    ExportedSettings(
                        mockWifi = false,
                        mockCell = true,
                        mockBluetooth = false,
                        enableJitter = false,
                        altitude = "12.5",
                        satelliteCount = "18",
                        mapType = "SATELLITE",
                        mapEngine = "AMAP",
                    ),
                apiKeys = ExportedApiKeys(baiduApiKey = "bd-key"),
            )

        val restored = DataPackageCodec.decode(DataPackageCodec.encode(original))

        assertEquals(original.settings, restored.settings)
        assertEquals(original.apiKeys, restored.apiKeys)
        assertEquals(original.savedLocations, restored.savedLocations)
    }

    @Test
    fun `导出文件带格式版本号`() {
        val text = DataPackageCodec.encode(LocationSpooferDataPackage())
        assertTrue(text.contains("\"formatVersion\": ${DataPackageCodec.FORMAT_VERSION}"))
    }

    @Test
    fun `未带版本号的备份按当前格式读取`() {
        val restored =
            DataPackageCodec.decode("""{"savedLocations":[{"name":"家","lat":31.0,"lng":121.0}]}""")
        assertEquals(listOf(SavedLocation("家", 31.0, 121.0)), restored.savedLocations)
    }

    @Test
    fun `更新版本的备份会被拒绝`() {
        val error =
            assertThrows(UnsupportedDataPackageVersionException::class.java) {
                DataPackageCodec.decode(
                    """{"formatVersion":${DataPackageCodec.FORMAT_VERSION + 1}}"""
                )
            }
        assertEquals(DataPackageCodec.FORMAT_VERSION + 1, error.version)
    }

    @Test
    fun `未知字段按严格模式拒绝`() {
        assertThrows(SerializationException::class.java) {
            DataPackageCodec.decode(
                """{"formatVersion":${DataPackageCodec.FORMAT_VERSION},"unknown":1}"""
            )
        }
    }
}
