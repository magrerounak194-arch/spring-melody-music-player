package com.springmelody.musicplayer.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.springmelody.musicplayer.data.HaloMode
import com.springmelody.musicplayer.data.PlayerPreferences
import kotlin.math.sin

/**
 * Exact Photo-1 frosted circular glass Play/Pause button surrounded by
 * an iridescent cyan–pink–white prismatic glowing halo ring!
 */
class GlassPlayButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var isPlaying = false
    private var liveEnergy = 0f
    private var accentColor = Color.parseColor("#88E8FF")
    private var secondaryColor = Color.parseColor("#FFA6C9")
    private var pressedScale = 1f
    private var animAngle = 0f
    private var animTime = 0f
    private var lastFrameMs = 0L

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val playPath = Path()
    private val barRect = RectF()
    private val rotMatrix = Matrix()

    fun setState(playing: Boolean, energy: Float) {
        isPlaying = playing
        liveEnergy = energy
        invalidate()
    }

    fun setAccentColors(primary: Int, secondary: Int) {
        accentColor = primary
        secondaryColor = secondary
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val minDim = minOf(width, height).toFloat()
        if (minDim <= 0f) return

        val now = System.currentTimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = now
        val speedMul = if (PlayerPreferences.animationsEnabled) PlayerPreferences.motionSpeed / 100f else 0f
        if (isPlaying) {
            animAngle = (animAngle + dt * 62f * speedMul) % 360f
            animTime += dt * speedMul
        } else {
            animTime += dt * 0.4f * speedMul
        }

        val beat = if (isPlaying && PlayerPreferences.animationsEnabled) 1f + liveEnergy * 0.09f else 1f
        val r = minDim * 0.37f * pressedScale * beat
        val haloMode = PlayerPreferences.haloMode

        // 1. Soft outer prismatic halo glow (exact Photo 1 aura!)
        if (haloMode != HaloMode.MINIMAL) {
            val auraR = r * (1.42f + 0.08f * sin(animTime * 2.5f))
            val auraCol = if (haloMode == HaloMode.NEON_RING) accentColor else secondaryColor
            paint.shader = RadialGradient(
                cx, cy, auraR,
                intArrayOf(
                    adjustAlpha(accentColor, if (isPlaying) 0.42f else 0.24f),
                    adjustAlpha(auraCol, if (isPlaying) 0.26f else 0.14f),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.42f, 0.72f, 1.0f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, auraR, paint)
            paint.shader = null
        }

        // 2. Frosted translucent glass circular body
        val glassOpacity = (PlayerPreferences.glassOpacity / 100f).coerceIn(0.12f, 0.65f)
        paint.shader = RadialGradient(
            cx - r * 0.28f, cy - r * 0.32f, r * 1.45f,
            intArrayOf(
                Color.argb(((glassOpacity + 0.24f).coerceAtMost(0.75f) * 255).toInt(), 240, 252, 255),
                Color.argb(((glassOpacity + 0.05f) * 255).toInt(), 200, 220, 232),
                Color.argb(((glassOpacity * 0.85f) * 255).toInt(), 255, 210, 226)
            ),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null

        // 3. Outer glowing iridescent ring (exact Photo 1 cyan-white-pink rim!)
        ringPaint.strokeWidth = 3.2f * resources.displayMetrics.density * 0.85f
        val colors = when (haloMode) {
            HaloMode.PRISMATIC -> intArrayOf(accentColor, Color.WHITE, secondaryColor, Color.parseColor("#FFD2A6"), accentColor)
            HaloMode.NEON_RING -> intArrayOf(accentColor, Color.WHITE, accentColor, secondaryColor, accentColor)
            HaloMode.BREATHING -> intArrayOf(adjustAlpha(Color.WHITE, 0.9f), adjustAlpha(accentColor, 0.65f), adjustAlpha(Color.WHITE, 0.9f))
            HaloMode.MINIMAL -> intArrayOf(Color.argb(170, 255, 255, 255), Color.argb(120, 255, 255, 255))
        }
        val sweep = SweepGradient(cx, cy, colors, null)
        rotMatrix.setRotate(animAngle - 65f, cx, cy)
        sweep.setLocalMatrix(rotMatrix)
        ringPaint.shader = sweep
        canvas.drawCircle(cx, cy, r, ringPaint)
        ringPaint.shader = null

        // Inner soft specular rim
        ringPaint.strokeWidth = 1.6f
        ringPaint.color = Color.argb(110, 255, 255, 255)
        canvas.drawCircle(cx, cy, r - 4f, ringPaint)

        // 4. Crisp white Play / Pause glyph
        if (isPlaying) {
            val bw = r * 0.22f
            val bh = r * 0.68f
            val gap = r * 0.14f
            val corner = bw * 0.35f
            barRect.set(cx - gap - bw, cy - bh * 0.5f, cx - gap, cy + bh * 0.5f)
            canvas.drawRoundRect(barRect, corner, corner, iconPaint)
            barRect.set(cx + gap, cy - bh * 0.5f, cx + gap + bw, cy + bh * 0.5f)
            canvas.drawRoundRect(barRect, corner, corner, iconPaint)
        } else {
            val hTri = r * 0.72f
            val wTri = r * 0.60f
            val ox = r * 0.08f
            playPath.reset()
            playPath.moveTo(cx - wTri * 0.42f + ox, cy - hTri * 0.5f)
            playPath.lineTo(cx + wTri * 0.58f + ox, cy)
            playPath.lineTo(cx - wTri * 0.42f + ox, cy + hTri * 0.5f)
            playPath.close()
            canvas.drawPath(playPath, iconPaint)
        }

        if (isPlaying && PlayerPreferences.animationsEnabled && speedMul > 0.01f) {
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedScale = 0.92f
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                pressedScale = 1f
                if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedScale = 1f
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int =
        Color.argb((Color.alpha(color) * factor).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
