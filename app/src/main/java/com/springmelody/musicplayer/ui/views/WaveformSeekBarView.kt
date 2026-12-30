package com.springmelody.musicplayer.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.springmelody.musicplayer.audio.PlayerController
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.VisualizerMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact Photo-1 style Mirrored Waveform Seek Bar with glowing progress line,
 * draggable thumb, real-time audio-reactive spectrum bars, and 5 selectable styles!
 */
class WaveformSeekBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onSeekListener: ((progressFraction: Float, fromUserFinal: Boolean) -> Unit)? = null

    private var progress: Float = 0f
    private var isPlaying: Boolean = false
    private var isDragging: Boolean = false
    private var accentColor: Int = Color.parseColor("#88E8FF")
    private var secondaryColor: Int = Color.parseColor("#FFA6C9")

    private val barCount = 54
    private val baseProfile = FloatArray(barCount) { i ->
        val x = i.toFloat() / (barCount - 1)
        val env = 0.25f + 0.55f * abs(sin(x * 3.14159f * 4.2f)) + 0.22f * abs(cos(x * 3.14159f * 9.5f))
        env.coerceIn(0.16f, 1.0f)
    }
    private val animatedBars = FloatArray(barCount) { baseProfile[it] * 0.45f }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wavePath = Path()
    private var animTime = 0f
    private var lastFrameMs = 0L

    fun setProgress(fraction: Float, playing: Boolean) {
        if (!isDragging) progress = fraction.coerceIn(0f, 1f)
        isPlaying = playing
        invalidate()
    }

    fun setAccentColors(primary: Int, secondary: Int) {
        accentColor = primary
        secondaryColor = secondary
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
        if (isPlaying && PlayerPreferences.animationsEnabled) {
            animTime += dt * (PlayerPreferences.motionSpeed / 100f)
        }

        val padH = 14f * resources.displayMetrics.density
        val usableW = (w - padH * 2f).coerceAtLeast(1f)
        val baselineY = h * 0.62f
        val maxUp = h * 0.46f
        val thumbX = padH + usableW * progress

        // Update animated bar heights from real FFT visualizer OR smooth harmonic synthesis
        val spectrum = PlayerController.getLiveSpectrum()
        val hasReal = PlayerController.hasLiveVisualizer() && isPlaying
        val sens = (PlayerPreferences.visualizerSensitivity / 100f).coerceIn(0.4f, 1.8f)

        for (i in 0 until barCount) {
            val target = if (isPlaying && PlayerPreferences.animationsEnabled) {
                if (hasReal) {
                    val sIdx = ((i.toFloat() / barCount) * (spectrum.size - 1)).toInt().coerceIn(0, spectrum.size - 1)
                    (baseProfile[i] * 0.35f + spectrum[sIdx] * 0.85f * sens).coerceIn(0.14f, 1.0f)
                } else {
                    val wave = (sin(animTime * 4.5f + i * 0.45f) * 0.5f + 0.5f) * 0.45f +
                        (cos(animTime * 2.9f - i * 0.28f) * 0.5f + 0.5f) * 0.32f
                    (baseProfile[i] * (0.35f + wave * 0.8f * sens)).coerceIn(0.14f, 1.0f)
                }
            } else {
                baseProfile[i] * 0.42f
            }
            animatedBars[i] = animatedBars[i] * 0.72f + target * 0.28f
        }

        val mode = PlayerPreferences.visualizerMode
        when (mode) {
            VisualizerMode.MIRROR_BARS, VisualizerMode.LED_MATRIX -> {
                val step = usableW / barCount
                barPaint.strokeWidth = (step * 0.48f).coerceIn(2.4f, 7f)
                for (i in 0 until barCount) {
                    val x = padH + i * step + step * 0.5f
                    val amp = animatedBars[i] * maxUp
                    val played = x <= thumbX
                    barPaint.color = if (played) {
                        Color.argb(230, Color.red(blendColor(Color.WHITE, accentColor, 0.38f)), Color.green(blendColor(Color.WHITE, accentColor, 0.38f)), Color.blue(blendColor(Color.WHITE, accentColor, 0.38f)))
                    } else {
                        Color.argb(105, 255, 255, 255)
                    }
                    if (mode == VisualizerMode.MIRROR_BARS) {
                        canvas.drawLine(x, baselineY - amp, x, baselineY + amp * 0.22f, barPaint)
                    } else {
                        val segs = (amp / 10f).toInt().coerceAtLeast(1)
                        for (s in 0 until segs) {
                            val sy = baselineY - s * 10f - 4f
                            canvas.drawLine(x, sy, x, sy - 4.5f, barPaint)
                        }
                    }
                }
            }
            VisualizerMode.SMOOTH_WAVE -> {
                wavePath.reset()
                wavePath.moveTo(padH, baselineY)
                for (i in 0 until barCount) {
                    val x = padH + usableW * (i.toFloat() / (barCount - 1))
                    val y = baselineY - animatedBars[i] * maxUp * 0.9f
                    wavePath.lineTo(x, y)
                }
                wavePath.lineTo(padH + usableW, baselineY)
                wavePath.close()
                barPaint.shader = LinearGradient(padH, baselineY - maxUp, padH + usableW, baselineY, adjustAlpha(accentColor, 0.55f), adjustAlpha(secondaryColor, 0.38f), Shader.TileMode.CLAMP)
                canvas.drawPath(wavePath, barPaint)
                barPaint.shader = null
                barPaint.style = Paint.Style.STROKE
                barPaint.strokeWidth = 3f
                barPaint.color = Color.argb(210, 255, 255, 255)
                canvas.drawPath(wavePath, barPaint)
                barPaint.style = Paint.Style.FILL
            }
            VisualizerMode.DUAL_RIBBON -> {
                for (dir in listOf(-1f, 0.45f)) {
                    wavePath.reset()
                    for (i in 0 until barCount) {
                        val x = padH + usableW * (i.toFloat() / (barCount - 1))
                        val y = baselineY + dir * animatedBars[i] * maxUp * 0.85f
                        if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                    }
                    barPaint.style = Paint.Style.STROKE
                    barPaint.strokeWidth = 4f
                    barPaint.color = if (dir < 0) adjustAlpha(accentColor, 0.85f) else adjustAlpha(secondaryColor, 0.65f)
                    canvas.drawPath(wavePath, barPaint)
                    barPaint.style = Paint.Style.FILL
                }
            }
            VisualizerMode.PULSE_DOTS -> {
                val step = usableW / barCount
                for (i in 0 until barCount) {
                    val x = padH + i * step + step * 0.5f
                    val y = baselineY - animatedBars[i] * maxUp * 0.8f
                    val played = x <= thumbX
                    barPaint.color = if (played) accentColor else Color.argb(120, 255, 255, 255)
                    canvas.drawCircle(x, y, 3.2f + animatedBars[i] * 3.8f, barPaint)
                }
            }
        }

        // Crisp progress track line (Photo 1 style!)
        linePaint.strokeWidth = 3.2f * resources.displayMetrics.density * 0.65f
        linePaint.color = Color.argb(115, 255, 255, 255)
        canvas.drawLine(padH, baselineY, padH + usableW, baselineY, linePaint)

        linePaint.strokeWidth = 4.0f * resources.displayMetrics.density * 0.68f
        linePaint.color = Color.WHITE
        canvas.drawLine(padH, baselineY, thumbX, baselineY, linePaint)

        // Glowing circular thumb
        val thumbR = (if (isDragging) 9.5f else 6.8f) * resources.displayMetrics.density
        thumbPaint.color = adjustAlpha(accentColor, 0.42f)
        canvas.drawCircle(thumbX, baselineY, thumbR * 1.9f, thumbPaint)
        thumbPaint.color = Color.WHITE
        canvas.drawCircle(thumbX, baselineY, thumbR, thumbPaint)

        if (isPlaying && PlayerPreferences.animationsEnabled) {
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val padH = 14f * resources.displayMetrics.density
        val usableW = (width - padH * 2f).coerceAtLeast(1f)
        val frac = ((event.x - padH) / usableW).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isDragging = true
                progress = frac
                if (PlayerPreferences.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onSeekListener?.invoke(frac, false)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                progress = frac
                onSeekListener?.invoke(frac, false)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                progress = frac
                onSeekListener?.invoke(frac, true)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun blendColor(a: Int, b: Int, t: Float): Int {
        val inv = 1f - t
        return Color.rgb(
            (Color.red(a) * inv + Color.red(b) * t).toInt(),
            (Color.green(a) * inv + Color.green(b) * t).toInt(),
            (Color.blue(a) * inv + Color.blue(b) * t).toInt()
        )
    }

    private fun adjustAlpha(color: Int, factor: Float): Int =
        Color.argb((Color.alpha(color) * factor).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
