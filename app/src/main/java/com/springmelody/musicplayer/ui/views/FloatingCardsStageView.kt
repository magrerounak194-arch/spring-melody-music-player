package com.springmelody.musicplayer.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.springmelody.musicplayer.data.CardLayoutMode
import com.springmelody.musicplayer.data.MusicRepository
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.Song
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact Photo-2 inspired 3D Floating Translucent Frosted Glass Music Cards Stage!
 *
 * Features:
 * - Floating translucent glass music cards at authentic 3D depth layers around the center scene
 * - Live gentle bobbing, floating tilt, and optional gyroscope 3D parallax
 * - Each card renders rounded album artwork, title, artist, favorite heart, progress line,
 *   timestamps, and crisp working Prev / circular white Play/Pause / Next controls!
 * - Swiping/sliding left or right smoothly slides ALL floating cards in 3D space AND immediately
 *   changes the playing song!
 * - Tapping any background/side card glides it forward & plays that song!
 * - Supports 5 animated layout modes: FLOATING_3D, CAROUSEL, COVERFLOW, STACK_DECK, ORBIT_RING!
 */
class FloatingCardsStageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Callback {
        fun onCardSelected(queueIndex: Int)
        fun onTogglePlayPause()
        fun onNext()
        fun onPrev()
        fun onToggleFavorite(song: Song)
        fun onOpenNowPlaying()
    }

    var callback: Callback? = null

    private var songs: List<Song> = emptyList()
    private var currentIndex: Int = 0
    private var isPlaying: Boolean = false
    private var positionMs: Long = 0L
    private var durationMs: Long = 1L
    private var accentColor: Int = Color.parseColor("#88E8FF")
    private var secondaryColor: Int = Color.parseColor("#FFA6C9")
    private var liveEnergy: Float = 0f

    // Continuous smooth swipe/orbit offset (in card steps)
    private var scrollOffset: Float = 0f
    private var dragStartX: Float = 0f
    private var dragStartY: Float = 0f
    private var dragBaseOffset: Float = 0f
    private var isDragging: Boolean = false
    private var hasDraggedBeyondSlop: Boolean = false
    private var settleAnimator: ValueAnimator? = null

    // Parallax tilt from device gyroscope/accelerometer
    private var tiltX: Float = 0f
    private var tiltY: Float = 0f

    private var animTime = 0f
    private var lastFrameMs = 0L

    private class HitBox(
        val rect: RectF,
        val queueIndex: Int,
        val action: String // "card", "play", "next", "prev", "heart"
    )
    private val hitBoxes = mutableListOf<HitBox>()

    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 240, 248, 255) }
    private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 240, 248, 255) }

    private val clipPath = Path()
    private val glyphPath = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()

    fun setData(
        queue: List<Song>,
        activeIndex: Int,
        playing: Boolean,
        posMs: Long,
        durMs: Long,
        energy: Float,
        accent: Int,
        secondary: Int
    ) {
        val listChanged = songs.size != queue.size || (queue.isNotEmpty() && songs.firstOrNull()?.id != queue.firstOrNull()?.id)
        songs = queue
        if (currentIndex != activeIndex && !isDragging) {
            currentIndex = activeIndex
            animateScrollTo(0f)
        } else if (listChanged) {
            currentIndex = activeIndex
            scrollOffset = 0f
        }
        isPlaying = playing
        positionMs = posMs
        durationMs = durMs.coerceAtLeast(1L)
        liveEnergy = energy
        accentColor = accent
        secondaryColor = secondary
        invalidate()
    }

    fun setParallaxTilt(tx: Float, ty: Float) {
        if (!PlayerPreferences.gyroParallax) {
            tiltX = 0f; tiltY = 0f
            return
        }
        tiltX = tiltX * 0.85f + tx.coerceIn(-1f, 1f) * 0.15f
        tiltY = tiltY * 0.85f + ty.coerceIn(-1f, 1f) * 0.15f
    }

    private fun animateScrollTo(target: Float, onDone: (() -> Unit)? = null) {
        settleAnimator?.cancel()
        settleAnimator = ValueAnimator.ofFloat(scrollOffset, target).apply {
            duration = 320L
            interpolator = DecelerateInterpolator(2.1f)
            addUpdateListener {
                scrollOffset = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onDone?.invoke()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || songs.isEmpty()) return

        val now = System.currentTimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = now
        val speedMul = if (PlayerPreferences.animationsEnabled) PlayerPreferences.motionSpeed / 100f else 0f
        animTime += dt * speedMul

        hitBoxes.clear()

        val n = songs.size
        val layoutMode = PlayerPreferences.cardLayoutMode
        val cardRadius = (PlayerPreferences.cardCornerRadiusDp.toFloat()).coerceIn(14f, 34f) * resources.displayMetrics.density

        // Prepare render slots sorted back-to-front so hero cards always sit crisp in front!
        class Slot(
            val queueIdx: Int,
            val cx: Float, val cy: Float,
            val cw: Float, val ch: Float,
            val rotDeg: Float,
            val scale: Float,
            val alpha: Float,
            val depth: Float, // higher draws on top
            val isHero: Boolean,
            val isHorizontalMini: Boolean
        )

        val slots = mutableListOf<Slot>()
        val d = resources.displayMetrics.density

        when (layoutMode) {
            CardLayoutMode.FLOATING_3D -> {
                // Exact Photo-2 inspired dreamy composition!
                // Ambient smaller cards float overhead & low, leaving the center couple/scene visible,
                // while two large vertical frosted-glass hero cards flank left & right and swipe smoothly!
                val count = minOf(n, 7)
                // 0 = Active Left/Front Hero, +1 = Right Hero, -1 = Upper-Left mini, +2 = Upper-Right mini,
                // -2 = Lower-Left horizontal mini, +3 = Lower-Right mini, +4 = Deep Center-Top mini
                data class Anchor(val rx: Float, val ry: Float, val rw: Float, val rh: Float, val rot: Float, val depth: Float, val alpha: Float, val hero: Boolean, val horiz: Boolean)
                val anchors = listOf(
                    Anchor(0.24f, 0.56f, 0.44f, 0.34f, -2.5f, 10f, 1.0f, true, false),   // Main Hero Left (like "Tum Hi Ho" in Photo 2!)
                    Anchor(0.77f, 0.55f, 0.42f, 0.33f, 2.5f, 9f, 0.96f, true, false),    // Second Hero Right (like "Kesariya" in Photo 2!)
                    Anchor(0.20f, 0.21f, 0.39f, 0.145f, -5.0f, 6f, 0.88f, false, true),  // Upper Left Mini Glass ("Perfect")
                    Anchor(0.82f, 0.22f, 0.36f, 0.14f, 6.5f, 5f, 0.86f, false, true),    // Upper Right Mini Glass ("Can't Help...")
                    Anchor(0.18f, 0.83f, 0.38f, 0.135f, 4.0f, 7f, 0.88f, false, true),   // Bottom Left Mini Glass ("Love Yourself")
                    Anchor(0.82f, 0.81f, 0.35f, 0.13f, -4.0f, 4f, 0.80f, false, true),   // Bottom Right Mini Glass
                    Anchor(0.56f, 0.26f, 0.25f, 0.16f, -1.5f, 3f, 0.72f, false, false)   // Deep Floating Center-Top Card
                )

                val shift = scrollOffset
                for (k in 0 until count) {
                    val qIdx = ((currentIndex + k) % n + n) % n
                    // Interpolate card position across anchors smoothly when user swipes!
                    val rawPos = ((k + shift) % count + count) % count
                    val i0 = rawPos.toInt().coerceIn(0, anchors.lastIndex)
                    val i1 = ((i0 + 1) % count).coerceIn(0, anchors.lastIndex)
                    val f = rawPos - i0
                    val a0 = anchors[i0]
                    val a1 = anchors[i1]

                    val bobY = sin(animTime * (0.9f + (k % 3) * 0.25f) + k * 1.4f) * (7f * d)
                    val bobX = cos(animTime * 0.55f + k * 1.9f) * (4f * d)
                    val px = lerp(a0.rx, a1.rx, f) * w + bobX + tiltX * (14f * d) * lerp(a0.depth, a1.depth, f) / 10f
                    val py = lerp(a0.ry, a1.ry, f) * h + bobY + tiltY * (10f * d) * lerp(a0.depth, a1.depth, f) / 10f
                    val cw = lerp(a0.rw, a1.rw, f) * w
                    val ch = lerp(a0.rh, a1.rh, f) * h
                    val rot = lerp(a0.rot, a1.rot, f) + sin(animTime * 0.7f + k) * 1.2f
                    val dep = lerp(a0.depth, a1.depth, f)
                    val alp = lerp(a0.alpha, a1.alpha, f)
                    val isHero = (i0 == 0 && f < 0.5f) || (i1 == 0 && f >= 0.5f) || (i0 == 1 && f < 0.5f)
                    val isHoriz = if (f < 0.5f) a0.horiz else a1.horiz

                    slots.add(Slot(qIdx, px, py, cw, ch, rot, 1f, alp, dep, isHero, isHoriz))
                }
            }

            CardLayoutMode.CAROUSEL, CardLayoutMode.COVERFLOW -> {
                val maxSide = minOf(n, 5)
                val centerX = w * 0.5f
                val centerY = h * 0.52f
                val heroW = w * 0.68f
                val heroH = h * 0.49f

                for (rel in -2..2) {
                    val idx = ((currentIndex + rel) % n + n) % n
                    if (abs(rel) >= maxSide) continue
                    val p = rel + scrollOffset
                    val dist = abs(p)
                    val scale = (1f - dist * 0.18f).coerceIn(0.55f, 1.0f)
                    val spread = if (layoutMode == CardLayoutMode.COVERFLOW) w * 0.48f else w * 0.62f
                    val cx = centerX + p * spread + tiltX * (10f * d) * (1f - dist * 0.3f)
                    val bob = sin(animTime * 1.0f + idx) * (6f * d)
                    val cy = centerY + dist * 22f * d + bob + tiltY * (8f * d)
                    val rot = if (layoutMode == CardLayoutMode.COVERFLOW) p * 11f else p * 4.5f
                    val alpha = (1f - dist * 0.28f).coerceIn(0.28f, 1f)
                    slots.add(Slot(idx, cx, cy, heroW * scale, heroH * scale, rot, scale, alpha, 10f - dist, dist < 0.48f, false))
                }
            }

            CardLayoutMode.STACK_DECK -> {
                val count = minOf(n, 5)
                val cx0 = w * 0.5f
                val cy0 = h * 0.52f
                val heroW = w * 0.72f
                val heroH = h * 0.50f
                for (k in (count - 1) downTo 0) {
                    val idx = ((currentIndex + k) % n + n) % n
                    val p = k + (if (k == 0) scrollOffset else scrollOffset * 0.22f)
                    val scale = (1f - k * 0.065f).coerceIn(0.7f, 1f)
                    val cx = cx0 + (if (k == 0) scrollOffset * w * 0.55f else k * 8f * d) + tiltX * (8f * d)
                    val cy = cy0 - k * 18f * d + sin(animTime * 0.9f + k) * (4f * d)
                    val rot = if (k == 0) scrollOffset * 10f else (if (k % 2 == 0) 2.5f else -2.5f) * k * 0.6f
                    val alpha = (1f - k * 0.14f).coerceIn(0.4f, 1f)
                    slots.add(Slot(idx, cx, cy, heroW * scale, heroH * scale, rot, scale, alpha, (count - k).toFloat(), k == 0, false))
                }
            }

            CardLayoutMode.ORBIT_RING -> {
                val count = minOf(n, 6)
                val centerX = w * 0.5f
                val centerY = h * 0.50f
                val rx = w * 0.34f
                val ry = h * 0.22f
                for (k in 0 until count) {
                    val idx = ((currentIndex + k) % n + n) % n
                    val angle = ((k + scrollOffset) / count.toFloat()) * (2f * PI.toFloat()) + PI.toFloat() * 0.5f + animTime * 0.06f
                    val z = (sin(angle) + 1f) * 0.5f // 0=back, 1=front
                    val cx = centerX + cos(angle) * rx + tiltX * 14f * d * z
                    val cy = centerY + sin(angle) * ry + tiltY * 10f * d * z
                    val scale = 0.56f + z * 0.44f
                    val cw = w * 0.46f * scale
                    val ch = h * 0.33f * scale
                    val rot = cos(angle) * 6f
                    val alpha = 0.55f + z * 0.45f
                    slots.add(Slot(idx, cx, cy, cw, ch, rot, scale, alpha, z * 10f, z > 0.85f, false))
                }
            }
        }

        // Draw back to front
        slots.sortBy { it.depth }
        for (slot in slots) {
            val song = songs.getOrNull(slot.queueIdx) ?: continue
            val isActiveSong = slot.queueIdx == currentIndex
            drawGlassCard(
                canvas = canvas,
                song = song,
                queueIndex = slot.queueIdx,
                cx = slot.cx,
                cy = slot.cy,
                cw = slot.cw,
                ch = slot.ch,
                rotDeg = slot.rotDeg,
                alpha = slot.alpha,
                corner = (cardRadius * (if (slot.isHorizontalMini) 0.72f else 0.92f)).coerceAtLeast(12f * d),
                isActiveSong = isActiveSong,
                isHero = slot.isHero,
                isHorizontalMini = slot.isHorizontalMini
            )
        }

        if (PlayerPreferences.animationsEnabled && speedMul > 0.01f) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawGlassCard(
        canvas: Canvas,
        song: Song,
        queueIndex: Int,
        cx: Float, cy: Float,
        cw: Float, ch: Float,
        rotDeg: Float,
        alpha: Float,
        corner: Float,
        isActiveSong: Boolean,
        isHero: Boolean,
        isHorizontalMini: Boolean
    ) {
        val d = resources.displayMetrics.density
        val left = cx - cw * 0.5f
        val top = cy - ch * 0.5f
        val right = cx + cw * 0.5f
        val bottom = cy + ch * 0.5f
        val cardRect = RectF(left, top, right, bottom)

        canvas.save()
        canvas.rotate(rotDeg, cx, cy)

        val aInt = (alpha * 255).toInt().coerceIn(0, 255)
        val glassOp = (PlayerPreferences.glassOpacity / 100f).coerceIn(0.14f, 0.72f)
        val glowStr = PlayerPreferences.glassBorderGlow / 100f

        // 1. Soft drop glow behind active hero card
        shadowPaint.color = Color.argb(((if (isActiveSong) 0.36f else 0.20f) * alpha * 255).toInt(), 8, 12, 18)
        dstRect.set(left + 2f, top + 6f * d, right + 2f, bottom + 8f * d)
        canvas.drawRoundRect(dstRect, corner, corner, shadowPaint)

        // 2. Translucent frosted glass gradient body (Photo 2 exact airy frost look!)
        glassPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(
                Color.argb(((glassOp + 0.26f).coerceAtMost(0.76f) * alpha * 255).toInt(), 245, 250, 255),
                Color.argb(((glassOp + 0.08f).coerceAtMost(0.62f) * alpha * 255).toInt(), 205, 218, 226),
                Color.argb(((glassOp * 0.88f).coerceAtLeast(0.14f) * alpha * 255).toInt(), 130, 150, 162)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(cardRect, corner, corner, glassPaint)
        glassPaint.shader = null

        // 3. Crisp glass border rim (accent-tinted for currently playing card!)
        strokePaint.strokeWidth = (if (isActiveSong) 2.2f else 1.2f) * d * 0.75f
        strokePaint.color = if (isActiveSong && glowStr > 0.1f) {
            Color.argb(((0.55f + 0.35f * glowStr) * alpha * 255).toInt(), Color.red(blendWhite(accentColor, 0.45f)), Color.green(blendWhite(accentColor, 0.45f)), Color.blue(blendWhite(accentColor, 0.45f)))
        } else {
            Color.argb((0.52f * alpha * 255).toInt(), 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, corner, corner, strokePaint)

        val bmp = BitmapLoader.getSongArt(context, song, 384)
        val pad = (if (isHorizontalMini) 9f else 12f) * d

        if (isHorizontalMini) {
            // Compact horizontal floating card (like "Perfect" / "Love Yourself" in Photo 2!)
            val artSize = (ch - pad * 2f) * 0.62f
            val artRect = RectF(left + pad, top + pad, left + pad + artSize, top + pad + artSize)
            drawRoundedBitmap(canvas, bmp, artRect, artSize * 0.2f, aInt)

            val tx = artRect.right + 8f * d
            val maxTw = (right - pad - tx).coerceAtLeast(20f)
            titlePaint.textSize = (ch * 0.155f).coerceIn(10f * d, 14.5f * d)
            titlePaint.alpha = aInt
            val titleTxt = TextUtils.ellipsize(song.title, titlePaint, maxTw, TextUtils.TruncateAt.END).toString()
            canvas.drawText(titleTxt, tx, artRect.top + artSize * 0.42f, titlePaint)

            subPaint.textSize = (ch * 0.115f).coerceIn(8.5f * d, 11.5f * d)
            subPaint.alpha = (aInt * 0.85f).toInt()
            val artTxt = TextUtils.ellipsize(song.artist, subPaint, maxTw, TextUtils.TruncateAt.END).toString()
            canvas.drawText(artTxt, tx, artRect.top + artSize * 0.80f, subPaint)

            // Mini bottom bar + controls
            val barY = bottom - pad - 15f * d
            iconPaint.alpha = (aInt * 0.35f).toInt()
            canvas.drawLine(left + pad, barY, right - pad, barY, iconPaint.apply { strokeWidth = 2.5f })
            if (isActiveSong) {
                val frac = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                iconPaint.alpha = aInt
                canvas.drawLine(left + pad, barY, left + pad + (cw - pad * 2f) * frac, barY, iconPaint)
            }
            val cyCtrl = bottom - pad - 2f * d
            drawMiniGlyphs(canvas, cx, cyCtrl, 7f * d, isActiveSong && isPlaying, aInt)
        } else {
            // Vertical Hero Frosted Card (like "Tum Hi Ho" & "Kesariya" in Photo 2!)
            val artH = ch * 0.54f
            val artRect = RectF(left + pad, top + pad, right - pad, top + pad + artH)
            drawRoundedBitmap(canvas, bmp, artRect, corner * 0.62f, aInt)

            // Title & Heart
            val heartSize = 15f * d
            val heartCx = right - pad - heartSize * 0.6f
            val titleY = artRect.bottom + (ch * 0.085f)
            val maxTw = (heartCx - heartSize - (left + pad)).coerceAtLeast(30f)

            titlePaint.textSize = (cw * 0.095f).coerceIn(12f * d, 19f * d)
            titlePaint.alpha = aInt
            val titleTxt = TextUtils.ellipsize(song.title, titlePaint, maxTw, TextUtils.TruncateAt.END).toString()
            canvas.drawText(titleTxt, left + pad, titleY, titlePaint)

            subPaint.textSize = (cw * 0.068f).coerceIn(9.5f * d, 13.5f * d)
            subPaint.alpha = (aInt * 0.85f).toInt()
            val artTxt = TextUtils.ellipsize(song.artist, subPaint, maxTw + 14f * d, TextUtils.TruncateAt.END).toString()
            canvas.drawText(artTxt, left + pad, titleY + subPaint.textSize * 1.32f, subPaint)

            // Favorite heart icon
            val isFav = PlayerPreferences.isFavorite(song.id)
            drawHeart(canvas, heartCx, titleY - 3f * d, heartSize * 0.58f, isFav, aInt)

            // Progress bar + timestamps
            val barY = titleY + ch * 0.125f
            val barL = left + pad
            val barR = right - pad
            val barW = barR - barL
            val prog = if (isActiveSong) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0.34f
            iconPaint.strokeWidth = 2.6f * d * 0.7f
            iconPaint.alpha = (aInt * 0.38f).toInt()
            canvas.drawLine(barL, barY, barR, barY, iconPaint)
            iconPaint.alpha = aInt
            canvas.drawLine(barL, barY, barL + barW * prog, barY, iconPaint)
            canvas.drawCircle(barL + barW * prog, barY, 3.8f * d, iconPaint)

            timePaint.textSize = (cw * 0.052f).coerceIn(7.5f * d, 10.5f * d)
            timePaint.alpha = (aInt * 0.78f).toInt()
            val curTxt = if (isActiveSong) MusicRepository.formatMs(positionMs) else "0:00"
            val durTxt = MusicRepository.formatMs(if (isActiveSong) durationMs else song.durationMs)
            canvas.drawText(curTxt, barL, barY + timePaint.textSize * 1.35f, timePaint)
            val dw = timePaint.measureText(durTxt)
            canvas.drawText(durTxt, barR - dw, barY + timePaint.textSize * 1.35f, timePaint)

            // Bottom transport row (Prev, Circular White Play/Pause, Next — exact Photo 2!)
            val ctrlY = bottom - pad - ch * 0.085f
            val playR = (ch * 0.072f).coerceIn(13f * d, 21f * d)
            val btnGap = (cw * 0.24f).coerceIn(30f * d, 52f * d)

            // White frosted circular play button
            iconPaint.color = Color.argb((alpha * 240).toInt(), 255, 255, 255)
            canvas.drawCircle(cx, ctrlY, playR, iconPaint)
            iconPaint.color = Color.argb((alpha * 255).toInt(), 36, 46, 54)
            if (isActiveSong && isPlaying) {
                val bw = playR * 0.22f
                val bh = playR * 0.65f
                val gap = playR * 0.14f
                canvas.drawRect(cx - gap - bw, ctrlY - bh * 0.5f, cx - gap, ctrlY + bh * 0.5f, iconPaint)
                canvas.drawRect(cx + gap, ctrlY - bh * 0.5f, cx + gap + bw, ctrlY + bh * 0.5f, iconPaint)
            } else {
                glyphPath.reset()
                glyphPath.moveTo(cx - playR * 0.25f, ctrlY - playR * 0.36f)
                glyphPath.lineTo(cx + playR * 0.38f, ctrlY)
                glyphPath.lineTo(cx - playR * 0.25f, ctrlY + playR * 0.36f)
                glyphPath.close()
                canvas.drawPath(glyphPath, iconPaint)
            }

            // Prev & Next glyphs
            iconPaint.color = Color.argb(aInt, 255, 255, 255)
            drawSkipGlyph(canvas, cx - btnGap, ctrlY, playR * 0.52f, false)
            drawSkipGlyph(canvas, cx + btnGap, ctrlY, playR * 0.52f, true)

            // Record hitboxes in unrotated screen coords for crisp taps!
            if (isHero) {
                val hitPlayR = playR * 1.45f
                hitBoxes.add(HitBox(RectF(cx - hitPlayR, ctrlY - hitPlayR, cx + hitPlayR, ctrlY + hitPlayR), queueIndex, "play"))
                hitBoxes.add(HitBox(RectF(cx - btnGap - 22f * d, ctrlY - 22f * d, cx - btnGap + 22f * d, ctrlY + 22f * d), queueIndex, "prev"))
                hitBoxes.add(HitBox(RectF(cx + btnGap - 22f * d, ctrlY - 22f * d, cx + btnGap + 22f * d, ctrlY + 22f * d), queueIndex, "next"))
                hitBoxes.add(HitBox(RectF(heartCx - 20f * d, titleY - 24f * d, heartCx + 20f * d, titleY + 14f * d), queueIndex, "heart"))
            }
        }

        // Card tap fallback hitbox
        hitBoxes.add(HitBox(cardRect, queueIndex, "card"))
        iconPaint.color = Color.WHITE
        canvas.restore()
    }

    private fun drawRoundedBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float, alpha: Int) {
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(dst, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val sw = bw * scale
        val sh = bh * scale
        srcRect.set(0, 0, bmp.width, bmp.height)
        dstRect.set(dst.centerX() - sw * 0.5f, dst.centerY() - sh * 0.5f, dst.centerX() + sw * 0.5f, dst.centerY() + sh * 0.5f)
        bmpPaint.alpha = alpha
        canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
        bmpPaint.alpha = 255
        canvas.restore()
    }

    private fun drawMiniGlyphs(canvas: Canvas, cx: Float, cy: Float, r: Float, playing: Boolean, alpha: Int) {
        iconPaint.color = Color.argb(alpha, 255, 255, 255)
        drawSkipGlyph(canvas, cx - r * 2.8f, cy, r * 0.8f, false)
        drawSkipGlyph(canvas, cx + r * 2.8f, cy, r * 0.8f, true)
        if (playing) {
            canvas.drawRect(cx - r * 0.5f, cy - r * 0.7f, cx - r * 0.12f, cy + r * 0.7f, iconPaint)
            canvas.drawRect(cx + r * 0.12f, cy - r * 0.7f, cx + r * 0.5f, cy + r * 0.7f, iconPaint)
        } else {
            glyphPath.reset()
            glyphPath.moveTo(cx - r * 0.4f, cy - r * 0.65f)
            glyphPath.lineTo(cx + r * 0.55f, cy)
            glyphPath.lineTo(cx - r * 0.4f, cy + r * 0.65f)
            glyphPath.close()
            canvas.drawPath(glyphPath, iconPaint)
        }
    }

    private fun drawSkipGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, isNext: Boolean) {
        val dir = if (isNext) 1f else -1f
        glyphPath.reset()
        glyphPath.moveTo(cx - dir * r * 0.65f, cy - r * 0.68f)
        glyphPath.lineTo(cx + dir * r * 0.45f, cy)
        glyphPath.lineTo(cx - dir * r * 0.65f, cy + r * 0.68f)
        glyphPath.close()
        canvas.drawPath(glyphPath, iconPaint)
        val bx = cx + dir * r * 0.58f
        canvas.drawRect(bx - r * 0.12f, cy - r * 0.68f, bx + r * 0.12f, cy + r * 0.68f, iconPaint)
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, r: Float, filled: Boolean, alpha: Int) {
        glyphPath.reset()
        glyphPath.moveTo(cx, cy + r * 0.85f)
        glyphPath.cubicTo(cx - r * 1.4f, cy + r * 0.05f, cx - r * 1.2f, cy - r * 1.0f, cx, cy - r * 0.28f)
        glyphPath.cubicTo(cx + r * 1.2f, cy - r * 1.0f, cx + r * 1.4f, cy + r * 0.05f, cx, cy + r * 0.85f)
        glyphPath.close()
        if (filled) {
            iconPaint.style = Paint.Style.FILL
            iconPaint.color = Color.argb(alpha, 255, 86, 118)
            canvas.drawPath(glyphPath, iconPaint)
            iconPaint.color = Color.WHITE
        } else {
            strokePaint.strokeWidth = 2.2f
            strokePaint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawPath(glyphPath, strokePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settleAnimator?.cancel()
                dragStartX = event.x
                dragStartY = event.y
                dragBaseOffset = scrollOffset
                isDragging = true
                hasDraggedBeyondSlop = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - dragStartX
                val dy = event.y - dragStartY
                if (abs(dx) > 10f * d || abs(dy) > 10f * d) hasDraggedBeyondSlop = true
                if (hasDraggedBeyondSlop && abs(dx) > abs(dy) * 0.7f) {
                    scrollOffset = dragBaseOffset + (dx / (width * 0.55f)).coerceIn(-1.2f, 1.2f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = event.x - dragStartX
                val dy = event.y - dragStartY
                isDragging = false
                if (!hasDraggedBeyondSlop) {
                    handleTap(event.x, event.y)
                    return true
                }
                // Vertical swipe up opens full Now Playing screen!
                if (dy < -95f * d && abs(dy) > abs(dx)) {
                    animateScrollTo(0f)
                    callback?.onOpenNowPlaying()
                    return true
                }
                // Horizontal swipe changes song immediately!
                if (dx < -55f * d && songs.size > 1) {
                    if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    animateScrollTo(-1f) {
                        scrollOffset = 0f
                        callback?.onNext()
                    }
                } else if (dx > 55f * d && songs.size > 1) {
                    if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    animateScrollTo(1f) {
                        scrollOffset = 0f
                        callback?.onPrev()
                    }
                } else {
                    animateScrollTo(0f)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleTap(x: Float, y: Float) {
        // Iterate from most specific buttons first (drawn front-to-back)
        for (hb in hitBoxes) {
            if (hb.action != "card" && hb.rect.contains(x, y)) {
                if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                when (hb.action) {
                    "play" -> {
                        if (hb.queueIndex != currentIndex) callback?.onCardSelected(hb.queueIndex)
                        else callback?.onTogglePlayPause()
                    }
                    "next" -> callback?.onNext()
                    "prev" -> callback?.onPrev()
                    "heart" -> songs.getOrNull(hb.queueIndex)?.let { callback?.onToggleFavorite(it) }
                }
                return
            }
        }
        // Check card body taps (front-most first)
        for (hb in hitBoxes.asReversed()) {
            if (hb.action == "card" && hb.rect.contains(x, y)) {
                if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (hb.queueIndex == currentIndex) {
                    callback?.onOpenNowPlaying()
                } else {
                    callback?.onCardSelected(hb.queueIndex)
                }
                return
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun blendWhite(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * factor).toInt(),
        (Color.green(color) + (255 - Color.green(color)) * factor).toInt(),
        (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt()
    )
}
