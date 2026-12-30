package com.springmelody.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object PlayerPreferences {
    private const val PREF_NAME = "spring_melody_prefs"
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun check() = ::prefs.isInitialized

    // --- Theme & Glass Visuals ---
    var liveThemeId: String
        get() = prefs.getString("live_theme_id", LiveTheme.SPRING_BLOSSOM.id) ?: LiveTheme.SPRING_BLOSSOM.id
        set(v) = prefs.edit().putString("live_theme_id", v).apply()

    var accentColor: Int
        get() = prefs.getInt("accent_color", LiveTheme.SPRING_BLOSSOM.defaultAccent)
        set(v) = prefs.edit().putInt("accent_color", v).apply()

    var useCustomAccent: Boolean
        get() = prefs.getBoolean("use_custom_accent", false)
        set(v) = prefs.edit().putBoolean("use_custom_accent", v).apply()

    var customBgUri: String?
        get() = prefs.getString("custom_bg_uri", null)
        set(v) = prefs.edit().putString("custom_bg_uri", v).apply()

    var blurBackgroundInPlayer: Boolean
        get() = prefs.getBoolean("blur_bg_player", true)
        set(v) = prefs.edit().putBoolean("blur_bg_player", v).apply()

    var blurBackgroundInCards: Boolean
        get() = prefs.getBoolean("blur_bg_cards", false)
        set(v) = prefs.edit().putBoolean("blur_bg_cards", v).apply()

    var glassOpacity: Int // 10..90
        get() = prefs.getInt("glass_opacity", 30)
        set(v) = prefs.edit().putInt("glass_opacity", v.coerceIn(5, 90)).apply()

    var glassBorderGlow: Int // 0..100
        get() = prefs.getInt("glass_border_glow", 62)
        set(v) = prefs.edit().putInt("glass_border_glow", v.coerceIn(0, 100)).apply()

    var cardCornerRadiusDp: Int // 12..40
        get() = prefs.getInt("card_corner_dp", 24)
        set(v) = prefs.edit().putInt("card_corner_dp", v.coerceIn(8, 40)).apply()

    var backgroundDim: Int // 0..80
        get() = prefs.getInt("background_dim", 26)
        set(v) = prefs.edit().putInt("background_dim", v.coerceIn(0, 80)).apply()

    // --- Animations & Modes ---
    var startInCardsMode: Boolean
        get() = prefs.getBoolean("start_in_cards_mode", false)
        set(v) = prefs.edit().putBoolean("start_in_cards_mode", v).apply()

    var cardLayoutMode: CardLayoutMode
        get() = runCatching { CardLayoutMode.valueOf(prefs.getString("card_layout", CardLayoutMode.FLOATING_3D.name)!!) }.getOrDefault(CardLayoutMode.FLOATING_3D)
        set(v) = prefs.edit().putString("card_layout", v.name).apply()

    var particleMode: ParticleMode
        get() = runCatching { ParticleMode.valueOf(prefs.getString("particle_mode", ParticleMode.PETALS.name)!!) }.getOrDefault(ParticleMode.PETALS)
        set(v) = prefs.edit().putString("particle_mode", v.name).apply()

    var visualizerMode: VisualizerMode
        get() = runCatching { VisualizerMode.valueOf(prefs.getString("visualizer_mode", VisualizerMode.MIRROR_BARS.name)!!) }.getOrDefault(VisualizerMode.MIRROR_BARS)
        set(v) = prefs.edit().putString("visualizer_mode", v.name).apply()

    var haloMode: HaloMode
        get() = runCatching { HaloMode.valueOf(prefs.getString("halo_mode", HaloMode.PRISMATIC.name)!!) }.getOrDefault(HaloMode.PRISMATIC)
        set(v) = prefs.edit().putString("halo_mode", v.name).apply()

    var artShape: ArtShape
        get() = runCatching { ArtShape.valueOf(prefs.getString("art_shape", ArtShape.ROUNDED_SQUARE.name)!!) }.getOrDefault(ArtShape.ROUNDED_SQUARE)
        set(v) = prefs.edit().putString("art_shape", v.name).apply()

    var motionSpeed: Int // 20..200 (%)
        get() = prefs.getInt("motion_speed", 100)
        set(v) = prefs.edit().putInt("motion_speed", v.coerceIn(0, 200)).apply()

    var particleIntensity: Int // 10..150
        get() = prefs.getInt("particle_intensity", 85)
        set(v) = prefs.edit().putInt("particle_intensity", v.coerceIn(10, 150)).apply()

    var gyroParallax: Boolean
        get() = prefs.getBoolean("gyro_parallax", true)
        set(v) = prefs.edit().putBoolean("gyro_parallax", v).apply()

    var visualizerSensitivity: Int // 30..200
        get() = prefs.getInt("viz_sensitivity", 115)
        set(v) = prefs.edit().putInt("viz_sensitivity", v.coerceIn(30, 200)).apply()

    var animationsEnabled: Boolean
        get() = prefs.getBoolean("animations_enabled", true)
        set(v) = prefs.edit().putBoolean("animations_enabled", v).apply()

    var showAlbumArtGlow: Boolean
        get() = prefs.getBoolean("show_art_glow", true)
        set(v) = prefs.edit().putBoolean("show_art_glow", v).apply()

    // --- Dancing Cat Companion ---
    var catDanceMode: CatDanceMode
        get() = runCatching { CatDanceMode.valueOf(prefs.getString("cat_dance_mode", CatDanceMode.FLOATING.name)!!) }.getOrDefault(CatDanceMode.FLOATING)
        set(v) = prefs.edit().putString("cat_dance_mode", v.name).apply()

    var catDanceStyle: CatDanceStyle
        get() = runCatching { CatDanceStyle.valueOf(prefs.getString("cat_dance_style", CatDanceStyle.HIP_HOP.name)!!) }.getOrDefault(CatDanceStyle.HIP_HOP)
        set(v) = prefs.edit().putString("cat_dance_style", v.name).apply()

    var catSizePercent: Int // 60..160
        get() = prefs.getInt("cat_size_pct", 100)
        set(v) = prefs.edit().putInt("cat_size_pct", v.coerceIn(60, 160)).apply()

    var catShowNotes: Boolean
        get() = prefs.getBoolean("cat_show_notes", true)
        set(v) = prefs.edit().putBoolean("cat_show_notes", v).apply()

    var catShowGlowRing: Boolean
        get() = prefs.getBoolean("cat_show_glow_ring", true)
        set(v) = prefs.edit().putBoolean("cat_show_glow_ring", v).apply()

    var catPosXFraction: Float
        get() = prefs.getFloat("cat_pos_x", 0.78f)
        set(v) = prefs.edit().putFloat("cat_pos_x", v.coerceIn(0.05f, 0.95f)).apply()

    var catPosYFraction: Float
        get() = prefs.getFloat("cat_pos_y", 0.50f)
        set(v) = prefs.edit().putFloat("cat_pos_y", v.coerceIn(0.12f, 0.85f)).apply()

    // --- Studio Audio Engine ---
    var eqEnabled: Boolean
        get() = prefs.getBoolean("eq_enabled", true)
        set(v) = prefs.edit().putBoolean("eq_enabled", v).apply()

    var eqPresetId: String
        get() = prefs.getString("eq_preset_id", "hires_crystal") ?: "hires_crystal"
        set(v) = prefs.edit().putString("eq_preset_id", v).apply()

    fun getEqBandsDb(): FloatArray {
        val raw = prefs.getString("eq_bands_db", null)
        if (raw != null) {
            val parts = raw.split(",")
            if (parts.size == 10) {
                return FloatArray(10) { parts[it].toFloatOrNull() ?: 0f }
            }
        }
        return EqPresets.ALL.first().bandsDb.copyOf()
    }

    fun setEqBandsDb(bands: FloatArray) {
        prefs.edit().putString("eq_bands_db", bands.joinToString(",")).apply()
    }

    var bassBoost: Int // 0..1000
        get() = prefs.getInt("bass_boost", 260)
        set(v) = prefs.edit().putInt("bass_boost", v.coerceIn(0, 1000)).apply()

    var virtualizer: Int // 0..1000
        get() = prefs.getInt("virtualizer", 420)
        set(v) = prefs.edit().putInt("virtualizer", v.coerceIn(0, 1000)).apply()

    var loudnessGain: Int // 0..1000
        get() = prefs.getInt("loudness_gain", 180)
        set(v) = prefs.edit().putInt("loudness_gain", v.coerceIn(0, 1000)).apply()

    var reverbPreset: Int // 0..5
        get() = prefs.getInt("reverb_preset", 0)
        set(v) = prefs.edit().putInt("reverb_preset", v.coerceIn(0, 5)).apply()

    var crystalLimiterEnabled: Boolean
        get() = prefs.getBoolean("crystal_limiter", true)
        set(v) = prefs.edit().putBoolean("crystal_limiter", v).apply()

    var crossfadeSec: Int // 0..12
        get() = prefs.getInt("crossfade_sec", 2)
        set(v) = prefs.edit().putInt("crossfade_sec", v.coerceIn(0, 12)).apply()

    var gaplessPlayback: Boolean
        get() = prefs.getBoolean("gapless_playback", true)
        set(v) = prefs.edit().putBoolean("gapless_playback", v).apply()

    var playbackSpeed: Float // 0.5..2.0
        get() = prefs.getFloat("playback_speed", 1.0f)
        set(v) = prefs.edit().putFloat("playback_speed", v.coerceIn(0.5f, 2.0f)).apply()

    var playbackPitch: Float // 0.5..2.0
        get() = prefs.getFloat("playback_pitch", 1.0f)
        set(v) = prefs.edit().putFloat("playback_pitch", v.coerceIn(0.5f, 2.0f)).apply()

    var stereoBalance: Float // -1.0..1.0
        get() = prefs.getFloat("stereo_balance", 0f)
        set(v) = prefs.edit().putFloat("stereo_balance", v.coerceIn(-1f, 1f)).apply()

    var appVolumeBoost: Float // 0.2..1.0
        get() = prefs.getFloat("app_volume", 1.0f)
        set(v) = prefs.edit().putFloat("app_volume", v.coerceIn(0.0f, 1.0f)).apply()

    var normalizeAudio: Boolean
        get() = prefs.getBoolean("normalize_audio", true)
        set(v) = prefs.edit().putBoolean("normalize_audio", v).apply()

    // --- Playback & Controls ---
    var shuffleEnabled: Boolean
        get() = prefs.getBoolean("shuffle_enabled", false)
        set(v) = prefs.edit().putBoolean("shuffle_enabled", v).apply()

    var repeatMode: RepeatMode
        get() = runCatching { RepeatMode.valueOf(prefs.getString("repeat_mode", RepeatMode.ALL.name)!!) }.getOrDefault(RepeatMode.ALL)
        set(v) = prefs.edit().putString("repeat_mode", v.name).apply()

    var lastSongId: String?
        get() = prefs.getString("last_song_id", null)
        set(v) = prefs.edit().putString("last_song_id", v).apply()

    var lastPositionMs: Long
        get() = prefs.getLong("last_pos_ms", 0L)
        set(v) = prefs.edit().putLong("last_pos_ms", v).apply()

    var pauseOnUnplug: Boolean
        get() = prefs.getBoolean("pause_on_unplug", true)
        set(v) = prefs.edit().putBoolean("pause_on_unplug", v).apply()

    var duckOnNotification: Boolean
        get() = prefs.getBoolean("duck_on_notif", true)
        set(v) = prefs.edit().putBoolean("duck_on_notif", v).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean("keep_screen_on", false)
        set(v) = prefs.edit().putBoolean("keep_screen_on", v).apply()

    var hapticFeedback: Boolean
        get() = prefs.getBoolean("haptic_feedback", true)
        set(v) = prefs.edit().putBoolean("haptic_feedback", v).apply()

    var doubleTapSeekSec: Int
        get() = prefs.getInt("double_tap_seek_sec", 10)
        set(v) = prefs.edit().putInt("double_tap_seek_sec", v.coerceIn(5, 30)).apply()

    var sleepFadeOut: Boolean
        get() = prefs.getBoolean("sleep_fade_out", true)
        set(v) = prefs.edit().putBoolean("sleep_fade_out", v).apply()

    var swipeChangesSong: Boolean
        get() = prefs.getBoolean("swipe_changes_song", true)
        set(v) = prefs.edit().putBoolean("swipe_changes_song", v).apply()

    var autoLoadLyrics: Boolean
        get() = prefs.getBoolean("auto_load_lyrics", true)
        set(v) = prefs.edit().putBoolean("auto_load_lyrics", v).apply()

    // --- Library & Filtering ---
    var minDurationSec: Int
        get() = prefs.getInt("min_duration_sec", 10)
        set(v) = prefs.edit().putInt("min_duration_sec", v.coerceIn(0, 120)).apply()

    var showBuiltInTracks: Boolean
        get() = prefs.getBoolean("show_builtin_tracks", true)
        set(v) = prefs.edit().putBoolean("show_builtin_tracks", v).apply()

    var sortOrder: SortOrder
        get() = runCatching { SortOrder.valueOf(prefs.getString("sort_order", SortOrder.TITLE_ASC.name)!!) }.getOrDefault(SortOrder.TITLE_ASC)
        set(v) = prefs.edit().putString("sort_order", v.name).apply()

    // --- Favorites, Recent, Playlists, Custom Lyrics ---
    fun getFavorites(): MutableSet<String> =
        prefs.getStringSet("favorites", emptySet())?.toMutableSet() ?: mutableSetOf()

    fun toggleFavorite(songId: String): Boolean {
        val set = getFavorites()
        val nowFav = if (set.contains(songId)) { set.remove(songId); false } else { set.add(songId); true }
        prefs.edit().putStringSet("favorites", set).apply()
        return nowFav
    }

    fun isFavorite(songId: String): Boolean =
        prefs.getStringSet("favorites", emptySet())?.contains(songId) == true

    fun addRecentlyPlayed(songId: String) {
        val arr = JSONArray(prefs.getString("recent_ids", "[]"))
        val list = mutableListOf(songId)
        for (i in 0 until arr.length()) {
            val id = arr.optString(i)
            if (id.isNotEmpty() && id != songId && list.size < 40) list.add(id)
        }
        prefs.edit().putString("recent_ids", JSONArray(list).toString()).apply()
        // Increment play count
        val counts = JSONObject(prefs.getString("play_counts", "{}") ?: "{}")
        counts.put(songId, counts.optInt(songId, 0) + 1)
        prefs.edit().putString("play_counts", counts.toString()).apply()
    }

    fun getRecentlyPlayedIds(): List<String> {
        val arr = JSONArray(prefs.getString("recent_ids", "[]"))
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotEmpty() } }
    }

    fun getPlayCount(songId: String): Int {
        val counts = JSONObject(prefs.getString("play_counts", "{}") ?: "{}")
        return counts.optInt(songId, 0)
    }

    fun getPlaylists(): MutableList<Playlist> {
        val raw = prefs.getString("playlists_json", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val list = mutableListOf<Playlist>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val idsArr = obj.optJSONArray("songIds") ?: JSONArray()
            val ids = mutableListOf<String>()
            for (j in 0 until idsArr.length()) ids.add(idsArr.optString(j))
            list.add(Playlist(obj.optString("id"), obj.optString("name"), ids))
        }
        return list
    }

    fun savePlaylists(list: List<Playlist>) {
        val arr = JSONArray()
        for (p in list) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("songIds", JSONArray(p.songIds))
            arr.put(obj)
        }
        prefs.edit().putString("playlists_json", arr.toString()).apply()
    }

    fun getCustomLyrics(songId: String): String? = prefs.getString("lyrics_$songId", null)

    fun saveCustomLyrics(songId: String, text: String?) {
        if (text.isNullOrBlank()) prefs.edit().remove("lyrics_$songId").apply()
        else prefs.edit().putString("lyrics_$songId", text).apply()
    }

    fun exportBackupJson(): String {
        val obj = JSONObject()
        prefs.all.forEach { (k, v) ->
            when (v) {
                is Set<*> -> obj.put(k, JSONArray(v.toList()))
                else -> obj.put(k, v)
            }
        }
        return obj.toString(2)
    }

    fun importBackupJson(json: String): Boolean = runCatching {
        val obj = JSONObject(json)
        val ed = prefs.edit()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            when (val v = obj.get(k)) {
                is Boolean -> ed.putBoolean(k, v)
                is Int -> ed.putInt(k, v)
                is Long -> ed.putLong(k, v)
                is Double -> ed.putFloat(k, v.toFloat())
                is String -> ed.putString(k, v)
                is JSONArray -> {
                    if (k == "favorites") {
                        val set = mutableSetOf<String>()
                        for (i in 0 until v.length()) set.add(v.optString(i))
                        ed.putStringSet(k, set)
                    } else {
                        ed.putString(k, v.toString())
                    }
                }
            }
        }
        ed.apply()
        true
    }.getOrDefault(false)
}
