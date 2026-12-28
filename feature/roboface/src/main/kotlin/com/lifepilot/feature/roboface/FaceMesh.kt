package com.lifepilot.feature.roboface

import com.lifepilot.feature.roboface.FaceShape.BOTTOM
import com.lifepilot.feature.roboface.FaceShape.EYE_W
import com.lifepilot.feature.roboface.FaceShape.EYE_X
import com.lifepilot.feature.roboface.FaceShape.MOUTH_W
import com.lifepilot.feature.roboface.FaceShape.MOUTH_Y
import com.lifepilot.feature.roboface.FaceShape.TOP
import com.lifepilot.feature.roboface.FaceShape.gauss
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The net of points over the head. Rows and columns bend around the eyes, nose and mouth like
 * the net on a 3D model. The net is cut along the eye line and the mouth line (two rows at
 * the same place), so the eyelids and lips can open.
 *
 * How each point moves for a blink, an open mouth and a smile is worked out once; [place]
 * then only adds these up, so a frame is cheap. Plain Kotlin, so it is tested.
 */
internal class FaceMesh {
    private val levels: FloatArray

    /** The row of the upper eyelids; the next row is the lower eyelids. */
    val eyeRow: Int

    /** The row of the upper lip's edge; the next row is the lower lip's edge. */
    val mouthRow: Int

    init {
        // Rows are closer together at the eyes, nose and mouth.
        val n = 3000
        val sum = FloatArray(n + 1)
        fun v(i: Int) = TOP + (BOTTOM - TOP) * i / n
        for (i in 1..n) sum[i] = sum[i - 1] + density(v(i))
        fun at(share: Float): Float {
            val i = sum.indexOfFirst { it >= share * sum[n] }.coerceAtLeast(0)
            return v(i)
        }
        fun shareAt(level: Float) = sum[((level - TOP) / (BOTTOM - TOP) * n).roundToInt()] / sum[n]
        val eye = shareAt(0f)
        val mouth = shareAt(MOUTH_Y)
        // Even counts, so every second row is a drawn line and the cuts are lines too.
        val above = 2 * (ROWS * eye / 2).roundToInt()
        val middle = 2 * (ROWS * (mouth - eye) / 2).roundToInt()
        val below = ROWS - above - middle
        eyeRow = above
        mouthRow = above + 1 + middle
        levels = FloatArray(ROWS + 3) { r ->
            when {
                r == eyeRow || r == eyeRow + 1 -> 0f
                r == mouthRow || r == mouthRow + 1 -> MOUTH_Y
                r < eyeRow -> at(eye * r / above)
                r < mouthRow -> at(eye + (mouth - eye) * (r - eyeRow - 1) / middle)
                else -> at(mouth + (1f - mouth) * (r - mouthRow - 1) / below)
            }
        }
        levels[0] = TOP
        levels[ROWS + 2] = BOTTOM
    }

    val rows = levels.size
    val cols = COLS + 1

    private val u = FloatArray(rows * cols)
    private val v = FloatArray(rows * cols)
    private val z = FloatArray(rows * cols)
    private val blink = FloatArray(rows * cols)
    private val jaw = FloatArray(rows * cols)
    private val smiles = FloatArray(rows * cols)

    init {
        val p = FloatArray(2)
        for (r in 0 until rows) for (c in 0 until cols) {
            val i = r * cols + c
            point(r.toFloat(), c.toFloat(), p)
            u[i] = p[0]
            v[i] = p[1]
            z[i] = FaceShape.height(p[0], p[1])
            val s = across(c.toFloat())
            val part = partOf(r)
            // Every movement is a straight line, so its end point is all that is needed.
            blink[i] = warp(s, levels[r], part, 0f, 0f, 0f, p)[1] - v[i]
            jaw[i] = warp(s, levels[r], part, 1f, 1f, 0f, p)[1] - v[i]
            smiles[i] = warp(s, levels[r], part, 1f, 0f, 1f, p)[1] - v[i]
        }
    }

    /**
     * Puts every point in its place, as x, y pairs in [out], row by row. [turn] and [nod] are
     * small angles (radians) the head is turned by.
     */
    fun place(out: FloatArray, eyesOpen: Float, mouthOpen: Float, smile: Float, turn: Float, nod: Float, cx: Float, cy: Float, half: Float) {
        val closed = 1f - eyesOpen
        val ct = cos(turn); val st = sin(turn)
        val cn = cos(nod); val sn = sin(nod)
        for (i in u.indices) {
            val y = v[i] + closed * blink[i] + mouthOpen * jaw[i] + smile * smiles[i]
            out[2 * i] = cx + (u[i] * ct + z[i] * st) * half
            out[2 * i + 1] = cy + (y * cn + z[i] * sn) * half
        }
    }

    /**
     * The resting place (u, v) of the point at a row and column that may lie between the net's
     * own. Inside a cut it stays on the nearer edge, so the skin is not smeared across it.
     */
    fun point(row: Float, col: Float, out: FloatArray): FloatArray {
        var r = row.coerceIn(0f, rows - 1f)
        for (cut in intArrayOf(eyeRow, mouthRow)) if (r > cut && r < cut + 1) r = if (r < cut + 0.5f) cut.toFloat() else cut + 1f
        val low = r.toInt().coerceAtMost(rows - 1)
        val high = (low + 1).coerceAtMost(rows - 1)
        val level = levels[low] + (levels[high] - levels[low]) * (r - low)
        return warp(across(col), level, partOf(low), 1f, 0f, 0f, out)
    }

    /** 0 above the eyes, 1 between eyes and mouth, 2 below the mouth. */
    private fun partOf(row: Int) = if (row <= eyeRow) 0 else if (row <= mouthRow) 1 else 2

    private fun across(col: Float): Float {
        val q = 2f * col / COLS - 1f
        return 0.80f * q + 0.20f * sin(q * PI.toFloat() / 2)
    }

    private fun density(v: Float) = 0.55f + 1.5f * gauss(v / 0.17f) + 1.0f * gauss((v - 0.55f) / 0.22f) +
        1.2f * gauss((v - MOUTH_Y) / 0.17f) + 0.35f * smooth((v + 0.6f) / 0.4f)

    /** Where the point at [s] (-1..1 across) on the row at height [level] lies on the face. */
    private fun warp(s: Float, level: Float, part: Int, eyes: Float, mouth: Float, smile: Float, out: FloatArray): FloatArray {
        // A square net pulled into a disc, then into the head's outline: rows arch over the
        // forehead and under the chin.
        val t = if (level < 0f) level / -TOP else level / BOTTOM
        val x = s * sqrt(1f - t * t / 2)
        val y = t * sqrt(1f - s * s / 2 * (1f - (1f - s * s) * (1f - t * t)))
        var v = if (y < 0f) -y * TOP else y * BOTTOM
        val side = sqrt(1f - y * y)
        var u = if (side < 0.002f) 0f else x * FaceShape.halfWidth(v) / side
        // Nose: the lines spread over it and crowd at its sides and base.
        val q = sq(u / 0.21f) + sq((v - 0.47f) / 0.2f)
        u *= 1f + 0.42f * gauss(q)
        v -= (v - 0.605f) * 0.55f * gauss(u / 0.2f) * gauss((v - 0.605f) / 0.07f)
        val au = abs(u)
        // Mouth: the rows meet at its corners, and its own row is straight.
        v += (MOUTH_Y - level) * 0.72f * gauss((au - MOUTH_W - 0.01f) / 0.12f) * gauss((level - MOUTH_Y) / 0.17f) +
            (level - v) * gauss((level - MOUTH_Y) / 0.12f) * smooth((0.75f - au) / 0.3f)
        // Eyes: the rows meet at the corners and part around the opening.
        for (c in SIDES) {
            for (e in SIDES) v -= v * 0.45f * gauss((u - c * EYE_X - e * EYE_W * 1.05f) / 0.075f) * gauss(level / 0.13f)
        }
        val near = exp(-(abs(level) / 0.20f).pow(1.35f))
        for (c in SIDES) {
            val d = abs(u - c * EYE_X) / EYE_W
            val lid = if (part == 0) FaceShape.eyeTop(u, c, eyes) else FaceShape.eyeBottom(u, c)
            v += lid * near * if (d < 1f) 1f else gauss((d - 1f) / 0.2f)
        }
        // The jaw drops with everything below the lips; a smile lifts the corners.
        val w = (1f - sq(u / MOUTH_W)).coerceIn(0f, 1f)
        if (part == 2) {
            val close = exp(-sq((level - MOUTH_Y) / 0.12f))
            v += mouth * JAW * (w.pow(0.6f) * close + smooth(1f - au / 0.85f) * (1f - close))
        } else {
            v -= mouth * 0.02f * w * gauss((level - MOUTH_Y) / 0.1f)
        }
        v -= 0.045f * smile * sq(u / MOUTH_W).coerceAtMost(1.6f) * gauss((au - MOUTH_W) / 0.16f) * gauss((level - MOUTH_Y) / 0.16f)
        out[0] = u
        out[1] = v
        return out
    }

    private fun sq(x: Float) = x * x

    companion object {
        const val COLS = 72
        private const val ROWS = 100

        /** How far the lower lip drops when the mouth is wide open. */
        private const val JAW = 0.14f
        private val SIDES = intArrayOf(-1, 1)
    }
}
