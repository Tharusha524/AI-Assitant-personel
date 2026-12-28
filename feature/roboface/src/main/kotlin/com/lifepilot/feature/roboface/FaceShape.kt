package com.lifepilot.feature.roboface

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The shape of the RoboFace head, built from math (no picture): its outline, how far each part
 * sticks out, and how light or dark the skin is there.
 *
 * The head is a 3D surface ([height]) lit by a light just above the viewer, so the shadows
 * beside the nose, in the eye sockets and under the lips and chin come from its shape. Brows
 * and nostrils are painted on top. [FaceMesh] lays the net of lines over it.
 *
 * Coordinates: u goes across (the head's half-width is 1, + is to the right on screen),
 * v goes down (0 is the eye line, the chin is at [BOTTOM]). Plain Kotlin, so it is tested.
 */
internal object FaceShape {
    const val TOP = -1.467f
    const val BOTTOM = 1.57f
    const val EYE_X = 0.43f
    const val EYE_W = 0.225f
    private const val EYE_UP = 0.080f
    private const val EYE_DOWN = 0.056f
    const val MOUTH_Y = 0.912f
    const val MOUTH_W = 0.37f

    // The light: from the front, a little above. HALF is halfway between it and the viewer.
    private val LIGHT = unit(-0.30f, 1f)
    private val HALF = unit(LIGHT[0], LIGHT[1] + 1f)

    private val BROW_X = floatArrayOf(0.10f, 0.25f, 0.42f, 0.60f, 0.74f)
    private val BROW_Y = floatArrayOf(-0.165f, -0.235f, -0.285f, -0.25f, -0.17f)
    private val BROW_THICK_X = floatArrayOf(0.10f, 0.20f, 0.45f, 0.74f)
    private val BROW_THICK = floatArrayOf(0.030f, 0.042f, 0.034f, 0.014f)
    private val SIDES = intArrayOf(-1, 1)

    /** Half the head's width at height [v]: round skull, straight cheeks, jaw, round chin. */
    fun halfWidth(v: Float): Float {
        if (v < -0.36f) return root(1f - sq((v + 0.36f) / 1.107f))
        val side = 1f - 0.23f * ((v + 0.36f) / 1.41f).coerceIn(0f, 1.35f).pow(1.4f)
        if (v < 0.98f) return side
        return side * root(1f - ((v - 0.98f) / 0.59f).coerceIn(0f, 1f).pow(1.75f))
    }

    /** How far the face sticks out towards the viewer at (u, v). */
    fun height(u: Float, v: Float): Float {
        val x = (abs(u) / max(halfWidth(v), 0.03f)).coerceAtMost(1f)
        // Head: rounded across, curving back at the top and turning under at the chin.
        val depth = (if (v < -0.36f) 0.95f * root(1f - sq((v + 0.36f) / 1.15f)) else 0.95f - 0.05f * smooth((v + 0.36f) / 1.5f)) -
            0.42f * ((v - 1.34f) / 0.23f).coerceIn(0f, 1f).pow(2.6f)
        var z = depth * root(1f - x.pow(3.1f))
        // Brow ridge, eye sockets, eyeballs, cheekbones and the hollows below them.
        z += 0.035f * both(u, v, 0.36f, -0.27f, 0.24f, 0.085f) + 0.02f * blob(u, v, 0f, -0.25f, 0.16f, 0.12f)
        z -= 0.13f * both(u, v, 0.36f, -0.05f, 0.20f, 0.13f)
        z += 0.055f * both(u, v, EYE_X, 0f, 0.19f, 0.10f)
        z += 0.05f * both(u, v, 0.55f, 0.30f, 0.20f, 0.16f)
        z -= 0.035f * both(u, v, 0.55f, 0.85f, 0.16f, 0.25f)
        // Nose: a ridge that grows towards the tip, the round tip, wings and nostrils.
        val t = ((v + 0.12f) / 0.62f).coerceIn(0f, 1f)
        val ridge = (0.05f + 0.12f * t.pow(1.3f)) * smooth((v + 0.32f) / 0.25f) * smooth((0.69f - v) / 0.20f)
        if (ridge > 0f) z += ridge * exp(-(abs(u) / (0.105f + 0.045f * t)).pow(2.2f))
        z += 0.060f * blob(u, v, 0f, 0.52f, 0.125f, 0.10f)
        z += 0.060f * both(u, v, 0.165f, 0.53f, 0.062f, 0.075f)
        z -= 0.030f * both(u, v, 0.085f, 0.605f, 0.045f, 0.022f)
        // Mouth: a soft mound, the lips, the groove above and the crease below, then the chin.
        z += 0.035f * blob(u, v, 0f, 0.88f, 0.36f, 0.20f) + lips(u, v)
        z -= 0.010f * blob(u, v, 0f, 0.74f, 0.045f, 0.07f)
        z -= 0.026f * blob(u, v, 0f, 1.10f, 0.22f, 0.065f)
        z += 0.050f * blob(u, v, 0f, 1.32f, 0.27f, 0.15f)
        return z
    }

    /** How far the lips stand out: an upper lip with a cupid's bow, a fuller lower lip. */
    private fun lips(u: Float, v: Float): Float {
        val m = abs(u) / MOUTH_W
        if (m >= 1f || v < MOUTH_Y - 0.1f || v > MOUTH_Y + 0.13f) return 0f
        val k = sqrt(1f - m * m)
        val top = MOUTH_Y - (0.092f - 0.022f * gauss(u / 0.045f)) * k.pow(1.1f)
        val bottom = MOUTH_Y + 0.125f * k.pow(0.8f)
        val pi = PI.toFloat()
        return when {
            v > top && v < MOUTH_Y -> sin(pi * (v - top) / (MOUTH_Y - top)) * 0.034f * k
            v >= MOUTH_Y && v < bottom -> sin(pi * (v - MOUTH_Y) / (bottom - MOUTH_Y)).coerceAtLeast(0f).pow(0.8f) * 0.050f * k
            else -> 0f
        }
    }

    /** How bright the skin is at (u, v), 0 (shadow) to 1.2 (shining). */
    fun shade(u: Float, v: Float): Float {
        // The surface's slope gives its direction; facing the light is bright.
        val e = 0.004f
        val nx = -(height(u + e, v) - height(u - e, v)) / (2 * e)
        val ny = -(height(u, v + e) - height(u, v - e)) / (2 * e)
        val len = sqrt(nx * nx + ny * ny + 1f)
        val lit = ((ny * LIGHT[0] + LIGHT[1]) / len).coerceIn(0f, 1f)
        val shine = ((ny * HALF[0] + HALF[1]) / len).coerceIn(0f, 1f)
        var b = 0.05f + 0.80f * lit.pow(1.7f) + 0.14f * shine.pow(16f)
        b *= 1f - 0.30f * smooth((-0.55f - v) / 0.75f)
        val x = abs(u) / max(halfWidth(v), 0.03f)
        b = b * (1f - 0.10f * smooth((x - 0.6f) / 0.4f)) + 0.09f * smooth((x - 0.5f) / 0.3f) * smooth((1.1f - x) / 0.2f)

        // What the light cannot make: brows, the shadow by the nose and the eyelid's fold.
        for (s in SIDES) {
            val w = s * u
            if (w > 0f) {
                val away = abs(v - between(w, BROW_X, BROW_Y)) / between(w, BROW_THICK_X, BROW_THICK)
                if (away < 2.5f) b -= 0.30f * exp(-away * away * away) * smooth((w - 0.10f) / 0.08f) * smooth((0.74f - w) / 0.12f)
                b -= 0.10f * gauss((v + 0.13f - 0.10f * sq((w - EYE_X) / 0.28f)) / 0.018f) * smooth((0.25f - abs(w - EYE_X)) / 0.1f)
            }
            b -= 0.13f * blob(u, v, s * 0.25f, -0.06f, 0.09f, 0.10f)
        }
        b -= 0.38f * both(u, v, 0.092f, 0.600f, 0.046f, 0.022f) // nostrils
        b -= 0.20f * both(u, v, 0.238f, 0.535f, 0.022f, 0.06f) // beside the wings
        // Darker lips, the line between them and the dimples at the corners.
        b -= 2.6f * lips(u, v)
        b -= 0.35f * gauss((v - MOUTH_Y - 0.006f * gauss(u / 0.08f)) / 0.011f) * smooth((MOUTH_W + 0.02f - abs(u)) / 0.08f)
        b -= 0.08f * both(u, v, MOUTH_W + 0.03f, MOUTH_Y + 0.01f, 0.05f, 0.05f)
        return b.coerceIn(0f, 1.2f)
    }

    /** Where the upper eyelid is at [u] for the eye on [side] (-1 left, 1 right). */
    fun eyeTop(u: Float, side: Int, eyesOpen: Float): Float {
        val x = (u - side * EYE_X) / EYE_W
        val open = -EYE_UP * lidCurve(x).pow(0.75f) + tilt(x, side)
        val lower = eyeBottom(u, side)
        return lower + (open - lower) * eyesOpen.coerceIn(0f, 1f)
    }

    /** Where the lower eyelid is at [u]. */
    fun eyeBottom(u: Float, side: Int): Float {
        val x = (u - side * EYE_X) / EYE_W
        return EYE_DOWN * lidCurve(x).pow(0.85f) + tilt(x, side)
    }

    private fun lidCurve(x: Float) = (1f - x * x).coerceIn(0f, 1f)

    // The outer corners sit a little higher than the inner ones.
    private fun tilt(x: Float, side: Int) = -0.018f * x * side

    fun blob(u: Float, v: Float, cu: Float, cv: Float, su: Float, sv: Float): Float {
        val e = sq((u - cu) / su) + sq((v - cv) / sv)
        return if (e > 12f) 0f else exp(-e)
    }

    /** The same soft shape on both sides of the face. */
    private fun both(u: Float, v: Float, cu: Float, cv: Float, su: Float, sv: Float): Float =
        blob(u, v, cu, cv, su, sv) + blob(u, v, -cu, cv, su, sv)

    fun gauss(t: Float): Float = if (abs(t) > 3.5f) 0f else exp(-t * t)

    /** The value at [x] on the line through the points ([xs], [ys]). */
    fun between(x: Float, xs: FloatArray, ys: FloatArray): Float {
        if (x <= xs[0]) return ys[0]
        for (i in 1 until xs.size) {
            if (x <= xs[i]) return ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / (xs[i] - xs[i - 1])
        }
        return ys.last()
    }

    private fun unit(y: Float, z: Float): FloatArray {
        val l = sqrt(y * y + z * z)
        return floatArrayOf(y / l, z / l)
    }

    private fun root(x: Float) = sqrt(x.coerceAtLeast(0f))
    private fun sq(x: Float) = x * x
}

internal fun smooth(v: Float): Float {
    val t = v.coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}
