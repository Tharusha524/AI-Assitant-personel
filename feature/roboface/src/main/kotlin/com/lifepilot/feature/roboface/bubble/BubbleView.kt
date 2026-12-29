package com.lifepilot.feature.roboface.bubble

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.lifepilot.agent.presence.Presence
import com.lifepilot.agent.presence.PresenceSnapshot
import com.lifepilot.feature.roboface.FaceMotion
import com.lifepilot.feature.roboface.FaceRenderer
import kotlin.math.hypot

/**
 * The small round face. Shows only the face, never any of the user's text. It is drawn into a
 * small picture first, so the graphics chip only has to show one tiny image over other apps.
 */
@SuppressLint("ViewConstructor")
internal class BubbleView(context: Context, private val renderer: FaceRenderer, private val drag: Drag) : View(context) {
    /** Told how far the finger has moved since it went down, in pixels. */
    interface Drag {
        fun onStart()
        fun onMove(dx: Int, dy: Int)

        /** [cancelled]: the system took the touch away, so nothing was dropped. */
        fun onEnd(cancelled: Boolean)
    }

    var presence = PresenceSnapshot(Presence.IDLE)
        set(value) {
            if (field == value) return
            field = value
            wake()
        }

    private val motion = FaceMotion()
    private val pace = BubblePace()
    private val power = context.getSystemService(PowerManager::class.java)
    private val density = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * BORDER_DP * density // the outer half is cut off by the round shape
        color = Color.rgb(0x50, 0xB4, 0xFF)
    }
    private val nextFrame = Runnable { invalidate() }
    private var screenOn = true

    private var face: Bitmap? = null
    private val faceCanvas = Canvas()

    /** Everything around the circle, cleared from the picture to leave a smooth round edge. */
    private val corners = Path()
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    init {
        isClickable = true
        // With a keyboard in use Android would mark the round face with a grey square.
        defaultFocusHighlightEnabled = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        face = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.density = Bitmap.DENSITY_NONE // drawn dot for dot
            faceCanvas.setBitmap(it)
        }
        corners.rewind()
        corners.fillType = Path.FillType.EVEN_ODD
        corners.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
        corners.addCircle(w / 2f, h / 2f, w / 2f, Path.Direction.CW)
        fillPaint.shader = RadialGradient(
            w / 2f, h * 0.4f, w * 0.6f, Color.rgb(24, 74, 140), Color.rgb(8, 14, 44), Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val seconds = SystemClock.uptimeMillis() / 1000.0
        motion.update(seconds, presence)
        val picture = face ?: return
        faceCanvas.drawPaint(fillPaint)
        val cy = 0.475f * height + 0.01f * height * motion.breath
        renderer.drawHead(faceCanvas, width / 2f, cy, 0.285f * width, motion, net = false)
        faceCanvas.drawCircle(width / 2f, height / 2f, width / 2f, border)
        faceCanvas.drawPath(corners, clearPaint)
        canvas.drawBitmap(picture, 0f, 0f, null)

        removeCallbacks(nextFrame)
        if (!screenOn) return
        val calm = power?.isPowerSaveMode == true || !ValueAnimator.areAnimatorsEnabled()
        pace.nextFrameIn(seconds, presence.presence, motion.eyesOpen, calm)?.let { postDelayed(nextFrame, it) }
    }

    private fun wake() {
        removeCallbacks(nextFrame)
        invalidate()
    }

    override fun onScreenStateChanged(screenState: Int) {
        super.onScreenStateChanged(screenState)
        screenOn = screenState != SCREEN_STATE_OFF
        if (screenOn) wake() else removeCallbacks(nextFrame)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(nextFrame)
        super.onDetachedFromWindow()
    }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    @SuppressLint("ClickableViewAccessibility") // A tap goes through performClick.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.rawX - downX
        val dy = event.rawY - downY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(dx, dy) > slop) {
                    dragging = true
                    drag.onStart()
                }
                if (dragging) drag.onMove(dx.toInt(), dy.toInt())
            }
            MotionEvent.ACTION_UP -> if (dragging) endDrag(false) else performClick()
            MotionEvent.ACTION_CANCEL -> if (dragging) endDrag(true)
        }
        return true
    }

    private fun endDrag(cancelled: Boolean) {
        dragging = false
        drag.onEnd(cancelled)
    }

    private companion object {
        const val BORDER_DP = 2f
    }
}

/** The circle with a cross at the bottom while the bubble is dragged; dropping it there removes it. */
@SuppressLint("ViewConstructor")
internal class RemoveTargetView(context: Context) : View(context) {
    var hot = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3f * resources.displayMetrics.density
    }

    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        fill.color = if (hot) Color.rgb(0xD3, 0x2F, 0x2F) else Color.argb(0xCC, 0x20, 0x20, 0x28)
        canvas.drawCircle(c, c, if (hot) c else 0.85f * c, fill)
        val arm = 0.24f * c
        canvas.drawLine(c - arm, c - arm, c + arm, c + arm, cross)
        canvas.drawLine(c - arm, c + arm, c + arm, c - arm, cross)
    }
}
