/*
 * Ported and adapted from QubeVM (https://github.com/rhn-1k/QubeVM)
 * Copyright (C) Rhn 2026
 * Licensed under GNU General Public License (GPL-2.0-or-later / GPL-3.0)
 */
package com.example.engine

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Accumulates scaled fractional trackpad deltas and emits whole-pixel integer steps while carrying
 * the sub-pixel remainder forward so fine cursor positioning is never rounded away.
 *
 * Includes a ballistic velocity curve (`updateTrackpadDelta`) normalized by display density and
 * VM framebuffer size so slow micro-nudges offer pinpoint accuracy while fast swipes glide
 * smoothly across the entire desktop.
 */
class PointerAcceleration(initialScale: Float = 1.4f) {

    var speedScale: Float = initialScale.coerceIn(0.3f, 3.0f)
        set(value) {
            field = value.coerceIn(0.3f, 3.0f)
        }

    private var accumX = 0f
    private var accumY = 0f

    fun clear() {
        accumX = 0f
        accumY = 0f
    }

    fun updateDx(dx: Float): Float {
        accumX += speedScale * dx
        val result = if (accumX >= 0f) floor(accumX) else ceil(accumX)
        accumX -= result
        return result
    }

    fun updateDy(dy: Float): Float {
        accumY += speedScale * dy
        val result = if (accumY >= 0f) floor(accumY) else ceil(accumY)
        accumY -= result
        return result
    }

    /**
     * Smooth ballistic 2D trackpad glide step:
     * - Converts Android raw touch pixels into density-independent dp (`dxPx / density`)
     * - Scales smoothly with VM framebuffer resolution (`fbWidth / 960f`)
     * - Applies a 3-zone smoothstep velocity curve based on finger speed in dp/ms:
     *   * Micro precision (< 0.25 dp/ms): ~0.62x gain for steady small-target clicking
     *   * Normal glide (0.25 .. 1.20 dp/ms): smooth ramp from 0.62x -> 1.45x
     *   * Fast flick (> 1.20 dp/ms): smooth ramp up to 2.35x for effortless corner-to-corner traversal
     */
    fun updateTrackpadDelta(
        dxPx: Float,
        dyPx: Float,
        density: Float,
        fbWidth: Int,
        fbHeight: Int,
        dtMs: Long
    ): Pair<Float, Float> {
        val safeDensity = density.coerceAtLeast(1f)
        val dxDp = dxPx / safeDensity
        val dyDp = dyPx / safeDensity
        val clampedDt = dtMs.coerceIn(4L, 50L).toFloat()
        val distDp = hypot(dxDp, dyDp)
        val speedDpPerMs = distDp / clampedDt

        val gain = ballisticGain(speedDpPerMs)
        val resScale = ((maxOf(fbWidth, fbHeight).coerceIn(640, 3840)) / 960f).coerceIn(0.8f, 2.2f)
        // Base 2.2 VM-pixels per dp makes normal 1.0x swipe comfortably span ~55% of desktop width
        val effectiveScale = speedScale * gain * resScale * (2.2f / safeDensity)

        accumX += dxPx * effectiveScale
        accumY += dyPx * effectiveScale
        val stepX = if (accumX >= 0f) floor(accumX) else ceil(accumX)
        val stepY = if (accumY >= 0f) floor(accumY) else ceil(accumY)
        accumX -= stepX
        accumY -= stepY
        return stepX to stepY
    }

    companion object {
        fun ballisticGain(speedDpPerMs: Float): Float {
            val v = speedDpPerMs.coerceAtLeast(0f)
            return when {
                v <= 0.25f -> 0.62f
                v <= 1.20f -> {
                    val t = (v - 0.25f) / (1.20f - 0.25f)
                    val smooth = t * t * (3f - 2f * t)
                    0.62f + smooth * (1.45f - 0.62f)
                }
                else -> {
                    val t = ((v - 1.20f) / 1.80f).coerceIn(0f, 1f)
                    val smooth = t * t * (3f - 2f * t)
                    1.45f + smooth * (2.35f - 1.45f)
                }
            }
        }
    }
}
