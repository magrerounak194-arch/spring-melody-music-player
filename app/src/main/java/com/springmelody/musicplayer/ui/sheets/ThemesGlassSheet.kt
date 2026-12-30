package com.springmelody.musicplayer.ui.sheets

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.springmelody.musicplayer.data.AccentColors
import com.springmelody.musicplayer.data.ArtShape
import com.springmelody.musicplayer.data.CardLayoutMode
import com.springmelody.musicplayer.data.HaloMode
import com.springmelody.musicplayer.data.LiveTheme
import com.springmelody.musicplayer.data.ParticleMode
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.VisualizerMode

object ThemesGlassSheet {

    fun show(
        context: Context,
        onPickCustomPhoto: () -> Unit,
        onVisualChanged: () -> Unit
    ) {
        val (dialog, body) = GlassSheetFactory.create(
            context,
            "Live Themes & Glass Studio",
            "Customize transparent glass, colors, cards & live effects"
        )

        fun rebuild() {
            body.removeAllViews()

            // Quick Dancing Cat Companion toggle card
            body.addView(GlassSheetFactory.actionButton(context, "🐱 Dancing Cat Companion (${PlayerPreferences.catDanceMode.label} • ${PlayerPreferences.catDanceStyle.label})") {
                dialog.dismiss()
                CatDanceSheet.show(context) { onVisualChanged() }
            })

            // Live Themes
            body.addView(GlassSheetFactory.sectionLabel(context, "Live Themes"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    LiveTheme.values().map { it.label to (it.id == PlayerPreferences.liveThemeId) }
                ) { idx ->
                    val t = LiveTheme.values()[idx]
                    PlayerPreferences.liveThemeId = t.id
                    PlayerPreferences.useCustomAccent = false
                    onVisualChanged()
                    rebuild()
                }
            )

            // Accent Colors
            body.addView(GlassSheetFactory.sectionLabel(context, "Accent Color Glow"))
            val colorScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
            val colorRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            AccentColors.PRESETS.forEach { (col, name) ->
                val active = PlayerPreferences.useCustomAccent && PlayerPreferences.accentColor == col
                val wrap = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(GlassSheetFactory.dp(context, 6), 0, GlassSheetFactory.dp(context, 6), 0)
                    setOnClickListener {
                        PlayerPreferences.accentColor = col
                        PlayerPreferences.useCustomAccent = true
                        onVisualChanged()
                        rebuild()
                    }
                }
                val dot = View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(col)
                        if (active) setStroke(GlassSheetFactory.dp(context, 3), Color.WHITE)
                    }
                    layoutParams = LinearLayout.LayoutParams(GlassSheetFactory.dp(context, 34), GlassSheetFactory.dp(context, 34))
                }
                wrap.addView(dot)
                wrap.addView(TextView(context).apply {
                    text = name.substringBefore(' ')
                    setTextColor(Color.argb(200, 255, 255, 255))
                    textSize = 10f
                    setPadding(0, GlassSheetFactory.dp(context, 3), 0, 0)
                })
                colorRow.addView(wrap)
            }
            colorScroll.addView(colorRow)
            body.addView(colorScroll)

            // Custom Photo Background
            body.addView(GlassSheetFactory.sectionLabel(context, "Background Photo & Blur"))
            val bgCard = GlassSheetFactory.glassCard(context)
            bgCard.addView(GlassSheetFactory.actionButton(context, "Choose Custom Gallery Photo", primary = true) {
                dialog.dismiss()
                onPickCustomPhoto()
            })
            if (PlayerPreferences.customBgUri != null) {
                bgCard.addView(GlassSheetFactory.actionButton(context, "Reset to Couple Spring Blossom Photo") {
                    PlayerPreferences.customBgUri = null
                    onVisualChanged()
                    rebuild()
                })
            }
            bgCard.addView(
                GlassSheetFactory.switchRow(context, "Blur Background (Now Playing)", "Dreamy frosted backdrop like Photo 1", PlayerPreferences.blurBackgroundInPlayer) {
                    PlayerPreferences.blurBackgroundInPlayer = it
                    onVisualChanged()
                }
            )
            bgCard.addView(
                GlassSheetFactory.switchRow(context, "Blur Background (Floating Cards)", "Off keeps photo sharp like Photo 2", PlayerPreferences.blurBackgroundInCards) {
                    PlayerPreferences.blurBackgroundInCards = it
                    onVisualChanged()
                }
            )
            body.addView(bgCard)

            // Transparent Glass Controls
            body.addView(GlassSheetFactory.sectionLabel(context, "Transparent Glass Physics"))
            val glassCard = GlassSheetFactory.glassCard(context)
            glassCard.addView(
                GlassSheetFactory.sliderRow(context, "Glass Frosted Opacity", 80, PlayerPreferences.glassOpacity - 10, { "${it + 10}%" }) {
                    PlayerPreferences.glassOpacity = it + 10
                    onVisualChanged()
                }
            )
            glassCard.addView(
                GlassSheetFactory.sliderRow(context, "Glass Border Glow", 100, PlayerPreferences.glassBorderGlow, { "$it%" }) {
                    PlayerPreferences.glassBorderGlow = it
                    onVisualChanged()
                }
            )
            glassCard.addView(
                GlassSheetFactory.sliderRow(context, "Card Corner Roundness", 28, PlayerPreferences.cardCornerRadiusDp - 12, { "${it + 12} dp" }) {
                    PlayerPreferences.cardCornerRadiusDp = it + 12
                    onVisualChanged()
                }
            )
            glassCard.addView(
                GlassSheetFactory.sliderRow(context, "Background Dim Contrast", 75, PlayerPreferences.backgroundDim, { "$it%" }) {
                    PlayerPreferences.backgroundDim = it
                    onVisualChanged()
                }
            )
            body.addView(glassCard)

            // Floating Cards Layout Style
            body.addView(GlassSheetFactory.sectionLabel(context, "Music Cards Animation Layout"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    CardLayoutMode.values().map { it.label to (it == PlayerPreferences.cardLayoutMode) }
                ) { idx ->
                    PlayerPreferences.cardLayoutMode = CardLayoutMode.values()[idx]
                    onVisualChanged()
                    rebuild()
                }
            )

            // Live Particle / Shader Effects
            body.addView(GlassSheetFactory.sectionLabel(context, "Live Background Animation"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    ParticleMode.values().map { it.label to (it == PlayerPreferences.particleMode) }
                ) { idx ->
                    PlayerPreferences.particleMode = ParticleMode.values()[idx]
                    onVisualChanged()
                    rebuild()
                }
            )

            // Waveform Visualizer Styles
            body.addView(GlassSheetFactory.sectionLabel(context, "Audio Waveform Visualizer"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    VisualizerMode.values().map { it.label to (it == PlayerPreferences.visualizerMode) }
                ) { idx ->
                    PlayerPreferences.visualizerMode = VisualizerMode.values()[idx]
                    onVisualChanged()
                    rebuild()
                }
            )

            // Play Button Halo + Artwork Shape
            body.addView(GlassSheetFactory.sectionLabel(context, "Play Button Halo Effect"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    HaloMode.values().map { it.label to (it == PlayerPreferences.haloMode) }
                ) { idx ->
                    PlayerPreferences.haloMode = HaloMode.values()[idx]
                    onVisualChanged()
                    rebuild()
                }
            )

            body.addView(GlassSheetFactory.sectionLabel(context, "Album Art Frame Shape"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    ArtShape.values().map { it.label to (it == PlayerPreferences.artShape) }
                ) { idx ->
                    PlayerPreferences.artShape = ArtShape.values()[idx]
                    onVisualChanged()
                    rebuild()
                }
            )

            // Motion sliders
            body.addView(GlassSheetFactory.sectionLabel(context, "Animation & Parallax Speed"))
            val animCard = GlassSheetFactory.glassCard(context)
            animCard.addView(GlassSheetFactory.switchRow(context, "Enable Full Live Animations", "Smooth 60/120fps glass & particle effects", PlayerPreferences.animationsEnabled) {
                PlayerPreferences.animationsEnabled = it
                onVisualChanged()
            })
            animCard.addView(GlassSheetFactory.switchRow(context, "Gyroscope 3D Card Parallax", "Floating cards tilt gently as you move phone", PlayerPreferences.gyroParallax) {
                PlayerPreferences.gyroParallax = it
                onVisualChanged()
            })
            animCard.addView(GlassSheetFactory.switchRow(context, "Album Art Beat Glow", "Artwork subtly breathes with music rhythm", PlayerPreferences.showAlbumArtGlow) {
                PlayerPreferences.showAlbumArtGlow = it
                onVisualChanged()
            })
            animCard.addView(GlassSheetFactory.sliderRow(context, "Animation Speed", 180, PlayerPreferences.motionSpeed - 20, { "${it + 20}%" }) {
                PlayerPreferences.motionSpeed = it + 20
                onVisualChanged()
            })
            animCard.addView(GlassSheetFactory.sliderRow(context, "Particle Density", 140, PlayerPreferences.particleIntensity - 10, { "${it + 10}%" }) {
                PlayerPreferences.particleIntensity = it + 10
                onVisualChanged()
            })
            animCard.addView(GlassSheetFactory.sliderRow(context, "Visualizer Sensitivity", 170, PlayerPreferences.visualizerSensitivity - 30, { "${it + 30}%" }) {
                PlayerPreferences.visualizerSensitivity = it + 30
                onVisualChanged()
            })
            body.addView(animCard)
        }

        rebuild()
        dialog.show()
    }
}
