package com.springmelody.musicplayer.ui.sheets

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.setPadding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.materialswitch.MaterialSwitch
import com.springmelody.musicplayer.R
import com.springmelody.musicplayer.data.LiveTheme
import com.springmelody.musicplayer.data.PlayerPreferences

object GlassSheetFactory {

    fun accent(): Int =
        if (PlayerPreferences.useCustomAccent) PlayerPreferences.accentColor
        else LiveTheme.fromId(PlayerPreferences.liveThemeId).defaultAccent

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun create(
        context: Context,
        title: String,
        subtitle: String? = null,
        maxHeightFraction: Float = 0.86f
    ): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(context, R.style.GlassBottomSheetDialog)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val op = ((PlayerPreferences.glassOpacity * 0.55f) + 74f).coerceIn(72f, 95f)
            val bg = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb((op * 2.55f).toInt().coerceIn(195, 245), 26, 38, 46),
                    Color.argb(242, 16, 23, 28)
                )
            ).apply {
                val r = dp(context, 28).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke(dp(context, 1), Color.argb(95, 255, 255, 255))
            }
            background = bg
            setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 22))
        }

        // Grabber pill
        val handle = View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.argb(120, 255, 255, 255))
                cornerRadius = dp(context, 4).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(context, 42), dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 14)
            }
        }
        root.addView(handle)

        // Header row
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 12)
            }
        }
        val titlesCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titlesCol.addView(TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        if (!subtitle.isNullOrBlank()) {
            titlesCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.argb(190, 230, 240, 248))
                textSize = 12.5f
            })
        }
        headerRow.addView(titlesCol)

        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            background = pillBg(context, false)
            layoutParams = LinearLayout.LayoutParams(dp(context, 34), dp(context, 34))
            setOnClickListener { dialog.dismiss() }
        }
        headerRow.addView(closeBtn)
        root.addView(headerRow)

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(0, 0, 0, dp(context, 12))
        }
        scroll.addView(body)
        root.addView(scroll)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            sheet?.let {
                val maxH = (context.resources.displayMetrics.heightPixels * maxHeightFraction).toInt()
                it.layoutParams = it.layoutParams.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
                val beh = BottomSheetBehavior.from(it)
                beh.maxHeight = maxH
                beh.peekHeight = maxH
                beh.state = BottomSheetBehavior.STATE_EXPANDED
                beh.skipCollapsed = true
            }
        }
        return dialog to body
    }

    fun sectionLabel(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text.uppercase()
        setTextColor(accent())
        textSize = 11.5f
        letterSpacing = 0.08f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(context, 12)
            bottomMargin = dp(context, 6)
        }
    }

    fun glassCard(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.argb(40, 255, 255, 255))
            cornerRadius = dp(context, 18).toFloat()
            setStroke(dp(context, 1), Color.argb(56, 255, 255, 255))
        }
        setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(context, 10)
        }
    }

    fun pillBg(context: Context, active: Boolean, color: Int = accent()): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, 18).toFloat()
            if (active) {
                setColor(Color.argb(72, Color.red(color), Color.green(color), Color.blue(color)))
                setStroke(dp(context, 1), color)
            } else {
                setColor(Color.argb(38, 255, 255, 255))
                setStroke(dp(context, 1), Color.argb(55, 255, 255, 255))
            }
        }

    fun chipRow(
        context: Context,
        items: List<Pair<String, Boolean>>,
        onClick: (index: Int) -> Unit
    ): HorizontalScrollView {
        val hsv = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 8)
            }
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { idx, (label, active) ->
            val chip = TextView(context).apply {
                text = label
                textSize = 12.5f
                setTextColor(Color.WHITE)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = pillBg(context, active)
                setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(context, 8)
                }
                setOnClickListener { onClick(idx) }
            }
            row.addView(chip)
        }
        hsv.addView(row)
        return hsv
    }

    fun sliderRow(
        context: Context,
        label: String,
        max: Int,
        value: Int,
        formatter: (Int) -> String,
        onChanged: (Int) -> Unit
    ): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 4)
                bottomMargin = dp(context, 6)
            }
        }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 13.5f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val valTv = TextView(context).apply {
            text = formatter(value)
            setTextColor(accent())
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        top.addView(valTv)
        col.addView(top)

        val sb = SeekBar(context).apply {
            this.max = max
            progress = value.coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(accent())
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.argb(85, 255, 255, 255))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    valTv.text = formatter(p)
                    if (fromUser) onChanged(p)
                }
                override fun onStartTrackingTouch(s: SeekBar?) = Unit
                override fun onStopTrackingTouch(s: SeekBar?) = Unit
            })
        }
        col.addView(sb)
        return col
    }

    fun switchRow(
        context: Context,
        title: String,
        subtitle: String? = null,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        val txt = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 10)
            }
        }
        txt.addView(TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 13.8f
        })
        if (!subtitle.isNullOrBlank()) {
            txt.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.argb(175, 225, 236, 245))
                textSize = 11.8f
            })
        }
        val sw = MaterialSwitch(context).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }
        row.addView(txt)
        row.addView(sw)
        return row
    }

    fun actionButton(context: Context, label: String, primary: Boolean = false, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(if (primary) Color.parseColor("#0C161C") else Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = if (primary) {
                GradientDrawable().apply {
                    setColor(accent())
                    cornerRadius = dp(context, 18).toFloat()
                }
            } else pillBg(context, false)
            setPadding(dp(context, 16), dp(context, 11), dp(context, 16), dp(context, 11))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            }
            setOnClickListener { onClick() }
        }
}
