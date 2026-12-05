package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.example.engine.VncClient
import com.example.viewmodel.CursorInputMode
import com.example.viewmodel.ResolutionScalingMode
import kotlin.math.roundToInt

/**
 * SDL2-style Hardware-Accelerated Android `SurfaceView` display surface.
 *
 * Blits incoming QEMU framebuffer bitmaps straight onto SurfaceFlinger via `lockHardwareCanvas()`
 * on the background render callback — completely bypassing Jetpack Compose's main-thread layout &
 * recomposition loop for maximum frame rate (60–120 Hz) and lowest input latency.
 */
class NativeDisplaySurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private val drawLock = Any()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val bgPaint = Paint().apply { color = Color.BLACK }
    private val ringOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(160, 0, 0, 0)
        style = Paint.Style.STROKE
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val srcRect = Rect()
    private val dstRect = Rect()

    @Volatile
    private var surfaceReady: Boolean = false

    @Volatile
    private var latestBitmap: Bitmap? = null

    @Volatile
    private var scalingMode: ResolutionScalingMode = ResolutionScalingMode.FIT_ASPECT

    @Volatile
    private var cursorMode: CursorInputMode = CursorInputMode.DIRECT_TOUCH

    @Volatile
    private var trackpadX: Float = 0f

    @Volatile
    private var trackpadY: Float = 0f

    @Volatile
    private var trackpadDragging: Boolean = false

    @Volatile
    private var activeButtonMask: Int = 0

    @Volatile
    private var targetRefreshHz: Int = 120

    @Volatile
    private var renderScale: Float = 1.0f

    @Volatile
    private var layoutWidth: Int = 0

    @Volatile
    private var layoutHeight: Int = 0

    private var attachedClient: VncClient? = null

    private val frameListener = VncClient.NativeFrameListener { bmp, _, _ ->
        latestBitmap = bmp
        renderFrameNow()
    }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        holder.addCallback(this)
    }

    fun attachClient(client: VncClient) {
        if (attachedClient === client) return
        attachedClient?.removeNativeFrameListener(frameListener)
        attachedClient = client
        client.addNativeFrameListener(frameListener)
    }

    fun detachClient() {
        attachedClient?.removeNativeFrameListener(frameListener)
        attachedClient = null
    }

    fun updateOverlayState(
        scaling: ResolutionScalingMode,
        cursor: CursorInputMode,
        cursorX: Float,
        cursorY: Float,
        dragging: Boolean,
        buttonMask: Int
    ) {
        val changed = scaling != scalingMode ||
            cursor != cursorMode ||
            cursorX != trackpadX ||
            cursorY != trackpadY ||
            dragging != trackpadDragging ||
            buttonMask != activeButtonMask
        scalingMode = scaling
        cursorMode = cursor
        trackpadX = cursorX
        trackpadY = cursorY
        trackpadDragging = dragging
        activeButtonMask = buttonMask
        if (changed && surfaceReady) {
            renderFrameNow()
        }
    }

    @Volatile
    private var arrSyncEnabled: Boolean = true

    fun updateTargetRefreshRate(fpsHz: Int, arrEnabled: Boolean = arrSyncEnabled) {
        val clamped = fpsHz.coerceIn(30, 144)
        val changed = clamped != targetRefreshHz || arrEnabled != arrSyncEnabled
        if (!changed) return
        targetRefreshHz = clamped
        arrSyncEnabled = arrEnabled
        if (surfaceReady) {
            applySurfaceFrameRate()
        }
    }

    fun updateRenderScale(scale: Float) {
        val normalized = if (scale <= 0.85f) 0.75f else 1.0f
        if (normalized == renderScale) return
        renderScale = normalized
        applySurfaceResolutionScale()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            layoutWidth = w
            layoutHeight = h
            applySurfaceResolutionScale()
        }
    }

    private fun applySurfaceResolutionScale() {
        val w = layoutWidth
        val h = layoutHeight
        if (w <= 0 || h <= 0) return
        try {
            if (renderScale < 0.99f) {
                val scaledW = (w * renderScale).roundToInt().coerceAtLeast(320)
                val scaledH = (h * renderScale).roundToInt().coerceAtLeast(180)
                holder.setFixedSize(scaledW, scaledH)
            } else {
                holder.setSizeFromLayout()
            }
        } catch (_: Exception) {
        }
    }

    private fun applySurfaceFrameRate() {
        val surface = holder.surface ?: return
        if (!surface.isValid) return
        val hz = targetRefreshHz.toFloat()
        val hasArr = com.example.engine.AdaptiveRefreshRateHelper.isDisplayArrSupported(display)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val strategy = if (arrSyncEnabled && hasArr) {
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                } else {
                    Surface.CHANGE_FRAME_RATE_ALWAYS
                }
                surface.setFrameRate(
                    hz,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    strategy
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                surface.setFrameRate(hz, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            }
        } catch (_: Exception) {
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        applySurfaceResolutionScale()
        applySurfaceFrameRate()
        attachedClient?.latestNativeBitmap()?.let { latestBitmap = it }
        renderFrameNow()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceReady = width > 0 && height > 0
        if (surfaceReady) {
            applySurfaceFrameRate()
        }
        renderFrameNow()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
    }

    fun renderFrameNow() {
        if (!surfaceReady) return
        val bmp = latestBitmap ?: return
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return

        synchronized(drawLock) {
            if (!surfaceReady) return
            val surface = holder.surface
            if (surface == null || !surface.isValid) return

            var canvas: Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    holder.lockHardwareCanvas()
                } else {
                    holder.lockCanvas()
                }
            } catch (_: Exception) {
                canvas = try {
                    holder.lockCanvas()
                } catch (_: Exception) {
                    null
                }
            }
            if (canvas == null) return

            try {
                val cw = canvas.width.toFloat()
                val ch = canvas.height.toFloat()
                if (cw <= 0f || ch <= 0f) return

                val fw = bmp.width
                val fh = bmp.height
                computeViewportRect(cw, ch, fw, fh, scalingMode, dstRect)
                if (dstRect.left > 0 || dstRect.top > 0 || dstRect.right < cw.toInt() || dstRect.bottom < ch.toInt()) {
                    canvas.drawRect(0f, 0f, cw, ch, bgPaint)
                }
                srcRect.set(0, 0, fw, fh)
                canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)

                if (cursorMode == CursorInputMode.TRACKPAD_RELATIVE || activeButtonMask != 0) {
                    val density = resources.displayMetrics.density
                    val cx = dstRect.left + (trackpadX / fw.toFloat().coerceAtLeast(1f)) * dstRect.width()
                    val cy = dstRect.top + (trackpadY / fh.toFloat().coerceAtLeast(1f)) * dstRect.height()
                    val isLeftDown = trackpadDragging || (activeButtonMask and 1) != 0
                    val isRightDown = (activeButtonMask and 4) != 0
                    val ringColor = when {
                        isRightDown -> Color.rgb(0xFF, 0xAB, 0x00)
                        isLeftDown -> Color.rgb(0x00, 0xE6, 0x76)
                        else -> Color.rgb(0x00, 0xE5, 0xFF)
                    }
                    ringOutlinePaint.strokeWidth = 2.5f * density
                    ringPaint.strokeWidth = 1.8f * density
                    ringPaint.color = ringColor
                    dotPaint.color = ringColor

                    canvas.drawCircle(cx, cy, 7f * density, ringOutlinePaint)
                    canvas.drawCircle(cx, cy, 6f * density, ringPaint)
                    canvas.drawCircle(cx, cy, 2f * density, dotPaint)
                }
            } finally {
                try {
                    holder.unlockCanvasAndPost(canvas)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun computeViewportRect(
        canvasWidth: Float,
        canvasHeight: Float,
        fbWidth: Int,
        fbHeight: Int,
        mode: ResolutionScalingMode,
        outRect: Rect
    ) {
        val fw = fbWidth.toFloat().coerceAtLeast(1f)
        val fh = fbHeight.toFloat().coerceAtLeast(1f)
        when (mode) {
            ResolutionScalingMode.STRETCH_FILL -> {
                outRect.set(0, 0, canvasWidth.roundToInt(), canvasHeight.roundToInt())
            }
            ResolutionScalingMode.INTEGER_1X -> {
                val scale = minOf(1f, minOf(canvasWidth / fw, canvasHeight / fh))
                val drawW = (fw * scale).roundToInt().coerceAtLeast(1)
                val drawH = (fh * scale).roundToInt().coerceAtLeast(1)
                val left = ((canvasWidth - drawW) / 2f).roundToInt()
                val top = ((canvasHeight - drawH) / 2f).roundToInt()
                outRect.set(left, top, left + drawW, top + drawH)
            }
            ResolutionScalingMode.FIT_ASPECT -> {
                val scale = minOf(canvasWidth / fw, canvasHeight / fh)
                val drawW = (fw * scale).roundToInt().coerceAtLeast(1)
                val drawH = (fh * scale).roundToInt().coerceAtLeast(1)
                val left = ((canvasWidth - drawW) / 2f).roundToInt()
                val top = ((canvasHeight - drawH) / 2f).roundToInt()
                outRect.set(left, top, left + drawW, top + drawH)
            }
        }
    }
}
