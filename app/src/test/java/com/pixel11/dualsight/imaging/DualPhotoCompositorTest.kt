package com.pixel11.dualsight.imaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DualPhotoCompositorTest {

    @Test
    fun centerCropWideSourceIntoSquareDest_trimsHorizontalEdges() {
        val rect = DualPhotoCompositor.computeCenterCropBounds(
            srcWidth = 1920,
            srcHeight = 1080,
            dstWidth = 500f,
            dstHeight = 500f
        )
        assertEquals(1080, rect.height)
        assertEquals(1080, rect.width)
        assertEquals(420, rect.left)
        assertEquals(0, rect.top)
        assertEquals(1500, rect.right)
        assertEquals(1080, rect.bottom)
    }

    @Test
    fun centerCropTallSourceIntoWideDest_trimsVerticalEdges() {
        val rect = DualPhotoCompositor.computeCenterCropBounds(
            srcWidth = 1080,
            srcHeight = 1920,
            dstWidth = 720f,
            dstHeight = 480f
        )
        assertEquals(1080, rect.width)
        assertEquals(720, rect.height)
        assertEquals(0, rect.left)
        assertEquals(600, rect.top)
        assertEquals(1080, rect.right)
        assertEquals(1320, rect.bottom)
    }

    @Test
    fun centerCropWithDigitalZoom2x_halvesCropRegionCentered() {
        val rect = DualPhotoCompositor.computeCenterCropBounds(
            srcWidth = 1000,
            srcHeight = 1000,
            dstWidth = 400f,
            dstHeight = 400f,
            digitalZoomScale = 2.0f
        )
        assertEquals(500, rect.width)
        assertEquals(500, rect.height)
        assertEquals(250, rect.left)
        assertEquals(250, rect.top)
    }

    @Test
    fun centerCropHandlesZeroSourceSafely() {
        val rect = DualPhotoCompositor.computeCenterCropBounds(
            srcWidth = 0,
            srcHeight = 0,
            dstWidth = 100f,
            dstHeight = 100f
        )
        assertTrue(rect.width >= 1)
        assertTrue(rect.height >= 1)
    }
}
