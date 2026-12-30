package com.springmelody.musicplayer.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Matrix
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.springmelody.musicplayer.R
import com.springmelody.musicplayer.data.CatDanceStyle
import com.springmelody.musicplayer.data.PlayerPreferences
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated DJ Kitten Companion View!
 *
 * Uses 4 high-res transparent cutout poses generated directly from the user's exact cat photo
 * (groove, left wave, right lean, beat-drop jump) plus the unedited original photo card mode.
 * Continuously dances in sync with audio playback from 0:00 until the entire song ends,
 * featuring squash-and-stretch hops, hip-hop sway, glowing beat halo ring, and floating music notes!
 */
class DancingCatView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var isStageMode: Boolean = false
    var isDraggable: Boolean = false
    var onTapCat: (() -> Unit)? = null
    var onLongPressCat: (() -> Unit)? = null
    var onMovedFraction: ((fx: Float, fy: Float) -> Unit)? = null

    private class NoteParticle(
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        var size: Float, var life: Float, var maxLife: Float,
        var symbol: String, var color: Int, var spin: Float, var angle: Float
    )

    private val notes = mutableListOf<NoteParticle>()
    private val noteSymbols = arrayOf("♪", "♫", "✦", "♡")

    private var sprites: List<Bitmap>? = null
    private var originalBmp: Bitmap? = null

    private var isPlaying = false
    private var liveEnergy = 0f
    private var accentColor = Color.parseColor("#88E8FF")
    private var secondaryColor = Color.parseColor("#FFA6C9")

    private var animTime = 0f
    private var poseTimer = 0f
    private var poseIdx = 0
    private var noteSpawnTimer = 0f
    private var tapPopBoost = 0f
    private var lastFrameMs = 0L

    private var downRawX = 0f
    private var downRawY = 0f
    private var startTransX = 0f
    private var startTransY = 0f
    private var dragging = false
    private var downTimeMs = 0L
    private var longPressFired = false
    private val longPressRunnable = Runnable {
        if (!dragging) {
            longPressFired = true
            if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongPressCat?.invoke()
        }
    }

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val clipPath = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val rotMatrix = Matrix()

    private fun ensureSpritesLoaded() {
        if (sprites == null) {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val resIds = listOf(
                R.drawable.cat_dance_groove,
                R.drawable.cat_dance_left,
                R.drawable.cat_dance_jump,
                R.drawable.cat_dance_right
            )
            sprites = resIds.mapNotNull { id ->
                runCatching { BitmapFactory.decodeResource(resources, id, opts) }.getOrNull()
            }
        }
        if (originalBmp == null) {
            originalBmp = runCatching {
                BitmapFactory.decodeResource(resources, R.drawable.cat_original)
            }.getOrNull()
        }
    }

    fun setPlaybackState(playing: Boolean, energy: Float, accent: Int, secondary: Int) {
        isPlaying = playing
        liveEnergy = energy
        accentColor = accent
        secondaryColor = secondary
        invalidate()
    }

    fun triggerCutePop() {
        tapPopBoost = 1.0f
        spawnBurst(5)
        invalidate()
    }

    private fun spawnBurst(count: Int) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val colors = intArrayOf(accentColor, secondaryColor, Color.parseColor("#FFD26A"), Color.WHITE)
        repeat(count) {
            if (notes.size < 22) {
                notes.add(
                    NoteParticle(
                        x = w * (0.3f + Random.nextFloat() * 0.4f),
                        y = h * (0.28f + Random.nextFloat() * 0.35f),
                        vx = (Random.nextFloat() - 0.5f) * w * 0.36f,
                        vy = -h * (0.24f + Random.nextFloat() * 0.28f),
                        size = (if (isStageMode) 20f else 13f) * resources.displayMetrics.density * (0.75f + Random.nextFloat() * 0.55f),
                        life = 0f,
                        maxLife = 1.1f + Random.nextFloat() * 0.8f,
                        symbol = noteSymbols[Random.nextInt(noteSymbols.size)],
                        color = colors[Random.nextInt(colors.size)],
                        spin = (Random.nextFloat() - 0.5f) * 60f,
                        angle = (Random.nextFloat() - 0.5f) * 28f
                    )
                )
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        ensureSpritesLoaded()

        val now = System.currentTimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = now

        val style = PlayerPreferences.catDanceStyle
        val activeSpeed = when {
            !isPlaying -> 0.45f
            style == CatDanceStyle.BEAT_DROP -> 1.55f
            style == CatDanceStyle.PARTY_SPIN -> 1.35f
            style == CatDanceStyle.CHILL_VIBE -> 0.72f
            else -> 1.08f
        } * (if (PlayerPreferences.animationsEnabled) PlayerPreferences.motionSpeed / 100f else 0.5f)

        animTime += dt * activeSpeed
        if (tapPopBoost > 0f) tapPopBoost = (tapPopBoost - dt * 2.8f).coerceAtLeast(0f)

        // Continuously cycle poses while song is playing until song ends!
        if (isPlaying) {
            val poseInterval = when (style) {
                CatDanceStyle.BEAT_DROP -> 0.34f
                CatDanceStyle.PARTY_SPIN -> 0.42f
                CatDanceStyle.CHILL_VIBE -> 0.95f
                else -> 0.52f
            }
            poseTimer += dt * (1f + liveEnergy * 0.45f)
            if (poseTimer >= poseInterval) {
                poseTimer = 0f
                val seqCount = sprites?.size ?: 1
                poseIdx = (poseIdx + 1) % seqCount
            }

            if (PlayerPreferences.catShowNotes) {
                noteSpawnTimer += dt
                val spawnGap = if (style == CatDanceStyle.PARTY_SPIN || style == CatDanceStyle.BEAT_DROP) 0.36f else 0.62f
                if (noteSpawnTimer >= spawnGap) {
                    noteSpawnTimer = 0f
                    spawnBurst(if (style == CatDanceStyle.PARTY_SPIN) 2 else 1)
                }
            }
        } else {
            poseIdx = 0 // cozy standing groove idle when paused
        }

        val beatAmp = if (isPlaying) (0.35f + liveEnergy * 0.85f) else 0.08f
        val d = resources.displayMetrics.density

        // Choreography physics!
        val bouncePhase = abs(sin(animTime * 4.4f))
        val swayPhase = sin(animTime * 2.2f)
        val hopHeight = when (style) {
            CatDanceStyle.BEAT_DROP -> (if (isStageMode) 36f else 18f) * d * bouncePhase * (0.75f + beatAmp * 0.6f)
            CatDanceStyle.CHILL_VIBE -> (if (isStageMode) 8f else 4f) * d * bouncePhase
            CatDanceStyle.PARTY_SPIN -> (if (isStageMode) 26f else 13f) * d * bouncePhase * (0.7f + beatAmp * 0.5f)
            else -> (if (isStageMode) 20f else 11f) * d * bouncePhase * (0.65f + beatAmp * 0.5f)
        } + tapPopBoost * (22f * d)

        val swayX = when (style) {
            CatDanceStyle.CHILL_VIBE -> swayPhase * (if (isStageMode) 12f else 6f) * d
            CatDanceStyle.BEAT_DROP -> swayPhase * (if (isStageMode) 18f else 9f) * d
            CatDanceStyle.PARTY_SPIN -> swayPhase * (if (isStageMode) 26f else 11f) * d
            else -> swayPhase * (if (isStageMode) 16f else 8f) * d
        }

        val rotDeg = when {
            !isPlaying -> sin(animTime * 1.4f) * 2.0f
            style == CatDanceStyle.BEAT_DROP -> sin(animTime * 4.4f) * 8.5f
            style == CatDanceStyle.PARTY_SPIN -> sin(animTime * 3.8f) * 11.5f
            style == CatDanceStyle.CHILL_VIBE -> swayPhase * 4.2f
            else -> swayPhase * 6.5f
        }

        // Squash & stretch anchored at the sneakers (bottom center!)
        val squash = if (isPlaying) (1f - bouncePhase * 0.08f * beatAmp + tapPopBoost * 0.1f) else (1f + sin(animTime * 2f) * 0.015f)
        val stretchX = (1f / squash).coerceIn(0.9f, 1.12f)
        val flipX = if (isPlaying && style == CatDanceStyle.PARTY_SPIN && ((animTime * 1.1f).toInt() % 2 == 1)) -1f else 1f

        val cx = w * 0.5f + swayX
        val footY = h * (if (isStageMode) 0.86f else 0.89f)

        // 1. Glowing prismatic disco/aurora ring & floor shadow under sneakers!
        if (PlayerPreferences.catShowGlowRing) {
            val haloR = minOf(w, h) * (if (isStageMode) 0.42f else 0.44f) * (1f + (if (isPlaying) liveEnergy * 0.18f else 0f))
            val cyHalo = h * 0.54f
            fxPaint.shader = RadialGradient(
                w * 0.5f, cyHalo, haloR,
                intArrayOf(
                    adjustAlpha(accentColor, if (isPlaying) 0.34f else 0.14f),
                    adjustAlpha(secondaryColor, if (isPlaying) 0.18f else 0.08f),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.2f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.5f, cyHalo, haloR, fxPaint)
            fxPaint.shader = null

            // Spinning prismatic halo ring in Stage mode (matches Photo 1 play button!)
            if (isStageMode) {
                ringPaint.strokeWidth = 3.2f * d
                val sweep = SweepGradient(
                    w * 0.5f, cyHalo,
                    intArrayOf(accentColor, Color.WHITE, secondaryColor, Color.parseColor("#FFD26A"), accentColor),
                    null
                )
                rotMatrix.setRotate((animTime * 58f) % 360f, w * 0.5f, cyHalo)
                sweep.setLocalMatrix(rotMatrix)
                ringPaint.shader = sweep
                canvas.drawCircle(w * 0.5f, cyHalo, haloR * 0.90f, ringPaint)
                ringPaint.shader = null
            }

            // Ground floor shadow ellipse that shrinks as cat jumps higher!
            val shScale = (1f - (hopHeight / (85f * d))).coerceIn(0.45f, 1.0f)
            val shW = minOf(w, h) * 0.30f * shScale
            val shH = 10f * d * (if (isStageMode) 1.5f else 0.9f)
            fxPaint.color = Color.argb((125 * shScale).toInt(), 8, 12, 18)
            dstRect.set(cx - shW, footY - shH * 0.5f, cx + shW, footY + shH * 0.5f)
            canvas.drawOval(dstRect, fxPaint)
        }

        // 2. Draw the dancing cat sprite (or untouched original photo card!)
        val drawH = h * (if (isStageMode) 0.74f else 0.78f)
        val drawW = drawH * (480f / 560f)

        canvas.save()
        canvas.translate(cx, footY - hopHeight)
        canvas.rotate(rotDeg)
        canvas.scale(stretchX * flipX, squash)

        if (style == CatDanceStyle.ORIGINAL_PHOTO && originalBmp != null) {
            // Exact untouched original cat photo in a glowing frosted rounded card!
            val cardW = minOf(w * 0.76f, drawH * 0.62f)
            val cardH = drawH * 0.94f
            val r = 22f * d
            dstRect.set(-cardW * 0.5f, -cardH, cardW * 0.5f, 0f)
            // Soft glass border
            ringPaint.strokeWidth = 3f * d
            ringPaint.color = if (isPlaying) accentColor else Color.argb(180, 255, 255, 255)
            canvas.drawRoundRect(dstRect, r, r, ringPaint)

            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(dstRect, r, r, Path.Direction.CW)
            canvas.clipPath(clipPath)
            val b = originalBmp!!
            val sc = maxOf(cardW / b.width, cardH / b.height)
            val sw = b.width * sc
            val sh = b.height * sc
            srcRect.set(0, 0, b.width, b.height)
            canvas.drawBitmap(b, srcRect, RectF(-sw * 0.5f, -cardH * 0.5f - sh * 0.5f, sw * 0.5f, -cardH * 0.5f + sh * 0.5f), bmpPaint)
            canvas.restore()
        } else {
            val activeBmp = sprites?.getOrNull(poseIdx % (sprites?.size ?: 1))
            if (activeBmp != null) {
                srcRect.set(0, 0, activeBmp.width, activeBmp.height)
                dstRect.set(-drawW * 0.5f, -drawH, drawW * 0.5f, 0f)
                canvas.drawBitmap(activeBmp, srcRect, dstRect, bmpPaint)
            }
        }
        canvas.restore()

        // 3. Draw floating beat music notes ♪ ♫ ✦
        if (PlayerPreferences.catShowNotes && notes.isNotEmpty()) {
            val iter = notes.iterator()
            while (iter.hasNext()) {
                val p = iter.next()
                p.life += dt
                if (p.life >= p.maxLife) {
                    iter.remove()
                    continue
                }
                val t = p.life / p.maxLife
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vy *= 0.985f
                p.angle += p.spin * dt
                val alp = ((1f - t) * (if (t < 0.15f) t / 0.15f else 1f)).coerceIn(0f, 1f)
                notePaint.textSize = p.size * (0.85f + 0.35f * t)
                notePaint.color = adjustAlpha(p.color, alp)
                canvas.save()
                canvas.translate(p.x, p.y)
                canvas.rotate(p.angle)
                canvas.drawText(p.symbol, 0f, 0f, notePaint)
                canvas.restore()
            }
        }

        // Keep dancing smoothly as long as view is visible (always alive when playing or notes active!)
        if (visibility == VISIBLE && (isPlaying || notes.isNotEmpty() || tapPopBoost > 0f || PlayerPreferences.animationsEnabled)) {
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isDraggable && onTapCat == null && onLongPressCat == null) return super.onTouchEvent(event)
        val d = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startTransX = x
                startTransY = y
                dragging = false
                longPressFired = false
                downTimeMs = System.currentTimeMillis()
                removeCallbacks(longPressRunnable)
                postDelayed(longPressRunnable, 520L)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (isDraggable && (abs(dx) > 10f * d || abs(dy) > 10f * d)) {
                    dragging = true
                    removeCallbacks(longPressRunnable)
                    val p = parent as? View
                    val maxX = ((p?.width ?: 1000) - width).coerceAtLeast(0).toFloat()
                    val maxY = ((p?.height ?: 1800) - height).coerceAtLeast(0).toFloat()
                    x = (startTransX + dx).coerceIn(0f, maxX)
                    y = (startTransY + dy).coerceIn(0f, maxY)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (dragging) {
                    val p = parent as? View
                    val pw = (p?.width ?: 1).toFloat()
                    val ph = (p?.height ?: 1).toFloat()
                    val fx = ((x + width * 0.5f) / pw).coerceIn(0.05f, 0.95f)
                    val fy = ((y + height * 0.5f) / ph).coerceIn(0.12f, 0.85f)
                    PlayerPreferences.catPosXFraction = fx
                    PlayerPreferences.catPosYFraction = fy
                    onMovedFraction?.invoke(fx, fy)
                } else if (!longPressFired && event.actionMasked == MotionEvent.ACTION_UP) {
                    if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    triggerCutePop()
                    onTapCat?.invoke()
                }
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int =
        Color.argb((Color.alpha(color) * factor).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
