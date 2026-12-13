package com.bxc.voidline.data.video

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Frame-by-frame plan for a clip. Frames are sampled at [fps]; the AI step runs only on keyframes
 * (every [keyEvery] frames) and frames in between are crossfaded from the two nearest processed keyframes.
 * That cuts AI calls and flicker. Local effects always run on every frame.
 */
data class FramePlan(
    val durationMs: Long,
    val fps: Int,
    val keyEvery: Int,
    val aiEnabled: Boolean,
    /** 0..0.8: how much of the previous output frame is blended into the current one (deflicker). */
    val temporalBlend: Float,
) {
    val frameCount: Int get() = max(1, ceil(durationMs * fps / 1000.0).toInt())

    fun timeUs(i: Int): Long = i * 1_000_000L / fps

    fun isKey(i: Int): Boolean = i % keyEvery == 0 || i == frameCount - 1

    val keyframes: List<Int> get() = (0 until frameCount).filter { isKey(it) }

    /** For a non-key frame: (previous key, next key, weight of next 0..1). */
    fun between(i: Int): Triple<Int, Int, Float> {
        val prev = (i / keyEvery) * keyEvery
        val next = min(prev + keyEvery, frameCount - 1)
        val w = if (next == prev) 0f else (i - prev).toFloat() / (next - prev)
        return Triple(prev, next, w)
    }

    val aiCalls: Int get() = if (aiEnabled) keyframes.size else 0

    fun estimate(costPerCallUsd: Double, secondsPerAiCall: Double = 25.0, secondsPerLocalFrame: Double = 0.4) = Estimate(
        frames = frameCount, aiCalls = aiCalls, costUsd = aiCalls * costPerCallUsd,
        minutes = (aiCalls * secondsPerAiCall + frameCount * secondsPerLocalFrame) / 60.0,
    )

    data class Estimate(val frames: Int, val aiCalls: Int, val costUsd: Double, val minutes: Double)

    companion object {
        val FPS_OPTIONS = listOf(4, 6, 8, 12, 15, 24)
        val KEY_OPTIONS = listOf(1, 2, 3, 4, 6)
        /** Hard cap so one job cannot run away with calls. */
        const val MAX_FRAMES = 1800
    }
}
