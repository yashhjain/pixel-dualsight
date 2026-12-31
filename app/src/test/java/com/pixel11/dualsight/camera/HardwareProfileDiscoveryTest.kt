package com.pixel11.dualsight.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareProfileDiscoveryTest {

    @Test
    fun compute35mmEquivalentMm_standardSmartphoneSensor() {
        // 6.8mm focal length on ~1/1.3" sensor (~9.8mm x 7.3mm, diag ~12.22mm -> crop ~3.54 -> ~24mm)
        val eq = HardwareProfileDiscovery.compute35mmEquivalentMm(6.8f, 9.8f, 7.3f)
        assertTrue("Expected ~24mm equivalent, got $eq", eq in 22..26)
    }

    @Test
    fun compute35mmEquivalentMm_invalidInputFallsBackTo24() {
        assertEquals(24, HardwareProfileDiscovery.compute35mmEquivalentMm(0f, 9.8f, 7.3f))
        assertEquals(24, HardwareProfileDiscovery.compute35mmEquivalentMm(6.8f, 0f, 7.3f))
    }

    @Test
    fun buildZoomStops_deduplicatesAndCapsAtSix() {
        val lenses = HardwareProfileDiscovery.buildDiscoveredLenses(0.5f, 30.0f)
        val stops = HardwareProfileDiscovery.buildZoomStops(0.5f, 30.0f, lenses)
        assertTrue(stops.size <= 6)
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 5.0f, 10.0f), stops)
    }

    @Test
    fun resolveLensForZoom_selectsExpectedLensAcrossRange() {
        val lenses = HardwareProfileDiscovery.buildDiscoveredLenses(0.5f, 10.0f)
        assertEquals("UW", HardwareProfileDiscovery.resolveLensForZoom(lenses, 0.6f)?.key)
        assertEquals("WIDE", HardwareProfileDiscovery.resolveLensForZoom(lenses, 1.0f)?.key)
        assertEquals("CROP_2X", HardwareProfileDiscovery.resolveLensForZoom(lenses, 2.1f)?.key)
        assertEquals("TELE", HardwareProfileDiscovery.resolveLensForZoom(lenses, 5.0f)?.key)
    }

    @Test
    fun formatZoomLabel_formatsIntegersAndDecimalsCleanly() {
        assertEquals("0.5x", HardwareProfileDiscovery.formatZoomLabel(0.5f))
        assertEquals("1x", HardwareProfileDiscovery.formatZoomLabel(1.0f))
        assertEquals("2.4x", HardwareProfileDiscovery.formatZoomLabel(2.41f))
        assertEquals("5x", HardwareProfileDiscovery.formatZoomLabel(5.02f))
    }

    @Test
    fun pickBestResolution_prefersMatchingAspectWithinPixelCap() {
        val sizes = listOf(
            HardwareProfileDiscovery.PixelSize(8000, 6000), // 48MP - above preview cap
            HardwareProfileDiscovery.PixelSize(4000, 3000), // 12MP 4:3
            HardwareProfileDiscovery.PixelSize(3840, 2160), // 8.3MP 16:9
            HardwareProfileDiscovery.PixelSize(1920, 1080)  // 2MP 16:9
        )
        val best16x9 = HardwareProfileDiscovery.pickBestPixelSize(sizes, 16f / 9f)
        val best4x3 = HardwareProfileDiscovery.pickBestPixelSize(sizes, 4f / 3f)
        assertEquals(3840, best16x9.width)
        assertEquals(2160, best16x9.height)
        assertEquals(4000, best4x3.width)
        assertEquals(3000, best4x3.height)
    }
}
