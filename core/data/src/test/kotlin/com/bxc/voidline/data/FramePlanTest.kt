package com.bxc.voidline.data

import com.bxc.voidline.data.video.FramePlan
import org.junit.Assert.*
import org.junit.Test

class FramePlanTest {
    @Test fun countsKeyframesAndInterpolation() {
        val p = FramePlan(durationMs = 30_000, fps = 8, keyEvery = 3, aiEnabled = true, temporalBlend = 0.3f)
        assertEquals(240, p.frameCount)
        assertEquals(375_000L, p.timeUs(3))
        assertTrue(p.isKey(0)); assertFalse(p.isKey(1)); assertTrue(p.isKey(3)); assertTrue(p.isKey(239))
        assertEquals(81, p.keyframes.size) // 0,3,...,237 plus the last frame
        assertEquals(Triple(3, 6, 1f / 3), p.between(4))
        assertEquals(Triple(237, 239, 0.5f), p.between(238))
        val e = p.estimate(0.04)
        assertEquals(81, e.aiCalls); assertEquals(3.24, e.costUsd, 1e-9)
    }

    @Test fun localOnlyHasNoCalls() {
        val p = FramePlan(10_000, 12, 1, aiEnabled = false, temporalBlend = 0f)
        assertEquals(120, p.frameCount); assertEquals(0, p.aiCalls); assertEquals(0.0, p.estimate(0.04).costUsd, 0.0)
        assertEquals(1, FramePlan(10, 4, 2, true, 0f).frameCount)
    }
}
