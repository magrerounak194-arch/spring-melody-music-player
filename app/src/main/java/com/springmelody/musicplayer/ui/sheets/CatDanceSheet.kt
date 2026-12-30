package com.springmelody.musicplayer.ui.sheets

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.springmelody.musicplayer.data.CatDanceMode
import com.springmelody.musicplayer.data.CatDanceStyle
import com.springmelody.musicplayer.data.PlayerPreferences

object CatDanceSheet {

    fun show(context: Context, onChanged: () -> Unit) {
        val (dialog, body) = GlassSheetFactory.create(
            context,
            "🐱 Dancing Cat Companion",
            "Dances continuously until the entire song ends!"
        )

        fun rebuild() {
            body.removeAllViews()

            // Display Mode
            body.addView(GlassSheetFactory.sectionLabel(context, "Where Should the Cat Dance?"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    CatDanceMode.values().map { it.label to (it == PlayerPreferences.catDanceMode) }
                ) { idx ->
                    PlayerPreferences.catDanceMode = CatDanceMode.values()[idx]
                    onChanged()
                    rebuild()
                }
            )

            // Dance Style
            body.addView(GlassSheetFactory.sectionLabel(context, "Dance Style / Choreography"))
            body.addView(
                GlassSheetFactory.chipRow(
                    context,
                    CatDanceStyle.values().map { it.label to (it == PlayerPreferences.catDanceStyle) }
                ) { idx ->
                    PlayerPreferences.catDanceStyle = CatDanceStyle.values()[idx]
                    onChanged()
                    rebuild()
                }
            )
            val activeStyle = PlayerPreferences.catDanceStyle
            body.addView(TextView(context).apply {
                text = activeStyle.desc
                setTextColor(Color.argb(190, 230, 242, 250))
                textSize = 12f
                setPadding(GlassSheetFactory.dp(context, 4), 0, 0, GlassSheetFactory.dp(context, 10))
            })

            // Size & Effects
            body.addView(GlassSheetFactory.sectionLabel(context, "Size & Live Effects"))
            val card = GlassSheetFactory.glassCard(context)
            card.addView(
                GlassSheetFactory.sliderRow(
                    context, "Cat Character Size", 100, PlayerPreferences.catSizePercent - 60, { "${it + 60}%" }
                ) {
                    PlayerPreferences.catSizePercent = it + 60
                    onChanged()
                }
            )
            card.addView(
                GlassSheetFactory.switchRow(
                    context, "Floating Music Notes (♪ ♫ ✦)", "Burst colorful notes around the cat while playing",
                    PlayerPreferences.catShowNotes
                ) {
                    PlayerPreferences.catShowNotes = it
                    onChanged()
                }
            )
            card.addView(
                GlassSheetFactory.switchRow(
                    context, "Glowing Beat Halo & Shadow", "Soft neon ring & floor shadow pulse on bass hits",
                    PlayerPreferences.catShowGlowRing
                ) {
                    PlayerPreferences.catShowGlowRing = it
                    onChanged()
                }
            )
            body.addView(card)

            // Action Buttons
            body.addView(GlassSheetFactory.actionButton(context, "Open Full Dancing Cat Stage", primary = true) {
                PlayerPreferences.catDanceMode = CatDanceMode.STAGE
                onChanged()
                dialog.dismiss()
            })
            body.addView(GlassSheetFactory.actionButton(context, "Reset Floating Cat Position") {
                PlayerPreferences.catPosXFraction = 0.78f
                PlayerPreferences.catPosYFraction = 0.50f
                if (PlayerPreferences.catDanceMode == CatDanceMode.OFF) {
                    PlayerPreferences.catDanceMode = CatDanceMode.FLOATING
                }
                onChanged()
            })

            body.addView(TextView(context).apply {
                text = "Tip: Drag the floating cat anywhere on screen! Tap the cat to switch dance styles, or long-press to open these options."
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
