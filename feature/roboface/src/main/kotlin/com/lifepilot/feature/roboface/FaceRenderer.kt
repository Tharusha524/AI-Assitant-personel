package com.lifepilot.feature.roboface

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.lifepilot.agent.presence.Presence
import com.lifepilot.feature.roboface.FaceShape.between
import com.lifepilot.feature.roboface.FaceShape.gauss
import java.util.stream.IntStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Brightness (0..1.2) to the head's blues: navy in the shadows, sky blue on lit skin. */
private object Skin {
    private val at = floatArrayOf(0f, 0.25f, 0.5f, 0.78f, 1f, 1.2f)
    private val red = floatArrayOf(12f, 18f, 24f, 38f, 120f, 205f)
    private val green = floatArrayOf(14f, 44f, 100f, 168f, 216f, 244f)
    private val blue = floatArrayOf(46f, 104f, 168f, 232f, 255f, 255f)

    /** [warm] 0..1 mixes in the pale light on the throat. */
    fun color(b: Float, warm: Float = 0f): Int {
        val k = 0.65f * warm
        fun mix(ramp: FloatArray, pale: Float) = (between(b, at, ramp) * (1 - k) + b * pale * k).roundToInt().coerceIn(0, 255)
        return Color.rgb(mix(red, 175f), mix(green, 200f), mix(blue, 205f))
    }
}

/**
 * Draws one RoboFace frame: drifting lights behind, then the neck, ears and head as smooth blue
 * skin with a net of thin lines over it, the eyes, and the thinking scan line or listening
 * rings. The skin is painted once, when this is made (slow, so make it off the main thread);
 * each frame only moves the net's points, and nothing is allocated.
 */
internal class FaceRenderer private constructor(private val density: Float) {
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val mesh = FaceMesh()
    private val head = Sheet(mesh.rows, mesh.cols, headSkin(), lineRows = headRows(), lineEvery = 2, fine = 10)
    private val neck = Sheet(NECK_ROWS + 1, NECK_COLS + 1, neckSkin(), lineRows = IntArray(NECK_ROWS / 2 + 1) { it * 2 }, lineEvery = 2, fine = 24)
    private val earSkin = earSkin()
    private val ears = List(2) { Sheet(EAR_ROWS + 1, EAR_COLS + 1, earSkin, lineRows = IntArray(EAR_ROWS / 2 + 1) { it * 2 }, lineEvery = 2, fine = 10) }
    private val backdrop = Backdrop(density)

    private val skinPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f
        color = Color.argb(190, 8, 14, 40)
    }
    private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(5, 9, 28) }
    private val mouthPath = Path()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 100f, intArrayOf(Color.argb(255, 0x50, 0xB4, 0xFF), Color.argb(90, 0x3C, 0x96, 0xFF), 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        xfermode = add
    }
    private val scleraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 100f, intArrayOf(Skin.color(0.80f), Skin.color(0.58f), Skin.color(0.18f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }
    private val irisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 100f,
            intArrayOf(Color.rgb(150, 235, 255), Color.rgb(150, 235, 255), Color.rgb(130, 225, 255), Color.rgb(40, 140, 235), Color.rgb(6, 24, 70)),
            floatArrayOf(0f, 0.40f, 0.45f, 0.80f, 1f), Shader.TileMode.CLAMP,
        )
    }
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.argb(60, 0, 30, 90)
    }
    private val streaks = FloatArray(22 * 4).also { a ->
        for (i in 0 until 22) {
            val angle = i * 2 * PI / 22
            a[i * 4] = (cos(angle) * 42).toFloat(); a[i * 4 + 1] = (sin(angle) * 42).toFloat()
            a[i * 4 + 2] = (cos(angle) * 94).toFloat(); a[i * 4 + 3] = (sin(angle) * 94).toFloat()
        }
    }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(3, 8, 24) }
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val lidShadePaint = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 1f, Color.argb(150, 0, 4, 20), 0, Shader.TileMode.CLAMP)
    }
    private val lashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.rgb(6, 10, 30)
    }
    private val upperLid = Path()
    private val lowerLid = Path()
    private val opening = Path()

    private val scanPaint = Paint().apply {
        shader = LinearGradient(0f, -1f, 0f, 1f, intArrayOf(0, Color.argb(150, 0x7F, 0xE0, 0xFF), 0), null, Shader.TileMode.CLAMP)
        xfermode = add
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.rgb(0x7F, 0xE0, 0xFF)
        xfermode = add
    }
    private val fadePaint = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 1f, 0, Color.BLACK, Shader.TileMode.CLAMP)
    }

    /** Slow, so call it off the main thread before the first [draw]. The bubble does not need it. */
    fun prepareNet() {
        (ears + head + neck).forEach { it.prepare() }
    }

    fun draw(canvas: Canvas, w: Float, h: Float, seconds: Double, motion: FaceMotion) {
        backdrop.draw(canvas, w, h, seconds, if (motion.presence == Presence.SORRY) 0.45f else 1f)

        // The whole head with its ears and shoulders; the chin stays above the buttons.
        val half = min(0.41f * w, 0.205f * h)
        val cx = w / 2
        val cy = 0.385f * h + 2f * density * motion.breath
        drawHead(canvas, cx, cy, half, motion)

        // The shoulders sink into the dark behind the buttons.
        canvas.save()
        canvas.translate(0f, 0.74f * h)
        canvas.scale(1f, 0.15f * h)
        canvas.drawRect(0f, 0f, w, 2f, fadePaint)
        canvas.restore()
    }

    /**
     * Only the head, with its middle at [cx], [cy] and [half] a face wide; also used alone by the
     * floating bubble. [net] draws the thin lines, which are too fine for a small face.
     */
    fun drawHead(canvas: Canvas, cx: Float, cy: Float, half: Float, motion: FaceMotion, net: Boolean = true) {
        val turn = motion.turn * MAX_TURN
        val nod = motion.nod * MAX_NOD
        drawRings(canvas, cx, cy, half, motion)

        placeNeck(neck.points, cx, cy, half)
        neck.draw(canvas, net)
        for (i in 0..1) {
            placeEar(ears[i].points, if (i == 0) -1 else 1, turn, nod, cx, cy, half)
            ears[i].draw(canvas, net)
        }
        mesh.place(head.points, motion.eyesOpen, motion.mouthOpen, motion.smile, turn, nod, cx, cy, half)
        head.draw(canvas, net)
        if (motion.mouthOpen > 0.02f) drawMouth(canvas)
        for (side in SIDES) drawEye(canvas, side, turn, nod, cx, cy, half, motion)

        if (motion.presence == Presence.THINKING) {
            // A scan line sweeps down the face.
            val p = (motion.sinceChange % 1.8f) / 1.8f
            canvas.save()
            canvas.translate(0f, cy + (FaceShape.TOP + p * (FaceShape.BOTTOM - FaceShape.TOP)) * half)
            canvas.scale(1f, 0.13f * half)
            canvas.drawRect(cx - 3f * half, -1f, cx + 3f * half, 1f, scanPaint)
            canvas.restore()
        }
    }

    /** Rings spread out from behind the head: listening (bigger when louder) and happy. */
    private fun drawRings(canvas: Canvas, cx: Float, cy: Float, half: Float, motion: FaceMotion) {
        when (motion.presence) {
            Presence.LISTENING -> for (k in 0 until 3) {
                val p = (motion.sinceChange * 0.7f + k / 3f) % 1f
                ringPaint.alpha = ((1f - p) * 200 * (0.6f + motion.level)).toInt().coerceIn(0, 255)
                canvas.drawCircle(cx, cy, half * (1.05f + 0.75f * p) + motion.level * 0.18f * half, ringPaint)
            }
            Presence.HAPPY -> if (motion.sinceChange < 1f) {
                ringPaint.alpha = ((1f - motion.sinceChange) * 230).toInt()
                canvas.drawCircle(cx, cy, half * (1f + motion.sinceChange), ringPaint)
            }
            else -> Unit
        }
    }

    /** The dark inside of the open mouth, between the two lip rows of the net. */
    private fun drawMouth(canvas: Canvas) {
        val cols = mesh.cols
        val p = head.points
        mouthPath.rewind()
        for (c in 0 until cols) {
            val i = 2 * (mesh.mouthRow * cols + c)
            if (c == 0) mouthPath.moveTo(p[i], p[i + 1]) else mouthPath.lineTo(p[i], p[i + 1])
        }
        for (c in cols - 1 downTo 0) {
            val i = 2 * ((mesh.mouthRow + 1) * cols + c)
            mouthPath.lineTo(p[i], p[i + 1])
        }
        mouthPath.close()
        canvas.drawPath(mouthPath, mouthPaint)
    }

    /** One eye: eyeball, glowing iris, pupil and a shine, cut to the eyelids' shape. */
    private fun drawEye(canvas: Canvas, side: Int, turn: Float, nod: Float, cx: Float, cy: Float, half: Float, motion: FaceMotion) {
        val ex = side * FaceShape.EYE_X
        // The eye turns with the head: it sits EYE_DEPTH in front of the head's middle.
        val dx = cx + EYE_DEPTH * sin(turn) * half
        val dy = cy + EYE_DEPTH * sin(nod) * half
        upperLid.rewind()
        lowerLid.rewind()
        opening.rewind()
        for (i in 0..LID_STEPS) {
            val u = ex + FaceShape.EYE_W * (2f * i / LID_STEPS - 1f)
            val x = dx + u * half
            val top = dy + FaceShape.eyeTop(u, side, motion.eyesOpen) * half
            val bottom = dy + FaceShape.eyeBottom(u, side) * half
            if (i == 0) {
                upperLid.moveTo(x, top); lowerLid.moveTo(x, bottom); opening.moveTo(x, top)
            } else {
                upperLid.lineTo(x, top); lowerLid.lineTo(x, bottom); opening.lineTo(x, top)
            }
        }
        for (i in LID_STEPS downTo 0) {
            val u = ex + FaceShape.EYE_W * (2f * i / LID_STEPS - 1f)
            opening.lineTo(dx + u * half, dy + FaceShape.eyeBottom(u, side) * half)
        }
        opening.close()

        val ix = dx + (ex + motion.gaze * 0.045f) * half
        val iy = dy - 0.008f * half
        if (motion.eyesOpen > 0.04f) {
            canvas.save()
            canvas.clipPath(opening)
            canvas.save()
            canvas.translate(dx + ex * half, dy)
            canvas.scale(0.24f * half / 100f, 0.13f * half / 100f)
            canvas.drawCircle(0f, 0f, 200f, scleraPaint)
            canvas.restore()
            canvas.save()
            canvas.translate(ix, iy)
            canvas.scale(0.080f * half / 100f, 0.080f * half / 100f)
            canvas.drawCircle(0f, 0f, 100f, irisPaint)
            canvas.drawLines(streaks, streakPaint)
            canvas.restore()
            // The pupil grows while listening.
            canvas.drawCircle(ix, iy, (0.032f + 0.007f * motion.level) * half, pupilPaint)
            canvas.drawCircle(ix - 0.024f * half, iy - 0.028f * half, 0.012f * half, shinePaint)
            canvas.save()
            canvas.translate(dx + (ex - FaceShape.EYE_W) * half, dy + FaceShape.eyeTop(ex, side, motion.eyesOpen) * half)
            canvas.scale(1f, 0.05f * half)
            canvas.drawRect(0f, 0f, 2 * FaceShape.EYE_W * half, 1f, lidShadePaint)
            canvas.restore()
            canvas.restore()
        }
        lashPaint.strokeWidth = 0.006f * half
        canvas.drawPath(lowerLid, lashPaint)
        lashPaint.strokeWidth = 0.014f * half
        canvas.drawPath(upperLid, lashPaint)

        val glow = (0.30f * motion.glow * motion.eyesOpen).coerceIn(0f, 1f)
        if (glow > 0.01f) {
            glowPaint.alpha = (glow * 255).toInt()
            canvas.save()
            canvas.translate(ix, iy)
            canvas.scale(0.20f * half / 100f, 0.20f * half / 100f)
            canvas.drawCircle(0f, 0f, 100f, glowPaint)
            canvas.restore()
        }
    }

    /**
     * A net of points with painted skin stretched over it. The thin lines are painted onto a
     * second, finer copy of the skin once: drawing thousands of lines in every frame was too
     * slow on a real phone. [fine] is that copy's dots per cell of the net.
     */
    private inner class Sheet(
        private val rows: Int,
        private val cols: Int,
        private val skin: Bitmap,
        private val lineRows: IntArray,
        private val lineEvery: Int,
        private val fine: Int,
    ) {
        val points = FloatArray(rows * cols * 2)
        private val netSkin by lazy(::paintNet)

        fun draw(canvas: Canvas, net: Boolean) {
            canvas.drawBitmapMesh(if (net) netSkin else skin, cols - 1, rows - 1, points, 0, null, 0, skinPaint)
        }

        /** Makes the skin with lines now, so the first frame does not wait for it. */
        fun prepare() {
            netSkin
        }

        private fun paintNet(): Bitmap {
            val w = (cols - 1) * fine
            val h = (rows - 1) * fine
            val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            canvas.drawBitmap(skin, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), skinPaint)
            for (r in lineRows) canvas.drawLine(0f, r * fine.toFloat(), w.toFloat(), r * fine.toFloat(), linePaint)
            for (c in 0 until cols step lineEvery) canvas.drawLine(c * fine.toFloat(), 0f, c * fine.toFloat(), h.toFloat(), linePaint)
            // Keeps the lines clean where the net is squeezed together, around the eyes and mouth.
            picture.setHasMipMap(true)
            return picture
        }
    }

    private fun headRows(): IntArray = (0 until mesh.rows).filter { r ->
        when {
            r <= mesh.eyeRow -> r % 2 == 0
            r <= mesh.mouthRow -> (r - mesh.eyeRow - 1) % 2 == 0
            else -> (r - mesh.mouthRow - 1) % 2 == 0
        }
    }.toIntArray()

    /** The head's skin, one picture row and column per 1/[DETAIL] of the net's. */
    private fun headSkin(): Bitmap {
        val w = FaceMesh.COLS * DETAIL
        val h = (mesh.rows - 1) * DETAIL
        val pixels = IntArray(w * h)
        // The slowest part of making the face, so the rows are shared between the phone's cores.
        IntStream.range(0, h).parallel().forEach { y ->
            val p = FloatArray(2)
            for (x in 0 until w / 2) {
                mesh.point((y + 0.5f) / DETAIL, (x + 0.5f) / DETAIL, p)
                val color = Skin.color(FaceShape.shade(p[0], p[1]))
                pixels[y * w + x] = color
                pixels[y * w + w - 1 - x] = color // both halves are the same
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun neckHalf(v: Float) = 0.735f + 0.02f * gauss((v - 1f) / 0.2f) + 1.25f * (v - 1.45f).coerceIn(0f, 1.7f).pow(2.2f)
    private fun neckLevel(s: Float, q: Float) = 1f + NECK_LONG * q + 0.22f * (1 - s * s) * (1 - q).pow(1.4f)
    private fun neckAcross(s: Float) = sin(s * 1.445f) / sin(1.445f)

    private fun placeNeck(out: FloatArray, cx: Float, cy: Float, half: Float) {
        for (r in 0..NECK_ROWS) for (c in 0..NECK_COLS) {
            val q = r / NECK_ROWS.toFloat()
            val s = 2f * c / NECK_COLS - 1f
            val i = 2 * (r * (NECK_COLS + 1) + c)
            out[i] = cx + neckAcross(s) * neckHalf(1f + NECK_LONG * q) * half
            out[i + 1] = cy + neckLevel(s, q) * half
        }
    }

    private fun neckSkin(): Bitmap = paint(144, 168) { sx, q ->
        val s = 2f * sx - 1f
        val v = neckLevel(s, q)
        val x = neckAcross(s)
        val u = abs(x) * neckHalf(1f + NECK_LONG * q)
        // A round column with the two neck muscles, in the shadow of the jaw at the top.
        var b = 0.58f * sqrt(1f - 0.93f * x * x).pow(1.3f) + 0.10f * gauss((abs(x) - 0.42f + 0.25f * (v - 1.7f)) / 0.13f)
        b *= 0.22f + 0.78f * smooth((v - between(u, JAW_U, JAW_V) + 0.02f) / 0.34f)
        b *= 1f - 0.55f * smooth((v - 1.95f) / 0.5f)
        Skin.color(b.coerceIn(0f, 1.2f), smooth((v - 1.6f) / 0.35f) * gauss(x / 0.65f))
    }

    private fun placeEar(out: FloatArray, side: Int, turn: Float, nod: Float, cx: Float, cy: Float, half: Float) {
        for (r in 0..EAR_ROWS) for (c in 0..EAR_COLS) {
            val q = r / EAR_ROWS.toFloat()
            val s = c / EAR_COLS.toFloat()
            val v = -0.12f + 0.83f * q
            val inner = FaceShape.halfWidth(v) - 0.06f
            val outer = 0.93f + 0.235f * sqrt(sin(PI.toFloat() * q.pow(0.62f)).coerceAtLeast(0f)) * (1f - 0.30f * q)
            val i = 2 * (r * (EAR_COLS + 1) + c)
            // The ears sit a little behind the middle of the head, so they turn the other way.
            out[i] = cx + (side * (inner + (outer - inner) * s) - 0.1f * sin(turn)) * half
            out[i + 1] = cy + (v + (0.036f - 0.072f * s) * (1 - q) + 0.02f * s * q - 0.1f * sin(nod)) * half
        }
    }

    private fun earSkin(): Bitmap = paint(64, 128) { s, q ->
        val inside = smooth((0.8f - q) / 0.25f)
        var b = 0.38f + 0.26f * gauss((s - 0.84f) / 0.16f) + 0.20f * gauss((s - 0.45f) / 0.15f) * inside * smooth((q - 0.12f) / 0.2f)
        b -= 0.20f * gauss((s - 0.66f) / 0.09f) * inside + 0.26f * FaceShape.blob(s, q, 0.18f, 0.45f, 0.2f, 0.25f)
        b *= (0.55f + 0.45f * smooth((1 - s) / 0.12f)) * (0.6f + 0.4f * smooth(s / 0.4f))
        Skin.color(b.coerceIn(0f, 1.2f))
    }

    companion object {
        private var made: FaceRenderer? = null

        /** Made once and kept (its pictures are a few MB), so the face opens at once the next time. */
        @Synchronized
        fun get(density: Float): FaceRenderer =
            made?.takeIf { it.density == density } ?: FaceRenderer(density).also { made = it }

        private const val DETAIL = 3
        private const val NECK_ROWS = 28
        private const val NECK_COLS = 24
        private const val NECK_LONG = 2.1f
        private const val EAR_ROWS = 24
        private const val EAR_COLS = 10
        private const val LID_STEPS = 24
        private const val EYE_DEPTH = 0.87f
        private const val MAX_TURN = 0.085f
        private const val MAX_NOD = 0.04f
        private val SIDES = intArrayOf(-1, 1)
        private val JAW_U = floatArrayOf(0f, 0.2f, 0.41f, 0.6f, 0.75f)
        private val JAW_V = floatArrayOf(1.57f, 1.54f, 1.44f, 1.284f, 1.10f)
    }
}

/** Paints a small picture from a colour for each place (0..1 across, 0..1 down). */
private inline fun paint(w: Int, h: Int, color: (Float, Float) -> Int): Bitmap {
    val pixels = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) pixels[y * w + x] = color((x + 0.5f) / w, (y + 0.5f) / h)
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

/** What is behind the head: deep blue light, floating see-through hexagons and sparks. */
private class Backdrop(private val density: Float) {
    private class Light(val x: Float, val y: Float, val size: Float, val alpha: Float, val color: Int, val hexagon: Boolean, val phase: Float)

    private val sky = paint(72, 160) { x, y ->
        val shade = 0.55f + 0.45f * abs(2 * x - 1)
        var r = between(y, SKY_Y, floatArrayOf(20f, 22f, 20f, 18f, 18f, 8f)) * shade
        var g = between(y, SKY_Y, floatArrayOf(12f, 26f, 70f, 84f, 40f, 10f)) * shade
        var b = between(y, SKY_Y, floatArrayOf(40f, 70f, 132f, 148f, 88f, 34f)) * shade
        for (side in intArrayOf(-1, 1)) for (c in CLOUDS) {
            // Distances are in screen widths; the screen is about 2.2 times as tall as wide.
            val dx = x - 0.5f - side * c[0]
            val dy = (y - c[1]) * 2.2f
            val glow = c[3] * exp(-(dx * dx + dy * dy) / (c[2] * c[2]))
            r += 8 * glow; g += 62 * glow; b += 120 * glow
        }
        Color.rgb(r.toInt().coerceAtMost(255), g.toInt().coerceAtMost(255), b.toInt().coerceAtMost(255))
    }
    private val lights = Random(5).let { random ->
        fun bell() = (random.nextFloat() + random.nextFloat() + random.nextFloat() - 1.5f) * 2f
        List(240) {
            // Most lights gather in two clouds beside the head.
            val near = random.nextFloat() < 0.7f
            val side = if (random.nextBoolean()) 1 else -1
            val hexagon = random.nextFloat() < 0.24f
            val z = random.nextFloat()
            Light(
                x = if (near) 0.5f + side * (0.38f + 0.10f * bell()) else random.nextFloat(),
                y = if (near) 0.27f + 0.12f * bell() else random.nextFloat() * 0.8f,
                size = (if (hexagon) 4f + 12f * z else 0.6f + 1.6f * z * z) * density,
                alpha = if (hexagon) 0.18f + 0.25f * random.nextFloat() else 0.5f + 0.5f * random.nextFloat(),
                color = (if (hexagon) HEXAGONS else SPARKS)[random.nextInt(3)],
                hexagon = hexagon,
                phase = random.nextFloat() * 6.28f,
            )
        }.sortedBy { !it.hexagon }
    }
    private val hexagon = Path().apply {
        for (i in 0 until 6) {
            val a = i * PI / 3 + 0.3
            if (i == 0) moveTo(cos(a).toFloat(), sin(a).toFloat()) else lineTo(cos(a).toFloat(), sin(a).toFloat())
        }
        close()
    }
    private val skyPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val all = RectF()

    /** [strength] below 1 dims it (when something went wrong). */
    fun draw(canvas: Canvas, w: Float, h: Float, seconds: Double, strength: Float) {
        canvas.drawColor(Color.BLACK)
        all.set(0f, 0f, w, h)
        skyPaint.alpha = (255 * strength).toInt()
        canvas.drawBitmap(sky, null, all, skyPaint)
        for (l in lights) {
            // Each light floats slowly around its place and twinkles.
            val t = (seconds * (if (l.hexagon) 0.25 else 0.45) + l.phase).toFloat()
            val x = l.x * w + sin(t) * 9f * density
            val y = l.y * h + cos(t * 0.8f + l.phase) * 12f * density
            paint.color = l.color
            paint.alpha = (255 * l.alpha * strength * (0.75f + 0.25f * sin(t * 3f + l.phase))).toInt()
            if (l.hexagon) {
                canvas.save()
                canvas.translate(x, y)
                canvas.scale(l.size, l.size)
                canvas.drawPath(hexagon, paint)
                canvas.restore()
            } else {
                canvas.drawCircle(x, y, l.size, paint)
            }
        }
    }

    private companion object {
        val SKY_Y = floatArrayOf(0f, 0.10f, 0.30f, 0.45f, 0.65f, 1f)
        val CLOUDS = arrayOf(floatArrayOf(0.40f, 0.30f, 0.24f, 0.55f), floatArrayOf(0.46f, 0.40f, 0.20f, 0.45f), floatArrayOf(0.34f, 0.20f, 0.18f, 0.35f))
        val HEXAGONS = intArrayOf(Color.rgb(30, 150, 220), Color.rgb(20, 190, 215), Color.rgb(60, 230, 240))
        val SPARKS = intArrayOf(Color.rgb(90, 215, 245), Color.rgb(30, 200, 235), Color.rgb(190, 245, 255))
    }
}
