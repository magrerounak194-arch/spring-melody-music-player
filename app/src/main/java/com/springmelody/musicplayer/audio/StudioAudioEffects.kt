package com.springmelody.musicplayer.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.os.Build
import com.springmelody.musicplayer.data.PlayerPreferences
import kotlin.math.hypot

/**
 * Audiophile DSP chain attached to ExoPlayer's audio session ID:
 * - API 28+: 10-band DynamicsProcessing HD Equalizer + Transparent Soft-Knee Limiter (anti-clipping!)
 * - API 24-27: Hardware 5-band Equalizer fallback
 * - BassBoost + Virtualizer (3D stereo soundstage) + LoudnessEnhancer + PresetReverb
 * - Optional real-time FFT Visualizer capture for live waveform & glow pulsing
 */
class StudioAudioEffects {

    private var currentSessionId: Int = 0
    private var dynamics: DynamicsProcessing? = null
    private var legacyEq: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var reverb: PresetReverb? = null
    private var visualizer: Visualizer? = null

    @Volatile
    var liveEnergy: Float = 0f
        private set

    @Volatile
    var liveSpectrum: FloatArray = FloatArray(32) { 0.2f }
        private set

    var hasLiveVisualizer: Boolean = false
        private set

    private val centerFreqsHz = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    fun getEngineStatus(): String {
        val eqType = if (dynamics != null) "10-Band HD DynamicsProcessing + Soft Limiter"
        else if (legacyEq != null) "Hardware ${legacyEq?.numberOfBands ?: 5}-Band EQ"
        else "Direct Hi-Res Output"
        val extras = buildList {
            if (PlayerPreferences.eqEnabled) add("EQ On")
            if (PlayerPreferences.bassBoost > 0) add("Bass ${(PlayerPreferences.bassBoost / 10)}%")
            if (PlayerPreferences.virtualizer > 0) add("3D ${(PlayerPreferences.virtualizer / 10)}%")
            if (PlayerPreferences.crystalLimiterEnabled) add("Anti-Clip Limiter")
        }
        return "$eqType • ${extras.joinToString(", ").ifEmpty { "Pure Bit-Clean" }}"
    }

    fun attachToSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == currentSessionId) {
            applySettings()
            return
        }
        release()
        currentSessionId = sessionId

        // 1. 10-Band HD EQ + Transparent Limiter on API 28+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, // stereo
                    true, 10, // preEq enabled, 10 bands
                    false, 0, // mbc off for pure transparent dynamics
                    false, 0, // postEq off
                    true      // limiter on (anti-clipping!)
                ).build()
                dynamics = DynamicsProcessing(0, sessionId, cfg).apply {
                    enabled = true
                }
            }
        }
        if (dynamics == null) {
            runCatching {
                legacyEq = Equalizer(0, sessionId).apply { enabled = true }
            }
        }

        runCatching { bassBoost = BassBoost(0, sessionId) }
        runCatching { virtualizer = Virtualizer(0, sessionId) }
        runCatching { loudness = LoudnessEnhancer(sessionId) }
        runCatching { reverb = PresetReverb(0, sessionId) }

        applySettings()
        attachVisualizer(sessionId)
    }

    fun attachVisualizer(sessionId: Int = currentSessionId) {
        if (sessionId <= 0) return
        runCatching { visualizer?.release() }
        visualizer = null
        hasLiveVisualizer = false
        runCatching {
            val range = Visualizer.getCaptureSizeRange()
            val captureSize = (128).coerceIn(range[0], range[1])
            visualizer = Visualizer(sessionId).apply {
                this.captureSize = captureSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                            if (fft == null || fft.size < 8) return
                            val bins = liveSpectrum.size
                            var energySum = 0f
                            val step = ((fft.size / 2) - 1) / bins
                            val sens = PlayerPreferences.visualizerSensitivity / 100f
                            for (i in 0 until bins) {
                                val idx = (1 + i * step.coerceAtLeast(1)) * 2
                                if (idx + 1 < fft.size) {
                                    val re = fft[idx].toFloat()
                                    val im = fft[idx + 1].toFloat()
                                    val mag = (hypot(re, im) / 96f * sens).coerceIn(0f, 1f)
                                    // Smooth attack/release
                                    val prev = liveSpectrum[i]
                                    liveSpectrum[i] = if (mag > prev) prev * 0.35f + mag * 0.65f else prev * 0.78f + mag * 0.22f
                                    energySum += liveSpectrum[i]
                                }
                            }
                            liveEnergy = (energySum / bins).coerceIn(0f, 1f)
                        }
                    },
                    (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(8000),
                    false,
                    true
                )
                enabled = true
            }
            hasLiveVisualizer = true
        }
    }

    fun applySettings() {
        val eqOn = PlayerPreferences.eqEnabled
        val bands = PlayerPreferences.getEqBandsDb()

        // Pre-gain safety headroom prevents clipping when boosting EQ bands
        val maxBoost = bands.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        val safetyAtten = if (PlayerPreferences.crystalLimiterEnabled) -(maxBoost * 0.45f) else 0f

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics?.let { dp ->
                runCatching {
                    dp.enabled = eqOn || PlayerPreferences.crystalLimiterEnabled
                    val preEq = DynamicsProcessing.Eq(true, true, 10)
                    for (i in 0 until 10) {
                        val cutoff = if (i < 9) (centerFreqsHz[i] + centerFreqsHz[i + 1]) * 0.5f else 20000f
                        val gainDb = if (eqOn) (bands[i].coerceIn(-12f, 12f) + safetyAtten) else 0f
                        preEq.setBand(i, DynamicsProcessing.EqBand(eqOn, cutoff, gainDb))
                    }
                    dp.setPreEqAllChannelsTo(preEq)

                    val limiter = DynamicsProcessing.Limiter(
                        true,
                        PlayerPreferences.crystalLimiterEnabled,
                        0,      // linkGroup
                        2.0f,   // attackTime ms
                        65.0f,  // releaseTime ms
                        6.0f,   // soft ratio
                        -0.8f,  // threshold dB (ultra clean headroom!)
                        0.0f    // postGain dB
                    )
                    dp.setLimiterAllChannelsTo(limiter)
                }
            }
        }

        legacyEq?.let { eq ->
            runCatching {
                eq.enabled = eqOn
                val num = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minL = range[0].toInt()
                val maxL = range[1].toInt()
                for (b in 0 until num) {
                    val mappedIdx = ((b.toFloat() / (num - 1).coerceAtLeast(1)) * 9).toInt().coerceIn(0, 9)
                    val targetMb = (bands[mappedIdx] * 100f).toInt().coerceIn(minL, maxL)
                    eq.setBandLevel(b.toShort(), targetMb.toShort())
                }
            }
        }

        bassBoost?.let { bb ->
            runCatching {
                val strength = if (eqOn) PlayerPreferences.bassBoost.coerceIn(0, 1000) else 0
                bb.enabled = strength > 0
                if (bb.strengthSupported) bb.setStrength(strength.toShort())
            }
        }

        virtualizer?.let { vz ->
            runCatching {
                val strength = if (eqOn) PlayerPreferences.virtualizer.coerceIn(0, 1000) else 0
                vz.enabled = strength > 0
                if (vz.strengthSupported) vz.setStrength(strength.toShort())
            }
        }

        loudness?.let { ln ->
            runCatching {
                val gainMb = if (eqOn) (PlayerPreferences.loudnessGain * 1.15f).toInt().coerceIn(0, 1200) else 0
                ln.enabled = gainMb > 0
                ln.setTargetGain(gainMb)
            }
        }

        reverb?.let { rv ->
            runCatching {
                val preset = when (PlayerPreferences.reverbPreset) {
                    1 -> PresetReverb.PRESET_SMALLROOM
                    2 -> PresetReverb.PRESET_MEDIUMROOM
                    3 -> PresetReverb.PRESET_LARGEHALL
                    4 -> PresetReverb.PRESET_PLATE
                    5 -> PresetReverb.PRESET_LARGEROOM
                    else -> PresetReverb.PRESET_NONE
                }
                rv.enabled = eqOn && preset != PresetReverb.PRESET_NONE
                rv.preset = preset
            }
        }
    }

    fun release() {
        runCatching { visualizer?.release() }
        runCatching { dynamics?.release() }
        runCatching { legacyEq?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        runCatching { reverb?.release() }
        visualizer = null
        dynamics = null
        legacyEq = null
        bassBoost = null
        virtualizer = null
        loudness = null
        reverb = null
        hasLiveVisualizer = false
        currentSessionId = 0
    }
}
