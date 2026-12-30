package com.springmelody.musicplayer.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.springmelody.musicplayer.R
import com.springmelody.musicplayer.audio.MusicPlaybackService
import com.springmelody.musicplayer.audio.PlaybackSnapshot
import com.springmelody.musicplayer.audio.PlayerController
import com.springmelody.musicplayer.data.CardLayoutMode
import com.springmelody.musicplayer.data.LiveTheme
import com.springmelody.musicplayer.data.MusicRepository
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.RepeatMode
import com.springmelody.musicplayer.data.Song
import com.springmelody.musicplayer.databinding.ActivityMainBinding
import com.springmelody.musicplayer.ui.sheets.EqualizerSheet
import com.springmelody.musicplayer.ui.sheets.LibrarySheet
import com.springmelody.musicplayer.ui.sheets.LyricsSheet
import com.springmelody.musicplayer.ui.sheets.QueueSheet
import com.springmelody.musicplayer.ui.sheets.SettingsSheet
import com.springmelody.musicplayer.ui.sheets.SleepTimerSheet
import com.springmelody.musicplayer.ui.sheets.ThemesGlassSheet
import com.springmelody.musicplayer.ui.sheets.TrackInfoSheet
import com.springmelody.musicplayer.ui.sheets.VolumeSheet
import com.springmelody.musicplayer.ui.views.BitmapLoader
import com.springmelody.musicplayer.ui.views.FloatingCardsStageView
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var binding: ActivityMainBinding
    private var playbackService: MusicPlaybackService? = null
    private var isBound = false
    private var isCardsMode = false
    private var currentSnapshot = PlaybackSnapshot()
    private var currentAccent = Color.parseColor("#88E8FF")
    private var currentSecondary = Color.parseColor("#FFA6C9")

    private var sensorManager: SensorManager? = null
    private var accelSensor: Sensor? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = (binder as MusicPlaybackService.LocalBinder).getService()
            playbackService = svc
            isBound = true
            handleIncomingIntent(intent)
            svc.emitSnapshot()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playbackService = null
            isBound = false
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            result[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (audioGranted) {
            playbackService?.refreshLibrary(keepCurrent = true)
        }
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            playbackService?.audioEffects?.attachVisualizer()
        }
    }

    private val pickBgPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            PlayerPreferences.customBgUri = uri.toString()
            applyVisualTheme()
            Toast.makeText(this, "Custom background applied!", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val song = MusicRepository.createSongFromUri(this, uri)
            playbackService?.playExternalSong(song)
            Toast.makeText(this, "Playing ${song.title}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyInsets()
        setupSensors()
        setupListeners()

        isCardsMode = PlayerPreferences.startInCardsMode
        switchStageMode(isCardsMode, animate = false)
        applyVisualTheme()

        // Start and bind uninterrupted foreground playback service
        val svcIntent = Intent(this, MusicPlaybackService::class.java)
        startService(svcIntent)
        bindService(svcIntent, connection, Context.BIND_AUTO_CREATE)

        // Observe live playback state flow
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                PlayerController.state.collect { snap ->
                    currentSnapshot = snap
                    renderSnapshot(snap)
                }
            }
        }

        requestNeededPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            val song = MusicRepository.createSongFromUri(this, data)
            playbackService?.playExternalSong(song)
        }
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.topBar.setPadding(
                binding.topBar.paddingLeft,
                bars.top + dp(6),
                binding.topBar.paddingRight,
                binding.topBar.paddingBottom
            )
            binding.bottomDock.setPadding(
                binding.bottomDock.paddingLeft,
                dp(10),
                binding.bottomDock.paddingRight,
                bars.bottom + dp(8)
            )
            insets
        }
    }

    private fun setupSensors() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    private fun setupListeners() {
        binding.tvSongTitle.isSelected = true // smooth marquee for long song titles

        // Top bar & mode tabs
        binding.btnModeToggleLeft.setOnClickListener { switchStageMode(!isCardsMode, animate = true) }
        binding.tabCards.setOnClickListener { switchStageMode(true, animate = true) }
        binding.tabPlayer.setOnClickListener { switchStageMode(false, animate = true) }
        binding.tabLibrary.setOnClickListener { openLibrary() }
        binding.btnThemes.setOnClickListener { openThemesStudio() }
        binding.btnMore.setOnClickListener { showMoreMenu(it) }

        // Cycle 3D Floating Card Layout chip
        binding.btnCycleCardLayout.setOnClickListener {
            val modes = CardLayoutMode.values()
            val next = modes[(modes.indexOf(PlayerPreferences.cardLayoutMode) + 1) % modes.size]
            PlayerPreferences.cardLayoutMode = next
            binding.btnCycleCardLayout.text = "${next.label} • Swipe to change ⟳"
            binding.floatingCardsStage.invalidate()
            if (PlayerPreferences.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }

        // Artwork gestures (Photo 1 screen)
        binding.artworkFrame.onSwipeNext = { playbackService?.next(false) }
        binding.artworkFrame.onSwipePrev = { playbackService?.previous() }
        binding.artworkFrame.onSwipeUp = { switchStageMode(true, animate = true) }
        binding.artworkFrame.onDoubleTapSide = { forward ->
            val stepMs = PlayerPreferences.doubleTapSeekSec * 1000L
            playbackService?.seekBy(if (forward) stepMs else -stepMs)
            Toast.makeText(this, if (forward) "+${PlayerPreferences.doubleTapSeekSec}s" else "-${PlayerPreferences.doubleTapSeekSec}s", Toast.LENGTH_SHORT).show()
        }

        // Floating 3D Glass Cards Stage callbacks (Photo 2 screen)
        binding.floatingCardsStage.callback = object : FloatingCardsStageView.Callback {
            override fun onCardSelected(queueIndex: Int) {
                playbackService?.playSongAtIndex(queueIndex, autoPlay = true)
            }
            override fun onTogglePlayPause() {
                playbackService?.togglePlayPause()
            }
            override fun onNext() {
                playbackService?.next(false)
            }
            override fun onPrev() {
                playbackService?.previous()
            }
            override fun onToggleFavorite(song: Song) {
                PlayerPreferences.toggleFavorite(song.id)
                playbackService?.emitSnapshot()
                binding.floatingCardsStage.invalidate()
            }
            override fun onOpenNowPlaying() {
                switchStageMode(false, animate = true)
            }
        }

        // Photo 1 Song row icons
        binding.btnFavorite.setOnClickListener {
            playbackService?.toggleFavoriteCurrent()
            if (PlayerPreferences.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        binding.btnAddToPlaylist.setOnClickListener {
            currentSnapshot.currentSong?.let { LibrarySheet.showAddToPlaylistDialog(this, it) }
        }
        binding.btnTrackInfo.setOnClickListener {
            currentSnapshot.currentSong?.let { song ->
                TrackInfoSheet.show(this, song) { shareSong(song) }
            }
        }

        // Mirrored Waveform Seek Bar
        binding.waveformSeekBar.onSeekListener = { frac, isFinal ->
            val dur = currentSnapshot.durationMs.coerceAtLeast(1L)
            val targetMs = (dur * frac).toLong()
            binding.tvCurrentTime.text = MusicRepository.formatMs(targetMs)
            if (isFinal) playbackService?.seekTo(targetMs)
        }

        // Transport Controls
        binding.btnPlayPause.setOnClickListener { playbackService?.togglePlayPause() }
        binding.btnNext.setOnClickListener {
            playbackService?.next(false)
            if (PlayerPreferences.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        binding.btnPrev.setOnClickListener {
            playbackService?.previous()
            if (PlayerPreferences.hapticFeedback) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        binding.btnShuffle.setOnClickListener {
            playbackService?.toggleShuffle()
            Toast.makeText(this, if (PlayerPreferences.shuffleEnabled) "Shuffle On" else "Shuffle Off", Toast.LENGTH_SHORT).show()
        }
        binding.btnRepeat.setOnClickListener {
            playbackService?.cycleRepeatMode()
            val label = when (PlayerPreferences.repeatMode) {
                RepeatMode.OFF -> "Repeat Off"
                RepeatMode.ALL -> "Repeat All"
                RepeatMode.ONE -> "Repeat One"
            }
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
        }

        // Photo 1 Bottom Frosted Glass Dock
        binding.dockEq.setOnClickListener { openEqualizer() }
        binding.dockLyrics.setOnClickListener {
            currentSnapshot.currentSong?.let { LyricsSheet.show(this, it) }
        }
        binding.dockTimer.setOnClickListener { SleepTimerSheet.show(this) }
        binding.dockShare.setOnClickListener {
            currentSnapshot.currentSong?.let { shareSong(it) }
        }
        binding.dockQueue.setOnClickListener { QueueSheet.show(this) }
        binding.dockVolume.setOnClickListener { VolumeSheet.show(this) }
    }

    private fun switchStageMode(cards: Boolean, animate: Boolean) {
        isCardsMode = cards
        binding.liveBackground.setCardsMode(cards)
        binding.btnCycleCardLayout.text = "${PlayerPreferences.cardLayoutMode.label} • Swipe to change ⟳"

        binding.tabCards.setBackgroundResource(if (cards) R.drawable.bg_glass_chip_active else 0)
        binding.tabPlayer.setBackgroundResource(if (!cards) R.drawable.bg_glass_chip_active else 0)
        binding.btnModeToggleLeft.rotation = if (cards) 180f else 0f
        binding.tvTopHeader.text = if (cards) "FLOATING CARDS" else "NOW PLAYING"

        if (animate && PlayerPreferences.animationsEnabled) {
            val outView = if (cards) binding.nowPlayingContainer else binding.cardsStageContainer
            val inView = if (cards) binding.cardsStageContainer else binding.nowPlayingContainer
            outView.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).setDuration(180).withEndAction {
                outView.visibility = View.GONE
                outView.alpha = 1f; outView.scaleX = 1f; outView.scaleY = 1f
            }.start()
            inView.alpha = 0f; inView.scaleX = 1.04f; inView.scaleY = 1.04f
            inView.visibility = View.VISIBLE
            inView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).start()
        } else {
            binding.nowPlayingContainer.visibility = if (cards) View.GONE else View.VISIBLE
            binding.cardsStageContainer.visibility = if (cards) View.VISIBLE else View.GONE
        }
    }

    private fun renderSnapshot(snap: PlaybackSnapshot) {
        val song = snap.currentSong
        if (song != null) {
            binding.tvSongTitle.text = song.title
            binding.tvSongArtist.text = "${song.artist} • ${song.genre}"
            binding.tvTopSubtitle.text = song.album

            val art = BitmapLoader.getSongArt(this, song, 512)
            val theme = LiveTheme.fromId(PlayerPreferences.liveThemeId)
            if (!PlayerPreferences.useCustomAccent && theme == LiveTheme.ADAPTIVE_ART) {
                val (p, s) = BitmapLoader.extractColors(song.id, art)
                currentAccent = p
                currentSecondary = s
            }
            binding.liveBackground.setSong(song)
            binding.artworkFrame.setSong(song)
            binding.artworkFrame.setState(snap.isPlaying, snap.liveEnergy, currentAccent)
        }

        val dur = snap.durationMs.coerceAtLeast(1L)
        binding.waveformSeekBar.setProgress(snap.positionMs.toFloat() / dur, snap.isPlaying)
        binding.waveformSeekBar.setAccentColors(currentAccent, currentSecondary)
        binding.tvCurrentTime.text = MusicRepository.formatMs(snap.positionMs)
        binding.tvTotalTime.text = MusicRepository.formatMs(snap.durationMs)
        binding.tvQualityBadge.text = if (PlayerPreferences.eqEnabled) "HD DSP • 44.1 kHz" else "PURE • 44.1 kHz"

        binding.btnPlayPause.setState(snap.isPlaying, snap.liveEnergy)
        binding.btnPlayPause.setAccentColors(currentAccent, currentSecondary)
        binding.liveBackground.setPlaybackState(snap.isPlaying, snap.liveEnergy)

        // Favorite icon tint
        binding.btnFavorite.setImageResource(if (snap.isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline)
        binding.btnFavorite.setColorFilter(if (snap.isFavorite) Color.parseColor("#FF5C7C") else Color.WHITE)

        // Shuffle / Repeat states
        binding.btnShuffle.setColorFilter(if (snap.shuffle) currentAccent else Color.argb(145, 255, 255, 255))
        binding.btnRepeat.setImageResource(if (snap.repeatMode == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat)
        binding.btnRepeat.setColorFilter(if (snap.repeatMode != RepeatMode.OFF) currentAccent else Color.argb(145, 255, 255, 255))

        // Sleep timer countdown label
        binding.tvDockTimer.text = when {
            snap.sleepRemainingSec > 0L -> "${snap.sleepRemainingSec / 60}:${String.format("%02d", snap.sleepRemainingSec % 60)}"
            snap.sleepEndOfTrack -> "End Track"
            else -> "Sleep Timer"
        }

        // Update 3D Floating Glass Cards Stage (Photo 2!)
        binding.floatingCardsStage.setData(
            queue = snap.queue,
            activeIndex = snap.currentIndex,
            playing = snap.isPlaying,
            posMs = snap.positionMs,
            durMs = dur,
            energy = snap.liveEnergy,
            accent = currentAccent,
            secondary = currentSecondary
        )
    }

    private fun applyVisualTheme() {
        val theme = LiveTheme.fromId(PlayerPreferences.liveThemeId)
        currentAccent = if (PlayerPreferences.useCustomAccent) PlayerPreferences.accentColor else theme.defaultAccent
        currentSecondary = theme.secondaryAccent

        binding.liveBackground.refreshPreferences()
        binding.artworkFrame.invalidate()
        binding.floatingCardsStage.invalidate()
        binding.waveformSeekBar.invalidate()
        binding.btnPlayPause.invalidate()

        if (PlayerPreferences.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        renderSnapshot(currentSnapshot)
    }

    private fun openThemesStudio() {
        ThemesGlassSheet.show(
            this,
            onPickCustomPhoto = { pickBgPhotoLauncher.launch(arrayOf("image/*")) },
            onVisualChanged = { applyVisualTheme() }
        )
    }

    private fun openEqualizer() {
        EqualizerSheet.show(this) { renderSnapshot(currentSnapshot) }
    }

    private fun openLibrary() {
        LibrarySheet.show(
            this,
            onPickAudioFile = { pickAudioLauncher.launch(arrayOf("audio/*")) },
            onRescanDevice = {
                playbackService?.refreshLibrary(keepCurrent = true)
            },
            onPlayedSong = {
                // keep user in their current view or stay on stage smoothly
            }
        )
    }

    private fun showMoreMenu(anchor: View) {
        val pop = PopupMenu(this, anchor)
        pop.menu.add(0, 1, 0, "All Settings")
        pop.menu.add(0, 2, 1, "Live Themes & Glass Studio")
        pop.menu.add(0, 3, 2, "HD Studio Equalizer")
        pop.menu.add(0, 4, 3, "Music Library & Playlists")
        pop.menu.add(0, 5, 4, "Switch View (${if (isCardsMode) "Now Playing" else "3D Floating Cards"})")
        pop.menu.add(0, 6, 5, "Rescan Phone Songs")
        pop.menu.add(0, 7, 6, "Track Audio Specs")
        pop.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> SettingsSheet.show(
                    this,
                    onOpenThemes = { openThemesStudio() },
                    onOpenEq = { openEqualizer() },
                    onRescan = { playbackService?.refreshLibrary(keepCurrent = true) },
                    onChanged = { applyVisualTheme() }
                )
                2 -> openThemesStudio()
                3 -> openEqualizer()
                4 -> openLibrary()
                5 -> switchStageMode(!isCardsMode, animate = true)
                6 -> {
                    val list = playbackService?.refreshLibrary(keepCurrent = true)
                    Toast.makeText(this, "Found ${list?.size ?: 0} songs", Toast.LENGTH_SHORT).show()
                }
                7 -> currentSnapshot.currentSong?.let { TrackInfoSheet.show(this, it) { shareSong(it) } }
            }
            true
        }
        pop.show()
    }

    private fun shareSong(song: Song) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            if (song.isBuiltIn) {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Listening to '${song.title}' by ${song.artist} on Spring Melody Glass Player ♪")
            } else {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, song.parsedUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        runCatching { startActivity(Intent.createChooser(shareIntent, "Share Song")) }
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_AUDIO)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    override fun onResume() {
        super.onResume()
        accelSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER && PlayerPreferences.gyroParallax && isCardsMode) {
            val tx = (event.values[0] / 6.5f).coerceIn(-1f, 1f)
            val ty = ((event.values[1] - 4.5f) / 6.5f).coerceIn(-1f, 1f)
            binding.floatingCardsStage.setParallaxTilt(-tx, ty)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        if (isBound) {
            unbindService(connection)
            isBound = false
        }
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
