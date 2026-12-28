package com.lifepilot.feature.roboface.bubble

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.view.ViewCompat
import com.lifepilot.agent.presence.PresenceSnapshot
import com.lifepilot.domain.voice.BubblePlace
import com.lifepilot.feature.roboface.FaceRenderer
import com.lifepilot.feature.roboface.R

/** Puts the bubble over other apps and moves it. Main thread only. */
internal class BubbleWindow(
    service: Context,
    private val renderer: FaceRenderer,
    private val onTap: () -> Unit,
    private val onPlaced: (BubblePlace) -> Unit,
    private val onRemoved: () -> Unit,
) {
    private val context = windowContext(service)
    private val windows = context.getSystemService(WindowManager::class.java)
    private val size = px(SIZE_DP)
    private val targetSize = px(TARGET_DP)

    private var bubble: BubbleView? = null
    private var target: RemoveTargetView? = null
    private val params = params(size, touchable = true)
    private val targetParams = params(targetSize, touchable = false)
    private var slide: ValueAnimator? = null
    private var place = BubblePlace()

    var presence: PresenceSnapshot? = null
        set(value) {
            field = value
            if (value != null) bubble?.presence = value
        }

    /** False when Android refuses the window (the permission was taken away). */
    fun show(at: BubblePlace): Boolean {
        if (bubble != null) return true
        place = at
        moveToPlace()
        val view = BubbleView(context, renderer, drag).apply {
            contentDescription = context.getString(R.string.feature_roboface_bubble_open)
            setOnClickListener { onTap() }
            this@BubbleWindow.presence?.let { presence = it }
        }
        // Dragging is hard with a screen reader, so removing is offered as an action too.
        ViewCompat.addAccessibilityAction(view, context.getString(R.string.feature_roboface_bubble_off)) { _, _ -> onRemoved(); true }
        if (!add(view, params)) return false
        bubble = view
        return true
    }

    fun hide() {
        slide?.cancel()
        hideTarget()
        bubble?.let(::remove)
        bubble = null
    }

    /** The phone was turned, or its screen size changed. */
    fun onScreenChanged() {
        val view = bubble ?: return
        slide?.cancel()
        moveToPlace()
        update(view)
    }

    private fun moveToPlace() {
        val area = area()
        params.x = place.x(area.x, size)
        params.y = place.y(area.y, size)
    }

    private val drag = object : BubbleView.Drag {
        private var startX = 0
        private var startY = 0
        private var area = Point()

        override fun onStart() {
            slide?.cancel()
            startX = params.x
            startY = params.y
            area = area()
            targetParams.x = (area.x - targetSize) / 2
            targetParams.y = (area.y - targetSize - px(TARGET_MARGIN_DP)).coerceAtLeast(0)
            val view = RemoveTargetView(context)
            if (add(view, targetParams)) target = view
        }

        override fun onMove(dx: Int, dy: Int) {
            params.x = (startX + dx).coerceIn(0, (area.x - size).coerceAtLeast(0))
            params.y = (startY + dy).coerceIn(0, (area.y - size).coerceAtLeast(0))
            bubble?.let(::update)
            target?.hot = overTarget()
        }

        override fun onEnd(cancelled: Boolean) {
            val removed = !cancelled && target != null && overTarget()
            hideTarget()
            if (removed) {
                hide()
                onRemoved()
                return
            }
            place = BubblePlace.dropped(params.x, params.y, area.x, area.y, size)
            slideTo(place.x(area.x, size))
            onPlaced(place)
        }

        private fun overTarget() = BubblePlace.touches(params.x, params.y, size, targetParams.x, targetParams.y, targetSize)
    }

    private fun slideTo(x: Int) {
        slide = ValueAnimator.ofInt(params.x, x).apply {
            duration = SLIDE_MS
            addUpdateListener {
                params.x = it.animatedValue as Int
                bubble?.let(::update)
            }
            start()
        }
    }

    private fun hideTarget() {
        target?.let(::remove)
        target = null
    }

    /** The screen without the status and navigation bars, where the windows' positions count from. */
    private fun area(): Point {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windows.currentWindowMetrics
            val bars = metrics.windowInsets.getInsetsIgnoringVisibility(BARS)
            return Point(metrics.bounds.width() - bars.left - bars.right, metrics.bounds.height() - bars.top - bars.bottom)
        }
        return context.resources.displayMetrics.let { Point(it.widthPixels, it.heightPixels) }
    }

    private fun params(size: Int, touchable: Boolean) = WindowManager.LayoutParams(
        size, size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // Never takes the keyboard or the back button from the app below.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        title = "LifePilot bubble"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            fitInsetsTypes = BARS
            isFitInsetsIgnoringVisibility = true
        }
    }

    private fun add(view: View, params: WindowManager.LayoutParams): Boolean = try {
        windows.addView(view, params)
        true
    } catch (e: RuntimeException) { // BadTokenException or SecurityException: not allowed any more
        Log.w(TAG, "The bubble could not be shown", e)
        false
    }

    private fun update(view: View) {
        if (view.isAttachedToWindow) windows.updateViewLayout(view, params)
    }

    private fun remove(view: View) {
        runCatching { windows.removeViewImmediate(view) }
    }

    private fun px(dp: Int) = (dp * context.resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "Bubble"
        private const val SIZE_DP = 64
        private const val TARGET_DP = 72
        private const val TARGET_MARGIN_DP = 32
        private const val SLIDE_MS = 180L
        private val BARS: Int
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            } else {
                0
            }

        /** From Android 11 on, a window needs a context that knows its screen. */
        private fun windowContext(service: Context): Context {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return service
            val display = service.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return service
            return service.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        }
    }
}
