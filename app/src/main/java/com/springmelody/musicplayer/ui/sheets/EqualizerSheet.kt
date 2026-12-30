package com.springmelody.musicplayer.ui.sheets

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.springmelody.musicplayer.audio.PlayerController
import com.springmelody.musicplayer.data.EqPresets
import com.springmelody.musicplayer.data.PlayerPreferences
import java.util.Locale

object EqualizerSheet {

    fun show(context: Context, onChanged: () -> Unit) {
        val status = PlayerController.service?.audioEffects?.getEngineStatus() ?: "10-Band HD DSP Engine"
        val (dialog, body) = GlassSheetFactory.create(context, "HD Studio Equalizer", status)

        fun rebuild() {
            body.removeAllViews()

            // Master switch + Anti-clip Clarity Limiter
            val masterCard = GlassSheetFactory.glassCard(context)
            masterCard.addView(
                GlassSheetFactory.switchRow(
                    context, "Enable HD Sound Engine", "10-Band EQ, Bass Boost & 3D Surround",
                    PlayerPreferences.eqEnabled
                ) {
                    PlayerPreferences.eqEnabled = it
                    PlayerController.refreshFavoritesAndEffects()
                    onChanged()
                }
            )
            masterCard.addView(
                GlassSheetFactory.switchRow(
                    context, "Crystal Clarity Soft-Limiter", "Prevents clipping & distortion for pure sound",
                    PlayerPreferences.crystalLimiterEnabled
                ) {
                    PlayerPreferences.crystalLimiterEnabled = it
                    PlayerController.refreshFavoritesAndEffects()
                    onChanged()
                }
            )
            body.addView(masterCard)

            // Audiophile Presets
            body.addView(GlassSheetFactory.sectionLabel(context, "Audiophile Presets"))
            val activePreset = PlayerPreferences.eqPresetId
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    EqPresets.ALL.map { it.name to (it.id == activePreset) }
                ) { idx ->
                    val p = EqPresets.ALL[idx]
                    PlayerPreferences.eqPresetId = p.id
                    PlayerPreferences.setEqBandsDb(p.bandsDb)
                    PlayerPreferences.bassBoost = p.bassBoost
                    PlayerPreferences.virtualizer = p.virtualizer
                    PlayerPreferences.loudnessGain = p.loudness
                    PlayerPreferences.eqEnabled = true
                    PlayerController.refreshFavoritesAndEffects()
                    onChanged()
                    rebuild()
                }
            )

            // 10-Band Frequency EQ Sliders
            body.addView(GlassSheetFactory.sectionLabel(context, "10-Band Precision EQ (-12 dB to +12 dB)"))
            val bandsCard = GlassSheetFactory.glassCard(context)
            val bands = PlayerPreferences.getEqBandsDb()
            EqPresets.FREQ_LABELS.forEachIndexed { idx, freq ->
                val raw = ((bands[idx] + 12f) * 10f).toInt().coerceIn(0, 240)
                bandsCard.addView(
                    GlassSheetFactory.sliderRow(
                        context, "$freq Hz", 240, raw,
                        { p ->
                            val db = (p - 120) / 10f
                            String.format(Locale.US, "%+.1f dB", db)
                        }
                    ) { p ->
                        val updated = PlayerPreferences.getEqBandsDb()
                        updated[idx] = (p - 120) / 10f
                        PlayerPreferences.setEqBandsDb(updated)
                        PlayerPreferences.eqPresetId = "custom"
                        PlayerController.refreshFavoritesAndEffects()
                        onChanged()
                    }
                )
            }
            body.addView(bandsCard)

            // Enhancement Controls
            body.addView(GlassSheetFactory.sectionLabel(context, "Spatial Audio & Power"))
            val fxCard = GlassSheetFactory.glassCard(context)
            fxCard.addView(
                GlassSheetFactory.sliderRow(context, "Deep Bass Boost", 1000, PlayerPreferences.bassBoost, { "${it / 10}%" }) {
                    PlayerPreferences.bassBoost = it
                    PlayerController.refreshFavoritesAndEffects()
                }
            )
            fxCard.addView(
                GlassSheetFactory.sliderRow(context, "3D Surround Soundstage", 1000, PlayerPreferences.virtualizer, { "${it / 10}%" }) {
                    PlayerPreferences.virtualizer = it
                    PlayerController.refreshFavoritesAndEffects()
                }
            )
            fxCard.addView(
                GlassSheetFactory.sliderRow(context, "Loudness / Pre-Amp Gain", 1000, PlayerPreferences.loudnessGain, { "+${String.format(Locale.US, "%.1f", it * 0.0115f)} dB" }) {
                    PlayerPreferences.loudnessGain = it
                    PlayerController.refreshFavoritesAndEffects()
                }
            )
            fxCard.addView(
                GlassSheetFactory.sliderRow(context, "Stereo Balance (L ↔ R)", 200, ((PlayerPreferences.stereoBalance + 1f) * 100f).toInt(), {
                    val v = it - 100
                    when { v < -5 -> "L ${-v}%"; v > 5 -> "R $v%"; else -> "Center" }
                }) {
                    PlayerPreferences.stereoBalance = (it - 100) / 100f
                    PlayerController.refreshFavoritesAndEffects()
                }
            )
            body.addView(fxCard)

            // Reverb Space Chips
            body.addView(GlassSheetFactory.sectionLabel(context, "Acoustic Space / Reverb"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    EqPresets.REVERB_NAMES.mapIndexed { idx, name -> name to (idx == PlayerPreferences.reverbPreset) }
                ) { idx ->
                    PlayerPreferences.reverbPreset = idx
                    PlayerController.refreshFavoritesAndEffects()
                    rebuild()
                }
            )

            // Speed & Pitch
            body.addView(GlassSheetFactory.sectionLabel(context, "Speed & Pitch"))
            val spCard = GlassSheetFactory.glassCard(context)
            spCard.addView(
                GlassSheetFactory.sliderRow(context, "Playback Speed", 150, ((PlayerPreferences.playbackSpeed - 0.5f) * 100f).toInt(), {
                    String.format(Locale.US, "%.2fx", 0.5f + it / 100f)
                }) {
                    PlayerPreferences.playbackSpeed = 0.5f + it / 100f
                    PlayerController.applyPlaybackParams()
                }
            )
            spCard.addView(
                GlassSheetFactory.sliderRow(context, "Audio Pitch", 150, ((PlayerPreferences.playbackPitch - 0.5f) * 100f).toInt(), {
                    String.format(Locale.US, "%.2fx", 0.5f + it / 100f)
                }) {
                    PlayerPreferences.playbackPitch = 0.5f + it / 100f
                    PlayerController.applyPlaybackParams()
                }
            )
            body.addView(spCard)

            body.addView(GlassSheetFactory.actionButton(context, "Reset to Hi-Res Crystal Default", primary = true) {
                val def = EqPresets.ALL.first()
                PlayerPreferences.eqPresetId = def.id
                PlayerPreferences.setEqBandsDb(def.bandsDb)
                PlayerPreferences.bassBoost = def.bassBoost
                PlayerPreferences.virtualizer = def.virtualizer
                PlayerPreferences.loudnessGain = def.loudness
                PlayerPreferences.reverbPreset = 0
                PlayerPreferences.stereoBalance = 0f
                PlayerPreferences.playbackSpeed = 1f
                PlayerPreferences.playbackPitch = 1f
                PlayerPreferences.crystalLimiterEnabled = true
                PlayerController.refreshFavoritesAndEffects()
                PlayerController.applyPlaybackParams()
                onChanged()
                rebuild()
            })

            body.addView(TextView(context).apply {
                text = "Tip: Hi-Res Crystal + Soft Limiter keeps vocals sparkling & bass tight without harsh distortion on headphones or speakers."
                setTextColor(Color.argb(170, 225, 238, 248))
                textSize = 11.5f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GlassSheetFactory.dp(context, 10)
                }
            })
        }

        rebuild()
        dialog.show()
    }
}
