package com.springmelody.musicplayer.ui.sheets

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.springmelody.musicplayer.audio.PlayerController
import com.springmelody.musicplayer.data.MusicRepository
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.Playlist
import com.springmelody.musicplayer.data.Song
import com.springmelody.musicplayer.ui.views.BitmapLoader
import java.util.UUID

object LyricsSheet {
    fun show(context: Context, song: Song) {
        val (dialog, body) = GlassSheetFactory.create(context, "Synced Lyrics", "${song.title} • ${song.artist}")
        fun rebuild() {
            body.removeAllViews()
            val lines = MusicRepository.loadLyrics(context, song)
            val pos = PlayerController.state.value.positionMs
            val activeIdx = lines.indexOfLast { it.timeMs <= pos }.coerceAtLeast(0)

            val card = GlassSheetFactory.glassCard(context)
            lines.forEachIndexed { idx, line ->
                val isCur = idx == activeIdx
                card.addView(TextView(context).apply {
                    text = line.text
                    textSize = if (isCur) 17.5f else 14.5f
                    typeface = if (isCur) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (isCur) GlassSheetFactory.accent() else Color.argb(185, 240, 246, 252))
                    gravity = Gravity.CENTER
                    setPadding(GlassSheetFactory.dp(context, 8), GlassSheetFactory.dp(context, 9), GlassSheetFactory.dp(context, 8), GlassSheetFactory.dp(context, 9))
                    setOnClickListener {
                        PlayerController.service?.seekTo(line.timeMs)
                        rebuild()
                    }
                })
            }
            body.addView(card)
            body.addView(GlassSheetFactory.actionButton(context, "Edit / Paste Custom .LRC Lyrics", primary = true) {
                val input = EditText(context).apply {
                    setText(PlayerPreferences.getCustomLyrics(song.id) ?: lines.joinToString("\n") { "[${MusicRepository.formatMs(it.timeMs)}.00]${it.text}" })
                    minLines = 7
                    setPadding(32, 24, 32, 24)
                }
                AlertDialog.Builder(context)
                    .setTitle("Edit Lyrics (${song.title})")
                    .setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        PlayerPreferences.saveCustomLyrics(song.id, input.text.toString())
                        rebuild()
                    }
                    .setNeutralButton("Clear Custom") { _, _ ->
                        PlayerPreferences.saveCustomLyrics(song.id, null)
                        rebuild()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            })
        }
        rebuild()
        dialog.show()
    }
}

object SleepTimerSheet {
    fun show(context: Context) {
        val svc = PlayerController.service ?: return
        val (dialog, body) = GlassSheetFactory.create(context, "Sleep Timer", "Auto-pause playback gently when timer ends")
        val snap = PlayerController.state.value
        if (snap.sleepRemainingSec > 0L) {
            body.addView(GlassSheetFactory.glassCard(context).apply {
                addView(TextView(context).apply {
                    text = "Active: ${snap.sleepRemainingSec / 60}m ${snap.sleepRemainingSec % 60}s remaining"
                    setTextColor(GlassSheetFactory.accent())
                    textSize = 15f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            })
        } else if (snap.sleepEndOfTrack) {
            body.addView(GlassSheetFactory.glassCard(context).apply {
                addView(TextView(context).apply {
                    text = "Active: Will pause at the end of current song"
                    setTextColor(GlassSheetFactory.accent())
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            })
        }

        val presets = listOf(5, 10, 15, 30, 45, 60, 90)
        body.addView(GlassSheetFactory.sectionLabel(context, "Quick Presets"))
        body.addView(GlassSheetFactory.chipRow(context, presets.map { "$it min" to false }) { idx ->
            svc.setSleepTimerMinutes(presets[idx])
            Toast.makeText(context, "Sleep timer set for ${presets[idx]} minutes", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        })

        val card = GlassSheetFactory.glassCard(context)
        card.addView(GlassSheetFactory.switchRow(context, "Smooth 30s Fade-Out", "Gradually lowers volume before pausing", PlayerPreferences.sleepFadeOut) {
            PlayerPreferences.sleepFadeOut = it
        })
        body.addView(card)

        body.addView(GlassSheetFactory.actionButton(context, "Stop at End of Current Song", primary = true) {
            svc.setSleepEndOfTrack(true)
            Toast.makeText(context, "Will pause when this song finishes", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        })
        if (snap.sleepRemainingSec > 0L || snap.sleepEndOfTrack) {
            body.addView(GlassSheetFactory.actionButton(context, "Cancel Active Timer") {
                svc.setSleepTimerMinutes(0)
                Toast.makeText(context, "Sleep timer cancelled", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            })
        }
        dialog.show()
    }
}

object QueueSheet {
    fun show(context: Context) {
        val svc = PlayerController.service ?: return
        val (dialog, body) = GlassSheetFactory.create(context, "Up Next Queue", "${svc.getQueue().size} songs queued")
        fun rebuild() {
            body.removeAllViews()
            val q = svc.getQueue()
            val curIdx = PlayerController.state.value.currentIndex
            q.forEachIndexed { idx, song ->
                val isCur = idx == curIdx
                val row = GlassSheetFactory.glassCard(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setOnClickListener {
                        svc.playSongAtIndex(idx, autoPlay = true)
                        rebuild()
                    }
                }
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(context).apply {
                    text = (if (isCur) "▶ " else "") + song.title
                    setTextColor(if (isCur) GlassSheetFactory.accent() else Color.WHITE)
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    isSingleLine = true
                })
                col.addView(TextView(context).apply {
                    text = "${song.artist} • ${MusicRepository.formatMs(song.durationMs)}"
                    setTextColor(Color.argb(180, 230, 240, 248))
                    textSize = 11.8f
                    isSingleLine = true
                })
                row.addView(col)

                if (idx > 0) row.addView(TextView(context).apply {
                    text = "↑"
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    setPadding(GlassSheetFactory.dp(context, 8), 0, GlassSheetFactory.dp(context, 8), 0)
                    setOnClickListener { svc.moveQueueItem(idx, idx - 1); rebuild() }
                })
                if (idx < q.lastIndex) row.addView(TextView(context).apply {
                    text = "↓"
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    setPadding(GlassSheetFactory.dp(context, 8), 0, GlassSheetFactory.dp(context, 8), 0)
                    setOnClickListener { svc.moveQueueItem(idx, idx + 1); rebuild() }
                })
                if (q.size > 1) row.addView(TextView(context).apply {
                    text = "✕"
                    setTextColor(Color.argb(200, 255, 160, 175))
                    textSize = 14f
                    setPadding(GlassSheetFactory.dp(context, 8), 0, GlassSheetFactory.dp(context, 4), 0)
                    setOnClickListener { svc.removeFromQueue(idx); rebuild() }
                })
                body.addView(row)
            }

            body.addView(GlassSheetFactory.actionButton(context, "Save Queue as Playlist", primary = true) {
                val input = EditText(context).apply { hint = "Playlist name"; setPadding(36, 24, 36, 24) }
                AlertDialog.Builder(context)
                    .setTitle("Save Queue as Playlist")
                    .setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        val name = input.text.toString().trim().ifEmpty { "Saved Queue" }
                        val pls = PlayerPreferences.getPlaylists()
                        pls.add(Playlist(UUID.randomUUID().toString(), name, svc.getQueue().map { it.id }.toMutableList()))
                        PlayerPreferences.savePlaylists(pls)
                        Toast.makeText(context, "Saved '$name'", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            })
            body.addView(GlassSheetFactory.actionButton(context, "Clear Queue (Keep Current Song)") {
                svc.clearQueueKeepCurrent()
                rebuild()
            })
        }
        rebuild()
        dialog.show()
    }
}

object VolumeSheet {
    fun show(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val (dialog, body) = GlassSheetFactory.create(context, "Volume & Output", "Fine-tune music loudness and stereo balance")
        val card = GlassSheetFactory.glassCard(context)
        card.addView(GlassSheetFactory.sliderRow(context, "Device Media Volume", maxVol, curVol, { "${(it * 100) / maxVol}%" }) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0)
        })
        card.addView(GlassSheetFactory.sliderRow(context, "Player Output Level", 100, (PlayerPreferences.appVolumeBoost * 100).toInt(), { "$it%" }) {
            PlayerPreferences.appVolumeBoost = it / 100f
            PlayerController.refreshFavoritesAndEffects()
        })
        card.addView(GlassSheetFactory.sliderRow(context, "Loudness Enhancer Boost", 1000, PlayerPreferences.loudnessGain, { "${it / 10}%" }) {
            PlayerPreferences.loudnessGain = it
            PlayerController.refreshFavoritesAndEffects()
        })
        card.addView(GlassSheetFactory.sliderRow(context, "Stereo Balance (L ↔ R)", 200, ((PlayerPreferences.stereoBalance + 1f) * 100f).toInt(), {
            val v = it - 100
            when { v < -5 -> "L ${-v}%"; v > 5 -> "R $v%"; else -> "Center" }
        }) {
            PlayerPreferences.stereoBalance = (it - 100) / 100f
            PlayerController.refreshFavoritesAndEffects()
        })
        body.addView(card)
        dialog.show()
    }
}

object TrackInfoSheet {
    fun show(context: Context, song: Song, onShare: () -> Unit) {
        val engine = PlayerController.service?.audioEffects?.getEngineStatus() ?: "HD Studio Engine"
        val specs = MusicRepository.readAudioSpecs(context, song, engine)
        val (dialog, body) = GlassSheetFactory.create(context, "Audio Specs & Info", song.title)
        val card = GlassSheetFactory.glassCard(context)
        val rows = listOf(
            "Title" to song.title,
            "Artist" to song.artist,
            "Album" to song.album,
            "Format / Codec" to specs.format,
            "Bitrate" to "${specs.bitrateKbps} kbps",
            "Sample Rate" to "${specs.sampleRateHz} Hz",
            "Channels" to specs.channels,
            "Duration" to specs.durationText,
            "File Size" to specs.sizeText,
            "Audio Engine" to specs.engineInfo,
            "Source" to specs.pathOrUri
        )
        rows.forEach { (k, v) ->
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, GlassSheetFactory.dp(context, 4), 0, GlassSheetFactory.dp(context, 4))
            }
            r.addView(TextView(context).apply {
                text = k
                setTextColor(Color.argb(175, 225, 236, 245))
                textSize = 12.5f
                layoutParams = LinearLayout.LayoutParams(GlassSheetFactory.dp(context, 108), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            r.addView(TextView(context).apply {
                text = v
                setTextColor(Color.WHITE)
                textSize = 12.8f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            card.addView(r)
        }
        body.addView(card)
        body.addView(GlassSheetFactory.actionButton(context, "Share Song", primary = true) {
            dialog.dismiss()
            onShare()
        })
        body.addView(GlassSheetFactory.actionButton(context, "Add to Playlist") {
            LibrarySheet.showAddToPlaylistDialog(context, song)
        })
        dialog.show()
    }
}

object SettingsSheet {
    fun show(
        context: Context,
        onOpenThemes: () -> Unit,
        onOpenEq: () -> Unit,
        onOpenCat: () -> Unit,
        onRescan: () -> Unit,
        onChanged: () -> Unit
    ) {
        val (dialog, body) = GlassSheetFactory.create(context, "All Settings", "Audio, playback, gestures, library & backup")

        body.addView(GlassSheetFactory.actionButton(context, "✦ Open Live Themes & Glass Studio", primary = true) {
            dialog.dismiss(); onOpenThemes()
        })
        body.addView(GlassSheetFactory.actionButton(context, "🐱 Dancing Cat Companion Options") {
            dialog.dismiss(); onOpenCat()
        })
        body.addView(GlassSheetFactory.actionButton(context, "🎛 Open 10-Band HD Equalizer & Effects") {
            dialog.dismiss(); onOpenEq()
        })

        // Audio & Transitions
        body.addView(GlassSheetFactory.sectionLabel(context, "Audio & Seamless Playback"))
        val audioCard = GlassSheetFactory.glassCard(context)
        audioCard.addView(GlassSheetFactory.switchRow(context, "Gapless Playback", "Continuous uninterrupted song transitions", PlayerPreferences.gaplessPlayback) {
            PlayerPreferences.gaplessPlayback = it
        })
        audioCard.addView(GlassSheetFactory.sliderRow(context, "Crossfade Duration", 12, PlayerPreferences.crossfadeSec, { if (it == 0) "Off" else "$it sec" }) {
            PlayerPreferences.crossfadeSec = it
        })
        audioCard.addView(GlassSheetFactory.switchRow(context, "Smart Volume Normalization", "Balanced clear level across songs", PlayerPreferences.normalizeAudio) {
            PlayerPreferences.normalizeAudio = it
        })
        audioCard.addView(GlassSheetFactory.switchRow(context, "Crystal Anti-Clip Limiter", "Keep sound clean at high volume/bass", PlayerPreferences.crystalLimiterEnabled) {
            PlayerPreferences.crystalLimiterEnabled = it
            PlayerController.refreshFavoritesAndEffects()
        })
        body.addView(audioCard)

        // Controls & Gestures
        body.addView(GlassSheetFactory.sectionLabel(context, "Controls & Gestures"))
        val ctrlCard = GlassSheetFactory.glassCard(context)
        ctrlCard.addView(GlassSheetFactory.switchRow(context, "Swipe to Change Song", "Swipe artwork or floating cards left/right", PlayerPreferences.swipeChangesSong) {
            PlayerPreferences.swipeChangesSong = it
        })
        ctrlCard.addView(GlassSheetFactory.switchRow(context, "Launch in 3D Floating Cards", "Start directly on Photo 2 floating cards stage", PlayerPreferences.startInCardsMode) {
            PlayerPreferences.startInCardsMode = it
        })
        ctrlCard.addView(GlassSheetFactory.switchRow(context, "Pause When Headset Unplugs", "Prevents sudden speaker blast", PlayerPreferences.pauseOnUnplug) {
            PlayerPreferences.pauseOnUnplug = it
        })
        ctrlCard.addView(GlassSheetFactory.switchRow(context, "Haptic Feedback", "Subtle tactile ticks on swipe & seek", PlayerPreferences.hapticFeedback) {
            PlayerPreferences.hapticFeedback = it
        })
        ctrlCard.addView(GlassSheetFactory.switchRow(context, "Keep Screen On While Playing", "Great for desktop glass visualizer mode", PlayerPreferences.keepScreenOn) {
            PlayerPreferences.keepScreenOn = it
            onChanged()
        })
        ctrlCard.addView(GlassSheetFactory.sliderRow(context, "Double-Tap Seek Step", 25, PlayerPreferences.doubleTapSeekSec - 5, { "${it + 5} sec" }) {
            PlayerPreferences.doubleTapSeekSec = it + 5
        })
        body.addView(ctrlCard)

        // Library & Cache
        body.addView(GlassSheetFactory.sectionLabel(context, "Library & Storage"))
        val libCard = GlassSheetFactory.glassCard(context)
        libCard.addView(GlassSheetFactory.switchRow(context, "Show Built-in Studio Songs", "Includes 6 HD stereo Spring Serenade tracks", PlayerPreferences.showBuiltInTracks) {
            PlayerPreferences.showBuiltInTracks = it
            onRescan()
        })
        libCard.addView(GlassSheetFactory.switchRow(context, "Auto-Load Synced Lyrics", "Loads matching .LRC lyrics automatically", PlayerPreferences.autoLoadLyrics) {
            PlayerPreferences.autoLoadLyrics = it
        })
        libCard.addView(GlassSheetFactory.sliderRow(context, "Ignore Short Audio Clips Under", 120, PlayerPreferences.minDurationSec, { "$it sec" }) {
            PlayerPreferences.minDurationSec = it
        })
        libCard.addView(GlassSheetFactory.actionButton(context, "Rescan Phone Music Library") {
            onRescan()
            Toast.makeText(context, "Library rescanned!", Toast.LENGTH_SHORT).show()
        })
        libCard.addView(GlassSheetFactory.actionButton(context, "Clear Artwork Image Cache") {
            BitmapLoader.clearCache()
            onChanged()
            Toast.makeText(context, "Artwork cache cleared", Toast.LENGTH_SHORT).show()
        })
        body.addView(libCard)

        // Backup & Export
        body.addView(GlassSheetFactory.sectionLabel(context, "Backup & Info"))
        body.addView(GlassSheetFactory.actionButton(context, "Copy Backup Settings & Playlists (JSON)") {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("SpringMelodyBackup", PlayerPreferences.exportBackupJson()))
            Toast.makeText(context, "Backup JSON copied to clipboard!", Toast.LENGTH_SHORT).show()
        })
        body.addView(GlassSheetFactory.actionButton(context, "Restore Backup From Clipboard") {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()
            if (txt != null && PlayerPreferences.importBackupJson(txt)) {
                PlayerController.refreshFavoritesAndEffects()
                onChanged()
                Toast.makeText(context, "Backup restored successfully!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "No valid backup JSON in clipboard", Toast.LENGTH_SHORT).show()
            }
        })
        body.addView(TextView(context).apply {
            text = "Spring Melody Glass Player v1.1.0\nMedia3 ExoPlayer • 10-Band DynamicsProcessing HD DSP\nEngine: ${PlayerController.service?.audioEffects?.getEngineStatus() ?: "Ready"}"
            setTextColor(Color.argb(170, 225, 238, 248))
            textSize = 11.5f
            gravity = Gravity.CENTER
            setPadding(0, GlassSheetFactory.dp(context, 14), 0, GlassSheetFactory.dp(context, 8))
        })

        dialog.show()
    }
}
