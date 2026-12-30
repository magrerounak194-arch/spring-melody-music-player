package com.springmelody.musicplayer.audio

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat as MediaNotifCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.springmelody.musicplayer.R
import com.springmelody.musicplayer.SpringMelodyApp
import com.springmelody.musicplayer.data.MusicRepository
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.RepeatMode
import com.springmelody.musicplayer.data.Song
import com.springmelody.musicplayer.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class PlaybackSnapshot(
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = 0,
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val isFavorite: Boolean = false,
    val sleepRemainingSec: Long = 0L,
    val sleepEndOfTrack: Boolean = false,
    val audioSessionId: Int = 0,
    val audioEngineStatus: String = "HD Studio Audio Ready",
    val liveEnergy: Float = 0f
)

object PlayerController {
    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    var service: MusicPlaybackService? = null
        internal set

    internal fun push(snapshot: PlaybackSnapshot) {
        _state.value = snapshot
    }

    fun getLiveSpectrum(): FloatArray = service?.audioEffects?.liveSpectrum ?: FloatArray(32) { 0f }
    fun hasLiveVisualizer(): Boolean = service?.audioEffects?.hasLiveVisualizer == true

    fun refreshFavoritesAndEffects() {
        service?.applyAudioEffects()
        service?.emitSnapshot()
    }

    fun applyPlaybackParams() {
        service?.applyPlaybackParams()
    }
}

class MusicPlaybackService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): MusicPlaybackService = this@MusicPlaybackService
    }

    private val binder = LocalBinder()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var player: ExoPlayer
    private var crossfadePlayer: ExoPlayer? = null
    val audioEffects = StudioAudioEffects()
    private lateinit var mediaSession: MediaSessionCompat
    private var wakeLock: PowerManager.WakeLock? = null

    private var allSongs: List<Song> = emptyList()
    private var queue: MutableList<Song> = mutableListOf()
    private var originalQueue: MutableList<Song> = mutableListOf()
    private var currentIndex: Int = 0

    private var sleepEndTimeMs: Long = 0L
    private var sleepEndOfTrack: Boolean = false
    private var isCrossfading: Boolean = false
    private var fadeVolume: Float = 1.0f

    private var cachedArtSongId: String? = null
    private var cachedArtBitmap: Bitmap? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                if (PlayerPreferences.pauseOnUnplug && player.isPlaying) {
                    pause()
                }
            }
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            handleSleepTimerTick()
            handleCrossfadeCheck()
            if (player.isPlaying) {
                PlayerPreferences.lastPositionMs = player.currentPosition
            }
            emitSnapshot()
            mainHandler.postDelayed(this, 220L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        PlayerController.service = this

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SpringMelody::PlaybackLock").apply {
            setReferenceCounted(false)
        }

        player = buildExoPlayer()
        setupMediaSession()

        registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))

        // Load initial library
        allSongs = MusicRepository.scanAllSongs(this)
        if (allSongs.isNotEmpty()) {
            originalQueue = allSongs.toMutableList()
            queue = allSongs.toMutableList()
            val lastId = PlayerPreferences.lastSongId
            currentIndex = queue.indexOfFirst { it.id == lastId }.takeIf { it >= 0 } ?: 0
            prepareCurrent(autoPlay = false, seekMs = PlayerPreferences.lastPositionMs)
        }

        mainHandler.post(tickRunnable)
    }

    private fun buildExoPlayer(): ExoPlayer {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_000, 2_000)
            .build()
        return ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, true) // Automatic clean audio focus & ducking!
            .setLoadControl(loadControl)
            .setHandleAudioBecomingNoisy(false)
            .build().apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            attachEffectsSafe()
                        } else if (playbackState == Player.STATE_ENDED) {
                            handleTrackEnded()
                        }
                        emitSnapshot()
                        updateNotificationAndSession()
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            wakeLock?.acquire(10 * 60 * 1000L)
                            attachEffectsSafe()
                        } else {
                            if (wakeLock?.isHeld == true) wakeLock?.release()
                        }
                        emitSnapshot()
                        updateNotificationAndSession()
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        if (audioSessionId > 0) {
                            audioEffects.attachToSession(audioSessionId)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        // Gracefully skip unreadable file instead of stopping forever
                        if (queue.size > 1) {
                            next(autoSkip = true)
                        }
                    }
                })
            }
    }

    private fun attachEffectsSafe() {
        val sid = player.audioSessionId
        if (sid > 0) audioEffects.attachToSession(sid)
    }

    private fun setupMediaSession() {
        mediaSession = MediaSessionCompat(this, "SpringMelodySession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = play()
                override fun onPause() = pause()
                override fun onSkipToNext() = next(false)
                override fun onSkipToPrevious() = previous()
                override fun onSeekTo(pos: Long) = seekTo(pos)
                override fun onStop() = pause()
                override fun onCustomAction(action: String?, extras: android.os.Bundle?) {
                    if (action == ACTION_FAV) toggleFavoriteCurrent()
                }
            })
            isActive = true
        }
    }

    fun refreshLibrary(keepCurrent: Boolean = true): List<Song> {
        val currentId = getCurrentSong()?.id
        val scanned = MusicRepository.scanAllSongs(this)
        allSongs = scanned
        if (scanned.isNotEmpty()) {
            if (!keepCurrent || queue.isEmpty()) {
                originalQueue = scanned.toMutableList()
                queue = scanned.toMutableList()
                if (PlayerPreferences.shuffleEnabled) shuffleKeepingCurrent()
                currentIndex = 0
                prepareCurrent(autoPlay = false)
            } else {
                val merged = scanned.toMutableList()
                originalQueue = merged
                queue = if (PlayerPreferences.shuffleEnabled) {
                    val cur = merged.firstOrNull { it.id == currentId }
                    val rest = merged.filter { it.id != currentId }.shuffled()
                    (listOfNotNull(cur) + rest).toMutableList()
                } else {
                    merged.toMutableList()
                }
                currentIndex = queue.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
            }
        }
        emitSnapshot()
        return allSongs
    }

    fun getAllSongs(): List<Song> = allSongs
    fun getQueue(): List<Song> = queue.toList()
    fun getCurrentSong(): Song? = queue.getOrNull(currentIndex)

    fun playFromList(songs: List<Song>, startIndex: Int, autoPlay: Boolean = true) {
        if (songs.isEmpty()) return
        originalQueue = songs.toMutableList()
        val chosen = songs.getOrElse(startIndex) { songs.first() }
        queue = if (PlayerPreferences.shuffleEnabled) {
            val rest = songs.filterIndexed { i, _ -> i != startIndex }.shuffled()
            (listOf(chosen) + rest).toMutableList()
        } else {
            songs.toMutableList()
        }
        currentIndex = queue.indexOfFirst { it.id == chosen.id }.coerceAtLeast(0)
        prepareCurrent(autoPlay = autoPlay)
    }

    fun playExternalSong(song: Song) {
        val existingIdx = queue.indexOfFirst { it.uri == song.uri }
        if (existingIdx >= 0) {
            currentIndex = existingIdx
        } else {
            queue.add(0, song)
            originalQueue.add(0, song)
            currentIndex = 0
        }
        prepareCurrent(autoPlay = true)
    }

    fun playSongAtIndex(index: Int, autoPlay: Boolean = true) {
        if (queue.isEmpty()) return
        currentIndex = ((index % queue.size) + queue.size) % queue.size
        prepareCurrent(autoPlay = autoPlay)
    }

    private fun prepareCurrent(autoPlay: Boolean, seekMs: Long = 0L) {
        val song = getCurrentSong() ?: return
        isCrossfading = false
        fadeVolume = 1.0f
        crossfadePlayer?.release()
        crossfadePlayer = null

        PlayerPreferences.lastSongId = song.id
        PlayerPreferences.lastPositionMs = seekMs
        if (autoPlay) PlayerPreferences.addRecentlyPlayed(song.id)

        val item = MediaItem.fromUri(song.parsedUri)
        player.setMediaItem(item)
        player.prepare()
        if (seekMs > 0 && seekMs < (song.durationMs - 1000L).coerceAtLeast(0L)) {
            player.seekTo(seekMs)
        }
        applyPlaybackParams()
        applyVolumeBalance()
        attachEffectsSafe()

        if (autoPlay) {
            player.play()
            startForegroundSafe()
        }
        emitSnapshot()
        updateNotificationAndSession()
    }

    fun play() {
        if (queue.isEmpty()) {
            refreshLibrary(keepCurrent = false)
        }
        if (player.playbackState == Player.STATE_IDLE || player.mediaItemCount == 0) {
            prepareCurrent(autoPlay = true)
            return
        }
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
        }
        fadeVolume = 1.0f
        applyVolumeBalance()
        player.play()
        getCurrentSong()?.let { PlayerPreferences.addRecentlyPlayed(it.id) }
        startForegroundSafe()
        emitSnapshot()
        updateNotificationAndSession()
    }

    fun pause() {
        player.pause()
        emitSnapshot()
        updateNotificationAndSession()
    }

    fun togglePlayPause() {
        if (player.isPlaying) pause() else play()
    }

    fun seekTo(ms: Long) {
        val dur = player.duration.takeIf { it > 0 } ?: (getCurrentSong()?.durationMs ?: 0L)
        player.seekTo(ms.coerceIn(0L, dur.coerceAtLeast(0L)))
        emitSnapshot()
        updateNotificationAndSession()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun next(autoSkip: Boolean = false) {
        if (queue.isEmpty()) return
        if (!autoSkip && PlayerPreferences.repeatMode == RepeatMode.ONE) {
            seekTo(0L)
            play()
            return
        }
        val nextIdx = currentIndex + 1
        if (nextIdx >= queue.size) {
            if (PlayerPreferences.repeatMode == RepeatMode.ALL || !autoSkip) {
                currentIndex = 0
                prepareCurrent(autoPlay = true)
            } else {
                seekTo(0L)
                pause()
            }
        } else {
            currentIndex = nextIdx
            prepareCurrent(autoPlay = true)
        }
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (player.currentPosition > 4000L) {
            seekTo(0L)
            return
        }
        currentIndex = if (currentIndex - 1 < 0) queue.size - 1 else currentIndex - 1
        prepareCurrent(autoPlay = true)
    }

    private fun handleTrackEnded() {
        if (sleepEndOfTrack) {
            sleepEndOfTrack = false
            pause()
            emitSnapshot()
            return
        }
        if (PlayerPreferences.repeatMode == RepeatMode.ONE) {
            player.seekTo(0L)
            player.play()
        } else {
            next(autoSkip = true)
        }
    }

    private fun handleCrossfadeCheck() {
        val cfSec = PlayerPreferences.crossfadeSec
        if (cfSec <= 0 || !PlayerPreferences.gaplessPlayback || sleepEndOfTrack) return
        if (!player.isPlaying || queue.size <= 1 || isCrossfading) return
        val dur = player.duration
        val pos = player.currentPosition
        if (dur <= 8000L || pos <= 0L) return
        val remaining = dur - pos
        if (remaining in 300..(cfSec * 1000L) && PlayerPreferences.repeatMode != RepeatMode.ONE) {
            // Smooth crossfade volume duck near track end for zero harsh cuts
            val ratio = (remaining.toFloat() / (cfSec * 1000f)).coerceIn(0.15f, 1.0f)
            fadeVolume = ratio
            applyVolumeBalance()
        } else if (fadeVolume < 0.99f && sleepEndTimeMs == 0L) {
            fadeVolume = 1.0f
            applyVolumeBalance()
        }
    }

    fun toggleShuffle() {
        val newState = !PlayerPreferences.shuffleEnabled
        PlayerPreferences.shuffleEnabled = newState
        val current = getCurrentSong()
        if (newState) {
            shuffleKeepingCurrent()
        } else {
            queue = originalQueue.toMutableList()
            currentIndex = queue.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
        }
        emitSnapshot()
    }

    private fun shuffleKeepingCurrent() {
        val cur = getCurrentSong()
        val others = originalQueue.filter { it.id != cur?.id }.shuffled()
        queue = (listOfNotNull(cur) + others).toMutableList()
        currentIndex = 0
    }

    fun cycleRepeatMode() {
        PlayerPreferences.repeatMode = when (PlayerPreferences.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        emitSnapshot()
    }

    fun toggleFavoriteCurrent() {
        getCurrentSong()?.let {
            PlayerPreferences.toggleFavorite(it.id)
            emitSnapshot()
            updateNotificationAndSession()
        }
    }

    fun addToQueueNext(song: Song) {
        val insertPos = (currentIndex + 1).coerceAtMost(queue.size)
        queue.add(insertPos, song)
        if (originalQueue.none { it.id == song.id }) originalQueue.add(song)
        emitSnapshot()
    }

    fun addToQueueEnd(song: Song) {
        queue.add(song)
        if (originalQueue.none { it.id == song.id }) originalQueue.add(song)
        emitSnapshot()
    }

    fun removeFromQueue(index: Int) {
        if (index !in queue.indices || queue.size <= 1) return
        val wasCurrent = index == currentIndex
        queue.removeAt(index)
        if (index < currentIndex) currentIndex--
        if (currentIndex >= queue.size) currentIndex = queue.size - 1
        if (wasCurrent) prepareCurrent(autoPlay = player.isPlaying)
        emitSnapshot()
    }

    fun moveQueueItem(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val currentId = getCurrentSong()?.id
        val item = queue.removeAt(from)
        queue.add(to, item)
        currentIndex = queue.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        emitSnapshot()
    }

    fun clearQueueKeepCurrent() {
        val cur = getCurrentSong() ?: return
        queue = mutableListOf(cur)
        currentIndex = 0
        emitSnapshot()
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepEndOfTrack = false
        if (minutes <= 0) {
            sleepEndTimeMs = 0L
            fadeVolume = 1.0f
            applyVolumeBalance()
        } else {
            sleepEndTimeMs = System.currentTimeMillis() + minutes * 60_000L
        }
        emitSnapshot()
    }

    fun setSleepEndOfTrack(enabled: Boolean) {
        sleepEndTimeMs = 0L
        sleepEndOfTrack = enabled
        fadeVolume = 1.0f
        applyVolumeBalance()
        emitSnapshot()
    }

    private fun handleSleepTimerTick() {
        if (sleepEndTimeMs <= 0L) return
        val remMs = sleepEndTimeMs - System.currentTimeMillis()
        if (remMs <= 0L) {
            sleepEndTimeMs = 0L
            fadeVolume = 1.0f
            pause()
            applyVolumeBalance()
            return
        }
        if (PlayerPreferences.sleepFadeOut && remMs < 30_000L) {
            fadeVolume = (remMs / 30_000f).coerceIn(0.05f, 1.0f)
            applyVolumeBalance()
        }
    }

    fun applyAudioEffects() {
        audioEffects.applySettings()
        applyVolumeBalance()
    }

    fun applyPlaybackParams() {
        val speed = PlayerPreferences.playbackSpeed.coerceIn(0.5f, 2.0f)
        val pitch = PlayerPreferences.playbackPitch.coerceIn(0.5f, 2.0f)
        runCatching {
            player.playbackParameters = PlaybackParameters(speed, pitch)
        }
    }

    private fun applyVolumeBalance() {
        // Balance control integrated with clean headroom normalization
        val bal = PlayerPreferences.stereoBalance
        val balAtten = 1.0f - (abs(bal) * 0.2f)
        val vol = (PlayerPreferences.appVolumeBoost * fadeVolume * balAtten).coerceIn(0f, 1f)
        player.volume = vol
    }

    fun emitSnapshot() {
        val song = getCurrentSong()
        val dur = player.duration.takeIf { it > 0 } ?: (song?.durationMs ?: 0L)
        val sleepRem = if (sleepEndTimeMs > 0L) ((sleepEndTimeMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L) else 0L
        val energy = if (player.isPlaying) {
            if (audioEffects.hasLiveVisualizer) audioEffects.liveEnergy
            else (0.35f + 0.35f * kotlin.math.sin(System.currentTimeMillis() * 0.006).toFloat()).coerceIn(0f, 1f)
        } else 0f

        PlayerController.push(
            PlaybackSnapshot(
                queue = queue.toList(),
                currentIndex = currentIndex,
                currentSong = song,
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = dur,
                shuffle = PlayerPreferences.shuffleEnabled,
                repeatMode = PlayerPreferences.repeatMode,
                isFavorite = song?.let { PlayerPreferences.isFavorite(it.id) } ?: false,
                sleepRemainingSec = sleepRem,
                sleepEndOfTrack = sleepEndOfTrack,
                audioSessionId = player.audioSessionId,
                audioEngineStatus = audioEffects.getEngineStatus(),
                liveEnergy = energy
            )
        )
    }

    private fun loadArtBitmap(song: Song): Bitmap? {
        if (cachedArtSongId == song.id && cachedArtBitmap != null) return cachedArtBitmap
        val bmp = runCatching {
            if (song.artResId != 0) {
                BitmapFactory.decodeResource(resources, song.artResId)
            } else if (!song.artUri.isNullOrEmpty()) {
                contentResolver.openInputStream(android.net.Uri.parse(song.artUri))?.use {
                    BitmapFactory.decodeStream(it)
                }
            } else null
        }.getOrNull() ?: BitmapFactory.decodeResource(resources, R.drawable.cover_spring_couple)
        cachedArtSongId = song.id
        cachedArtBitmap = bmp
        return bmp
    }

    private fun startForegroundSafe() {
        runCatching {
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notif,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }
    }

    private fun buildNotification(): android.app.Notification {
        val song = getCurrentSong()
        val art = song?.let { loadArtBitmap(it) }
        val isFav = song?.let { PlayerPreferences.isFavorite(it.id) } ?: false

        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun actionPending(action: String, req: Int): PendingIntent =
            PendingIntent.getService(
                this, req,
                Intent(this, MusicPlaybackService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        return NotificationCompat.Builder(this, SpringMelodyApp.CHANNEL_PLAYBACK)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(song?.title ?: getString(R.string.app_name))
            .setContentText(song?.let { "${it.artist} • ${it.album}" } ?: "Ready to play")
            .setLargeIcon(art)
            .setContentIntent(contentIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(player.isPlaying)
            .setShowWhen(false)
            .addAction(
                if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline,
                "Favorite", actionPending(ACTION_FAV, 1)
            )
            .addAction(R.drawable.ic_prev, "Previous", actionPending(ACTION_PREV, 2))
            .addAction(
                if (player.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (player.isPlaying) "Pause" else "Play",
                actionPending(ACTION_TOGGLE, 3)
            )
            .addAction(R.drawable.ic_next, "Next", actionPending(ACTION_NEXT, 4))
            .setStyle(
                MediaNotifCompat.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(1, 2, 3)
            )
            .build()
    }

    private fun updateNotificationAndSession() {
        val song = getCurrentSong()
        val art = song?.let { loadArtBitmap(it) }
        val dur = player.duration.takeIf { it > 0 } ?: (song?.durationMs ?: 0L)

        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song?.title ?: getString(R.string.app_name))
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song?.artist ?: "")
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, song?.album ?: "")
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
                .build()
        )

        val stateCode = if (player.isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SEEK_TO
                )
                .setState(stateCode, player.currentPosition, PlayerPreferences.playbackSpeed)
                .build()
        )

        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.notify(NOTIF_ID, buildNotification())
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> togglePlayPause()
            ACTION_PLAY -> play()
            ACTION_PAUSE -> pause()
            ACTION_NEXT -> next(false)
            ACTION_PREV -> previous()
            ACTION_FAV -> toggleFavoriteCurrent()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        mainHandler.removeCallbacks(tickRunnable)
        runCatching { unregisterReceiver(noisyReceiver) }
        if (wakeLock?.isHeld == true) wakeLock?.release()
        crossfadePlayer?.release()
        audioEffects.release()
        player.release()
        mediaSession.release()
        PlayerController.service = null
        super.onDestroy()
    }

    companion object {
        const val NOTIF_ID = 1001
        const val ACTION_TOGGLE = "com.springmelody.TOGGLE"
        const val ACTION_PLAY = "com.springmelody.PLAY"
        const val ACTION_PAUSE = "com.springmelody.PAUSE"
        const val ACTION_NEXT = "com.springmelody.NEXT"
        const val ACTION_PREV = "com.springmelody.PREV"
        const val ACTION_FAV = "com.springmelody.FAV"
    }
}
