package com.springmelody.musicplayer.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.springmelody.musicplayer.data.ArtShape
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.Song
import kotlin.math.abs

/**
 * Exact Photo-1 centered rounded-square album artwork framed by a crisp,
 * subtle translucent frosted-glass outer border ring!
 * Supports horizontal swipe to instantly change songs, plus Circle & Spinning Vinyl modes.
 */
class ArtworkFrameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onSwipeNext: (() -> Unit)? = null
    var onSwipePrev: (() -> Unit)? = null
    var onSwipeUp: (() -> Unit)? = null
    var onDoubleTapSide: ((forward: Boolean) -> Unit)? = null

    private var currentSongId: String? = null
    private var currentBmp: Bitmap? = null
    private var prevBmp: Bitmap? = null
    private var crossfadeAlpha: Float = 1f
    private var dragOffsetX: Float = 0f
    private var isPlaying = false
    private var liveEnergy = 0f
    private var vinylAngle = 0f
    private var lastFrameMs = 0L
    private var accentColor = Color.parseColor("#88E8FF")

    private var downX = 0f
    private var downY = 0f
    private var lastTapMs = 0L
    private var lastTapX = 0f
    private var swiping = false

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private val innerRect = RectF()
    private val outerRect = RectF()
    private val srcRect = Rect()
    private val drawRect = RectF()

    fun setSong(song: Song?) {
        val nextId = song?.id ?: "default"
        if (nextId == currentSongId && currentBmp != null) return
        prevBmp = currentBmp
        currentSongId = nextId
        currentBmp = BitmapLoader.getSongArt(context, song, 720)
        crossfadeAlpha = if (prevBmp != null && PlayerPreferences.animationsEnabled) 0f else 1f
        invalidate()
    }

    fun setState(playing: Boolean, energy: Float, accent: Int) {
        isPlaying = playing
        liveEnergy = energy
        accentColor = accent
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = System.currentTimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = now

        if (crossfadeAlpha < 1f) {
            crossfadeAlpha = (crossfadeAlpha + dt * 3.8f).coerceAtMost(1f)
        }

        val shape = PlayerPreferences.artShape
        if (isPlaying && shape == ArtShape.VINYL_DISC && PlayerPreferences.animationsEnabled) {
            vinylAngle = (vinylAngle + dt * 32f * (PlayerPreferences.motionSpeed / 100f)) % 360f
        }

        val side = minOf(w, h) * 0.90f
        val beatScale = if (isPlaying && PlayerPreferences.animationsEnabled && PlayerPreferences.showAlbumArtGlow) {
            1f + liveEnergy * 0.025f
        } else 1f

        val cx = w * 0.5f + dragOffsetX * 0.42f
        val cy = h * 0.5f
        val half = side * 0.5f * beatScale
        val d = resources.displayMetrics.density
        val corner = (PlayerPreferences.cardCornerRadiusDp.toFloat()).coerceIn(12f, 36f) * d
        val frameGap = 11f * d

        // Outer ambient soft glow
        if (PlayerPreferences.showAlbumArtGlow) {
            val glowAlpha = (PlayerPreferences.glassBorderGlow / 100f) * (if (isPlaying) 0.36f else 0.18f)
            glowPaint.shader = RadialGradient(
                cx, cy, half * 1.25f,
                Color.argb((glowAlpha * 255).toInt(), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, half * 1.25f, glowPaint)
            glowPaint.shader = null
        }

        outerRect.set(cx - half, cy - half, cx + half, cy + half)
        innerRect.set(cx - half + frameGap, cy - half + frameGap, cx + half - frameGap, cy + half - frameGap)

        // Subtle outer frosted glass border ring (exact Photo 1!)
        val ringAlpha = (65 + (PlayerPreferences.glassBorderGlow * 1.1f).toInt()).coerceIn(40, 210)
        borderPaint.strokeWidth = 2.1f * d * 0.72f
        borderPaint.color = Color.argb(ringAlpha, 255, 255, 255)
        if (shape == ArtShape.ROUNDED_SQUARE) {
            canvas.drawRoundRect(outerRect, corner + 6f * d, corner + 6f * d, borderPaint)
        } else {
            canvas.drawCircle(cx, cy, half, borderPaint)
        }

        // Clip inner artwork
        canvas.save()
        clipPath.reset()
        if (shape == ArtShape.ROUNDED_SQUARE) {
            clipPath.addRoundRect(innerRect, corner, corner, Path.Direction.CW)
        } else {
            clipPath.addCircle(cx, cy, half - frameGap, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        if (shape == ArtShape.VINYL_DISC) {
            canvas.rotate(vinylAngle, cx, cy)
        }

        // Crossfade old artwork -> new artwork
        if (crossfadeAlpha < 1f && prevBmp != null) {
            bmpPaint.alpha = ((1f - crossfadeAlpha) * 255).toInt()
            drawCenterCrop(canvas, prevBmp!!, innerRect)
        }
        currentBmp?.let {
            bmpPaint.alpha = (crossfadeAlpha * 255).toInt()
            drawCenterCrop(canvas, it, innerRect)
        }
        bmpPaint.alpha = 255

        // Vinyl grooves & center spindle if vinyl mode active
        if (shape == ArtShape.VINYL_DISC) {
            borderPaint.strokeWidth = 1.6f
            borderPaint.color = Color.argb(42, 0, 0, 0)
            var r = (half - frameGap) * 0.42f
            while (r < half - frameGap) {
                canvas.drawCircle(cx, cy, r, borderPaint)
                r += 8f * d
            }
            glowPaint.color = Color.argb(235, 22, 26, 30)
            canvas.drawCircle(cx, cy, (half - frameGap) * 0.16f, glowPaint)
            glowPaint.color = accentColor
            canvas.drawCircle(cx, cy, (half - frameGap) * 0.055f, glowPaint)
        }

        canvas.restore()

        // Inner crisp glass highlight edge
        borderPaint.strokeWidth = 1.2f * d * 0.7f
        borderPaint.color = Color.argb(90, 255, 255, 255)
        if (shape == ArtShape.ROUNDED_SQUARE) {
            canvas.drawRoundRect(innerRect, corner, corner, borderPaint)
        } else {
            canvas.drawCircle(cx, cy, half - frameGap, borderPaint)
        }

        if (crossfadeAlpha < 1f || (isPlaying && PlayerPreferences.animationsEnabled && (shape == ArtShape.VINYL_DISC || PlayerPreferences.showAlbumArtGlow))) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val sw = bw * scale
        val sh = bh * scale
        val dx = dst.centerX() - sw * 0.5f
        val dy = dst.centerY() - sh * 0.5f
        srcRect.set(0, 0, bmp.width, bmp.height)
        drawRect.set(dx, dy, dx + sw, dy + sh)
        canvas.drawBitmap(bmp, srcRect, drawRect, bmpPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swiping = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) > 12f * d && abs(dx) > abs(dy) && PlayerPreferences.swipeChangesSong) {
                    swiping = true
                    dragOffsetX = dx
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (swiping && PlayerPreferences.swipeChangesSong) {
                    if (dx < -65f * d) {
                        if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSwipeNext?.invoke()
                    } else if (dx > 65f * d) {
                        if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSwipePrev?.invoke()
                    }
                    dragOffsetX = 0f
                    swiping = false
                    invalidate()
                    return true
                }
                dragOffsetX = 0f
                invalidate()
                if (dy < -75f * d && abs(dy) > abs(dx)) {
                    onSwipeUp?.invoke()
                    return true
                }
                // Double-tap left/right to rewind/forward!
                val now = System.currentTimeMillis()
                if (now - lastTapMs < 320L && abs(event.x - lastTapX) < 100f * d) {
                    onDoubleTapSide?.invoke(event.x >= width * 0.5f)
                    lastTapMs = 0L
                } else {
                    lastTapMs = now
                    lastTapX = event.x
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
