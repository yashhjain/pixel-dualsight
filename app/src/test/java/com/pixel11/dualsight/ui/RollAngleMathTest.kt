package com.pixel11.dualsight.ui

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RollAngleMathTest {

    @Test
    fun portraitUprightIsZeroDegrees() {
        val deg = RollAngleMath.computeDisplayRollDegrees(0f, 9.81f, Surface.ROTATION_0)
        assertEquals(0f, deg, 0.01f)
    }

    @Test
    fun landscape90LevelIsZeroDegrees() {
        // When rotated 90 degrees CCW, gravity acts along +X
        val deg = RollAngleMath.computeDisplayRollDegrees(9.81f, 0f, Surface.ROTATION_90)
        assertEquals(0f, deg, 0.01f)
    }

    @Test
    fun landscape270LevelIsZeroDegrees() {
        // When rotated 270 degrees CCW, gravity acts along -X
        val deg = RollAngleMath.computeDisplayRollDegrees(-9.81f, 0f, Surface.ROTATION_270)
        assertEquals(0f, deg, 0.01f)
    }

    @Test
    fun shortestAngleDeltaWrapsCleanlyAcross180() {
        val delta = RollAngleMath.shortestAngleDelta(175f, -175f)
        assertEquals(10f, delta, 0.01f)

        val smoothed = RollAngleMath.smoothAngle(175f, -175f, alpha = 0.5f)
        assertTrue("Expected smoothed angle near 180 or -180, got $smoothed", abs(abs(smoothed) - 180f) < 0.1f)
    }

    @Test
    fun magneticPipSnapSnapsToNearestHorizontalEdgeAndCorner() {
        val (leftX, topY) = StageGestureController.computeSnappedPosition(
            currentX = 120f,
            currentY = 55f,
            viewW = 300f,
            viewH = 380f,
            stageW = 1000f,
            stageH = 1600f,
            marginX = 20f,
            marginTop = 40f,
            marginBottom = 20f
        )
        assertEquals(20f, leftX, 0.01f)
        assertEquals(40f, topY, 0.01f)

        val (rightX, midY) = StageGestureController.computeSnappedPosition(
            currentX = 600f,
            currentY = 500f,
            viewW = 300f,
            viewH = 380f,
            stageW = 1000f,
            stageH = 1600f,
            marginX = 20f,
            marginTop = 40f,
            marginBottom = 20f
        )
        assertEquals(680f, rightX, 0.01f)
        assertEquals(500f, midY, 0.01f)
    }
}
