package io.github.amahteru.locationspoofer.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class CarrierNamesTest {

    @Test
    fun `maps every China mobile network code to its carrier`() {
        listOf(0, 2, 4, 7, 8).forEach { assertEquals("中国移动", CarrierNames.of(460, it)) }
        listOf(1, 6, 9).forEach { assertEquals("中国联通", CarrierNames.of(460, it)) }
        listOf(3, 5, 11).forEach { assertEquals("中国电信", CarrierNames.of(460, it)) }
        assertEquals("中国广电", CarrierNames.of(460, 15))
    }

    @Test
    fun `leaves unknown China network codes unnamed`() {
        assertEquals("", CarrierNames.of(460, 20))
    }

    @Test
    fun `never names a foreign network after a Chinese carrier`() {
        assertEquals("", CarrierNames.of(502, 12))
        assertEquals("", CarrierNames.of(310, 260))
        assertEquals("", CarrierNames.of(454, 0))
    }
}
