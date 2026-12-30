package com.springmelody.musicplayer.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.springmelody.musicplayer.R
import com.springmelody.musicplayer.data.LiveTheme
import com.springmelody.musicplayer.data.ParticleMode
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.Song
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class LiveBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private class Particle(
        var x: Float, var y: Float,
        var size: Float, var speedX: Float, var speedY: Float,
        var angle: Float, var spin: Float,
        var alpha: Float, var phase: Float, var colorTint: Int
    )

    private val particles = mutableListOf<Particle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val wavePath = Path()
    private val dstRect = RectF()
    private val srcRect = Rect()

    private var currentSong: Song? = null
    private var currentArtBmp: Bitmap? = null
    private var currentBlurBmp: Bitmap? = null
    private var customBgBmp: Bitmap? = null
    private var customBgBlurBmp: Bitmap? = null
    private var lastCustomUri: String? = null
    private var themeBgBmp: Bitmap? = null
    private var lastThemeBgRes: Int = -1

    private var adaptivePrimary = Color.parseColor("#88E8FF")
    private var adaptiveSecondary = Color.parseColor("#FFA6C9")

    private var isCardsMode = false
    private var isPlaying = false
    private var liveEnergy = 0f
    private var animTime = 0f
    private var lastFrameMs = 0L

    private var activeTheme = LiveTheme.SPRING_BLOSSOM
    private var activeParticle = ParticleMode.PETALS

    init {
        seedParticles(44)
    }

    fun setSong(song: Song?) {
        if (song?.id == currentSong?.id && currentArtBmp != null) return
        currentSong = song
        val art = BitmapLoader.getSongArt(context, song, 640)
        currentArtBmp = art
        currentBlurBmp = BitmapLoader.getBlurredArt(context, "art_${song?.id ?: "def"}", art)
        val (p, s) = BitmapLoader.extractColors(song?.id ?: "def", art)
        adaptivePrimary = p
        adaptiveSecondary = s
        invalidate()
    }

    fun setCardsMode(cardsMode: Boolean) {
        if (this.isCardsMode != cardsMode) {
            this.isCardsMode = cardsMode
            invalidate()
        }
    }

    fun setPlaybackState(playing: Boolean, energy: Float) {
        isPlaying = playing
        liveEnergy = energy
    }

    fun refreshPreferences() {
        activeTheme = LiveTheme.fromId(PlayerPreferences.liveThemeId)
        activeParticle = PlayerPreferences.particleMode

        val cUri = PlayerPreferences.customBgUri
        if (cUri != lastCustomUri) {
            lastCustomUri = cUri
            customBgBmp = cUri?.let { BitmapLoader.getCustomBg(context, it) }
            customBgBlurBmp = customBgBmp?.let { BitmapLoader.getBlurredArt(context, "cbg_$cUri", it) }
        }

        if (activeTheme.bgResId != lastThemeBgRes) {
            lastThemeBgRes = activeTheme.bgResId
            themeBgBmp = if (activeTheme.bgResId != 0) BitmapLoader.getResBitmap(context, activeTheme.bgResId, 1080) else null
        }

        val targetCount = (PlayerPreferences.particleIntensity * 0.55f).toInt().coerceIn(8, 85)
        if (particles.size != targetCount) seedParticles(targetCount)
        invalidate()
    }

    private fun seedParticles(count: Int) {
        particles.clear()
        for (i in 0 until count) {
            particles.add(
                Particle(
                    x = Random.nextFloat(),
                    y = Random.nextFloat(),
                    size = 0.5f + Random.nextFloat() * 1.1f,
                    speedX = (Random.nextFloat() - 0.5f) * 0.04f,
                    speedY = 0.025f + Random.nextFloat() * 0.065f,
                    angle = Random.nextFloat() * 360f,
                    spin = (Random.nextFloat() - 0.5f) * 45f,
                    alpha = 0.25f + Random.nextFloat() * 0.6f,
                    phase = Random.nextFloat() * 6.28f,
                    colorTint = i % 3
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = System.currentTimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = now
        val speedMul = if (PlayerPreferences.animationsEnabled) PlayerPreferences.motionSpeed / 100f else 0f
        animTime += dt * speedMul

        val wantBlur = if (isCardsMode) PlayerPreferences.blurBackgroundInCards else PlayerPreferences.blurBackgroundInPlayer

        // 1. Background Base Layer
        val baseBmp: Bitmap? = when {
            customBgBmp != null -> if (wantBlur) customBgBlurBmp else customBgBmp
            activeTheme == LiveTheme.SPRING_BLOSSOM -> {
                if (wantBlur) {
                    BitmapLoader.getBlurredArt(
                        context, "spring_blur_bg",
                        BitmapLoader.getResBitmap(context, R.drawable.bg_spring_stage, 1080)
                    )
                } else {
                    BitmapLoader.getResBitmap(context, R.drawable.bg_spring_stage, 1080)
                }
            }
            activeTheme == LiveTheme.PURE_GLASS -> {
                if (wantBlur) currentBlurBmp ?: themeBgBmp else currentArtBmp ?: themeBgBmp
            }
            activeTheme == LiveTheme.ADAPTIVE_ART -> {
                if (wantBlur) currentBlurBmp else currentArtBmp
            }
            else -> null
        }

        if (baseBmp != null) {
            drawCenterCrop(canvas, baseBmp, w, h)
        } else {
            val topC = if (activeTheme == LiveTheme.ADAPTIVE_ART) adaptivePrimary else activeTheme.bgTopColor
            val midC = activeTheme.bgMidColor
            val botC = activeTheme.bgBottomColor
            paint.shader = LinearGradient(0f, 0f, w * 0.4f, h, intArrayOf(topC, midC, botC), floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        // 2. Animated Ambient Glow Orbs (subtle depth + audio reaction)
        if (activeTheme != LiveTheme.SPRING_BLOSSOM || wantBlur) {
            val accent = if (PlayerPreferences.useCustomAccent) PlayerPreferences.accentColor
            else if (activeTheme == LiveTheme.ADAPTIVE_ART) adaptivePrimary else activeTheme.defaultAccent
            val sec = if (activeTheme == LiveTheme.ADAPTIVE_ART) adaptiveSecondary else activeTheme.secondaryAccent
            val pulse = 1f + (if (isPlaying) liveEnergy * 0.25f else 0f)

            val ox1 = w * (0.25f + 0.22f * sin(animTime * 0.42f))
            val oy1 = h * (0.28f + 0.14f * cos(animTime * 0.31f))
            paint.shader = RadialGradient(
                ox1, oy1, w * 0.65f * pulse,
                adjustAlpha(accent, if (activeTheme == LiveTheme.SPRING_BLOSSOM) 0.16f else 0.36f),
                Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)

            val ox2 = w * (0.78f + 0.18f * cos(animTime * 0.37f))
            val oy2 = h * (0.74f + 0.15f * sin(animTime * 0.29f))
            paint.shader = RadialGradient(
                ox2, oy2, w * 0.72f * pulse,
                adjustAlpha(sec, if (activeTheme == LiveTheme.SPRING_BLOSSOM) 0.14f else 0.32f),
                Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        // 3. Soft gradient dim overlay for crisp white text legibility (matching Photo 1!)
        val dimAlpha = (PlayerPreferences.backgroundDim / 100f).coerceIn(0f, 0.85f)
        val topDim = if (isCardsMode) dimAlpha * 0.35f else dimAlpha * 0.85f
        val midDim = if (isCardsMode) dimAlpha * 0.12f else dimAlpha * 0.65f
        val botDim = if (isCardsMode) dimAlpha * 0.55f else (dimAlpha + 0.24f).coerceAtMost(0.88f)
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.argb((topDim * 255).toInt(), 8, 12, 16),
                Color.argb((midDim * 255).toInt(), 8, 12, 16),
                Color.argb((botDim * 255).toInt(), 8, 12, 16)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // 4. Live Particle / Shader Effects
        if (activeParticle != ParticleMode.NONE && PlayerPreferences.animationsEnabled) {
            updateAndDrawParticles(canvas, w, h, dt * speedMul)
        }

        if (PlayerPreferences.animationsEnabled && speedMul > 0.01f) {
            postInvalidateOnAnimation()
        }
    }

    private fun updateAndDrawParticles(canvas: Canvas, w: Float, h: Float, dt: Float) {
        val accent = if (PlayerPreferences.useCustomAccent) PlayerPreferences.accentColor else activeTheme.defaultAccent
        val sec = activeTheme.secondaryAccent

        when (activeParticle) {
            ParticleMode.PETALS -> {
                for (p in particles) {
                    p.y += p.speedY * dt * 0.85f
                    p.x += (sin(animTime * 1.1f + p.phase) * 0.028f + p.speedX) * dt
                    p.angle += p.spin * dt
                    if (p.y > 1.08f) { p.y = -0.06f; p.x = Random.nextFloat() }
                    if (p.x < -0.06f) p.x = 1.06f
                    if (p.x > 1.06f) p.x = -0.06f

                    val px = p.x * w
                    val py = p.y * h
                    val r = p.size * 11f * resources.displayMetrics.density * 0.55f
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(p.angle)
                    val col = if (p.colorTint == 0) Color.WHITE else if (p.colorTint == 1) Color.parseColor("#FFF0F5") else Color.parseColor("#F4FFF9")
                    paint.color = adjustAlpha(col, p.alpha * 0.72f)
                    canvas.drawOval(-r, -r * 0.52f, r, r * 0.52f, paint)
                    canvas.restore()
                }
            }
            ParticleMode.BOKEH -> {
                for (p in particles.take(22)) {
                    p.y -= p.speedY * dt * 0.3f
                    p.x += sin(animTime * 0.4f + p.phase) * 0.012f * dt
                    if (p.y < -0.15f) { p.y = 1.15f; p.x = Random.nextFloat() }
                    val r = p.size * 44f * resources.displayMetrics.density * 0.48f * (1f + if (isPlaying) liveEnergy * 0.2f else 0f)
                    val col = if (p.colorTint == 0) Color.WHITE else if (p.colorTint == 1) accent else sec
                    paint.shader = RadialGradient(p.x * w, p.y * h, r, adjustAlpha(col, p.alpha * 0.26f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawCircle(p.x * w, p.y * h, r, paint)
                }
                paint.shader = null
            }
            ParticleMode.STARDUST -> {
                for (p in particles) {
                    p.y -= p.speedY * dt * 0.25f
                    if (p.y < -0.02f) { p.y = 1.02f; p.x = Random.nextFloat() }
                    val twinkle = (0.35f + 0.65f * ((sin(animTime * 2.8f + p.phase) + 1f) * 0.5f))
                    val col = if (p.colorTint == 0) Color.WHITE else accent
                    paint.color = adjustAlpha(col, p.alpha * twinkle)
                    val r = p.size * 3.8f * resources.displayMetrics.density * 0.4f
                    canvas.drawCircle(p.x * w, p.y * h, r, paint)
                }
            }
            ParticleMode.AURORA_WAVES -> {
                for (band in 0..2) {
                    wavePath.reset()
                    val baseY = h * (0.32f + band * 0.2f)
                    wavePath.moveTo(0f, h)
                    var x = 0f
                    while (x <= w + 40f) {
                        val amp = (36f + band * 18f) * (1f + if (isPlaying) liveEnergy * 0.55f else 0f)
                        val y = baseY + sin(x * 0.0045f + animTime * (0.8f + band * 0.25f) + band * 1.4f) * amp +
                            cos(x * 0.002f - animTime * 0.4f) * amp * 0.45f
                        wavePath.lineTo(x, y)
                        x += 28f
                    }
                    wavePath.lineTo(w, h)
                    wavePath.close()
                    val col = when (band) { 0 -> accent; 1 -> sec; else -> Color.WHITE }
                    paint.shader = LinearGradient(0f, baseY - 80f, 0f, baseY + 260f, adjustAlpha(col, 0.16f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawPath(wavePath, paint)
                }
                paint.shader = null
            }
            ParticleMode.GLASS_RAIN -> {
                paint.strokeCap = Paint.Cap.ROUND
                for (p in particles) {
                    p.y += p.speedY * dt * 2.6f
                    if (p.y > 1.08f) { p.y = -0.08f; p.x = Random.nextFloat() }
                    val px = p.x * w
                    val py = p.y * h
                    val len = p.size * 26f * resources.displayMetrics.density * 0.5f
                    paint.strokeWidth = p.size * 2.2f
                    paint.color = adjustAlpha(Color.WHITE, p.alpha * 0.34f)
                    canvas.drawLine(px, py, px - len * 0.1f, py + len, paint)
                }
            }
            ParticleMode.SHOOTING_STARS -> {
                paint.strokeCap = Paint.Cap.ROUND
                for (p in particles.take(12)) {
                    p.x -= p.speedY * dt * 1.8f
                    p.y += p.speedY * dt * 1.15f
                    if (p.y > 1.1f || p.x < -0.2f) {
                        p.x = 0.2f + Random.nextFloat() * 1.1f
                        p.y = -0.1f - Random.nextFloat() * 0.4f
                    }
                    val px = p.x * w
                    val py = p.y * h
                    val tail = p.size * 85f
                    val col = if (p.colorTint == 0) Color.WHITE else accent
                    paint.strokeWidth = p.size * 2.6f
                    paint.shader = LinearGradient(px, py, px + tail, py - tail * 0.65f, adjustAlpha(col, p.alpha * 0.85f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawLine(px, py, px + tail, py - tail * 0.65f, paint)
                }
                paint.shader = null
            }
            ParticleMode.NONE -> Unit
        }
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, vw: Float, vh: Float) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = maxOf(vw / bw, vh / bh)
        val sw = bw * scale
        val sh = bh * scale
        val dx = (vw - sw) * 0.5f
        val dy = (vh - sh) * 0.5f
        srcRect.set(0, 0, bmp.width, bmp.height)
        dstRect.set(dx, dy, dx + sw, dy + sh)
        canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val a = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }
}
