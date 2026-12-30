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
import com.springmelody.musicplayer.data.CatDanceMode
import com.springmelody.musicplayer.data.CatDanceStyle
import com.springmelody.musicplayer.data.LiveTheme
import com.springmelody.musicplayer.data.MusicRepository
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.RepeatMode
import com.springmelody.musicplayer.data.Song
import com.springmelody.musicplayer.databinding.ActivityMainBinding
import com.springmelody.musicplayer.ui.sheets.CatDanceSheet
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

    private enum class StageTab { PLAYER, CARDS, CAT }

    private lateinit var binding: ActivityMainBinding
    private var playbackService: MusicPlaybackService? = null
    private var isBound = false
    private var activeStageTab = StageTab.PLAYER
    private val isCardsMode: Boolean get() = activeStageTab == StageTab.CARDS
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

        val initTab = when {
            PlayerPreferences.catDanceMode == CatDanceMode.STAGE -> StageTab.CAT
            PlayerPreferences.startInCardsMode -> StageTab.CARDS
            else -> StageTab.PLAYER
        }
        switchStageTab(initTab, animate = false)
        applyVisualTheme()
        binding.rootContainer.post { updateFloatingCatLayout() }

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
        binding.btnModeToggleLeft.setOnClickListener {
            val next = when (activeStageTab) {
                StageTab.PLAYER -> StageTab.CARDS
                StageTab.CARDS -> StageTab.CAT
                StageTab.CAT -> StageTab.PLAYER
            }
            switchStageTab(next, animate = true)
        }
        binding.tabCards.setOnClickListener { switchStageTab(StageTab.CARDS, animate = true) }
        binding.tabPlayer.setOnClickListener { switchStageTab(StageTab.PLAYER, animate = true) }
        binding.tabLibrary.setOnClickListener { openLibrary() }
        binding.tabCat.setOnClickListener { switchStageTab(StageTab.CAT, animate = true) }
        binding.btnThemes.setOnClickListener { openThemesStudio() }
        binding.btnMore.setOnClickListener { showMoreMenu(it) }

        // Configure Dancing Cat Views (Center Stage + Floating Companion!)
        binding.catStageView.isStageMode = true
        binding.catStageView.isDraggable = false
        binding.catStageView.onTapCat = { cycleCatDanceStyle() }
        binding.catStageView.onLongPressCat = { openCatOptions() }

        binding.floatingCatOverlay.isStageMode = false
        binding.floatingCatOverlay.isDraggable = true
        binding.floatingCatOverlay.onTapCat = { cycleCatDanceStyle() }
        binding.floatingCatOverlay.onLongPressCat = { openCatOptions() }

        binding.btnCatCycleStyle.setOnClickListener { cycleCatDanceStyle() }
        binding.btnCatOpenOptions.setOnClickListener { openCatOptions() }
        binding.btnCatPlayPause.setOnClickListener { playbackService?.togglePlayPause() }
        binding.btnCatNext.setOnClickListener { playbackService?.next(false) }
        binding.btnCatPrev.setOnClickListener { playbackService?.previous() }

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
        binding.artworkFrame.onSwipeUp = { switchStageTab(StageTab.CARDS, animate = true) }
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
                switchStageTab(StageTab.PLAYER, animate = true)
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

    private fun switchStageTab(tab: StageTab, animate: Boolean) {
        activeStageTab = tab
        binding.liveBackground.setCardsMode(tab == StageTab.CARDS)
        binding.btnCycleCardLayout.text = "${PlayerPreferences.cardLayoutMode.label} • Swipe to change ⟳"
        binding.btnCatCycleStyle.text = "${PlayerPreferences.catDanceStyle.label} ⟳"

        binding.tabCards.setBackgroundResource(if (tab == StageTab.CARDS) R.drawable.bg_glass_chip_active else 0)
        binding.tabPlayer.setBackgroundResource(if (tab == StageTab.PLAYER) R.drawable.bg_glass_chip_active else 0)
        binding.tabCat.setBackgroundResource(if (tab == StageTab.CAT) R.drawable.bg_glass_chip_active else 0)

        binding.btnModeToggleLeft.rotation = if (tab == StageTab.CARDS) 180f else if (tab == StageTab.CAT) 90f else 0f
        binding.tvTopHeader.text = when (tab) {
            StageTab.CARDS -> "FLOATING CARDS"
            StageTab.CAT -> "DANCING CAT"
            StageTab.PLAYER -> "NOW PLAYING"
        }

        val targetView = when (tab) {
            StageTab.PLAYER -> binding.nowPlayingContainer
            StageTab.CARDS -> binding.cardsStageContainer
            StageTab.CAT -> binding.catStageContainer
        }
        val allViews = listOf(binding.nowPlayingContainer, binding.cardsStageContainer, binding.catStageContainer)
        allViews.forEach { v ->
            if (v === targetView) {
                if (animate && PlayerPreferences.animationsEnabled && v.visibility != View.VISIBLE) {
                    v.alpha = 0f; v.scaleX = 1.03f; v.scaleY = 1.03f
                    v.visibility = View.VISIBLE
                    v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
                } else {
                    v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f
                    v.visibility = View.VISIBLE
                }
            } else {
                v.animate().cancel()
                v.visibility = View.GONE
            }
        }
        updateFloatingCatLayout()
    }

    private fun cycleCatDanceStyle() {
        val styles = CatDanceStyle.values()
        val next = styles[(styles.indexOf(PlayerPreferences.catDanceStyle) + 1) % styles.size]
        PlayerPreferences.catDanceStyle = next
        binding.btnCatCycleStyle.text = "${next.label} ⟳"
        binding.catStageView.triggerCutePop()
        binding.floatingCatOverlay.triggerCutePop()
        Toast.makeText(this, "Cat Dance: ${next.label}", Toast.LENGTH_SHORT).show()
    }

    private fun openCatOptions() {
        CatDanceSheet.show(this) {
            when (PlayerPreferences.catDanceMode) {
                CatDanceMode.STAGE -> switchStageTab(StageTab.CAT, animate = true)
                else -> if (activeStageTab == StageTab.CAT) switchStageTab(StageTab.PLAYER, animate = true)
            }
            binding.btnCatCycleStyle.text = "${PlayerPreferences.catDanceStyle.label} ⟳"
            updateFloatingCatLayout()
            renderSnapshot(currentSnapshot)
        }
    }

    private fun updateFloatingCatLayout() {
        val showFloating = PlayerPreferences.catDanceMode == CatDanceMode.FLOATING && activeStageTab != StageTab.CAT
        binding.floatingCatOverlay.visibility = if (showFloating) View.VISIBLE else View.GONE
        if (!showFloating) return

        val scale = PlayerPreferences.catSizePercent / 100f
        val baseW = dp(128)
        val baseH = dp(152)
        val targetW = (baseW * scale).toInt()
        val targetH = (baseH * scale).toInt()
        val lp = binding.floatingCatOverlay.layoutParams
        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW
            lp.height = targetH
            binding.floatingCatOverlay.layoutParams = lp
        }
        val pw = binding.rootContainer.width
        val ph = binding.rootContainer.height
        if (pw > 0 && ph > 0) {
            val tx = (pw * PlayerPreferences.catPosXFraction - targetW * 0.5f).coerceIn(0f, (pw - targetW).coerceAtLeast(0).toFloat())
            val ty = (ph * PlayerPreferences.catPosYFraction - targetH * 0.5f).coerceIn(dp(60).toFloat(), (ph - targetH - dp(70)).coerceAtLeast(0).toFloat())
            binding.floatingCatOverlay.x = tx
            binding.floatingCatOverlay.y = ty
        }
    }

    private fun renderSnapshot(snap: PlaybackSnapshot) {
        val song = snap.currentSong
        if (song != null) {
            binding.tvSongTitle.text = song.title
            binding.tvSongArtist.text = "${song.artist} • ${song.genre}"
            binding.tvTopSubtitle.text = song.album
            binding.tvCatSongTitle.text = song.title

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

        binding.tvCatSongStatus.text = if (snap.isPlaying) "Dancing non-stop • ${PlayerPreferences.catDanceStyle.label} ♪" else "Paused • Waiting for the beat"
        binding.btnCatCycleStyle.text = "${PlayerPreferences.catDanceStyle.label} ⟳"
        binding.catStageView.setPlaybackState(snap.isPlaying, snap.liveEnergy, currentAccent, currentSecondary)
        binding.floatingCatOverlay.setPlaybackState(snap.isPlaying, snap.liveEnergy, currentAccent, currentSecondary)
        binding.btnCatPlayPause.setState(snap.isPlaying, snap.liveEnergy)
        binding.btnCatPlayPause.setAccentColors(currentAccent, currentSecondary)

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
        binding.catStageView.invalidate()
        binding.floatingCatOverlay.invalidate()
        updateFloatingCatLayout()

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
        pop.menu.add(0, 8, 1, "🐱 Dancing Cat Options")
        pop.menu.add(0, 2, 2, "Live Themes & Glass Studio")
        pop.menu.add(0, 3, 3, "HD Studio Equalizer")
        pop.menu.add(0, 4, 4, "Music Library & Playlists")
        pop.menu.add(0, 5, 5, "Switch Stage (Player / Cards / Cat)")
        pop.menu.add(0, 6, 6, "Rescan Phone Songs")
        pop.menu.add(0, 7, 7, "Track Audio Specs")
        pop.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> SettingsSheet.show(
                    this,
                    onOpenThemes = { openThemesStudio() },
                    onOpenEq = { openEqualizer() },
                    onOpenCat = { openCatOptions() },
                    onRescan = { playbackService?.refreshLibrary(keepCurrent = true) },
                    onChanged = { applyVisualTheme() }
                )
                8 -> openCatOptions()
                2 -> openThemesStudio()
                3 -> openEqualizer()
                4 -> openLibrary()
                5 -> {
                    val next = when (activeStageTab) {
                        StageTab.PLAYER -> StageTab.CARDS
                        StageTab.CARDS -> StageTab.CAT
                        StageTab.CAT -> StageTab.PLAYER
                    }
                    switchStageTab(next, animate = true)
                }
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
