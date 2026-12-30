package com.springmelody.musicplayer.data

import android.graphics.Color
import android.net.Uri
import com.springmelody.musicplayer.R

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "Music",
    val durationMs: Long = 0L,
    val uri: String,
    val artUri: String? = null,
    val artResId: Int = 0,
    val folder: String = "Built-in Studio",
    val year: Int = 2026,
    val dateAdded: Long = 0L,
    val sizeBytes: Long = 0L,
    val mimeType: String = "audio/mp4",
    val isBuiltIn: Boolean = false,
    val lyricsAsset: String? = null
) {
    val parsedUri: Uri get() = Uri.parse(uri)
}

data class Playlist(
    val id: String,
    val name: String,
    val songIds: MutableList<String> = mutableListOf()
)

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class AudioSpecs(
    val format: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: String,
    val sizeText: String,
    val durationText: String,
    val pathOrUri: String,
    val engineInfo: String
)

enum class RepeatMode { OFF, ALL, ONE }

enum class SortOrder(val label: String) {
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    ARTIST("Artist"),
    ALBUM("Album"),
    DURATION_DESC("Longest First"),
    DATE_NEW("Recently Added")
}

enum class CardLayoutMode(val label: String, val desc: String) {
    FLOATING_3D("3D Floating Glass", "Hero side cards & floating depth gallery"),
    CAROUSEL("Glass Carousel", "Smooth 3D horizontal arc swipe"),
    COVERFLOW("Coverflow Tilt", "Tilted mirror-depth album cards"),
    STACK_DECK("Card Stack Deck", "Layered card swipe deck"),
    ORBIT_RING("Orbit Ring", "Orbital perspective floating cards")
}

enum class ParticleMode(val label: String) {
    PETALS("Blossom Petals"),
    BOKEH("Soft Bokeh Orbs"),
    STARDUST("Magic Stardust"),
    AURORA_WAVES("Aurora Ribbons"),
    GLASS_RAIN("Glass Raindrops"),
    SHOOTING_STARS("Shooting Stars"),
    NONE("Clean / None")
}

enum class VisualizerMode(val label: String) {
    MIRROR_BARS("Mirrored Bars"),
    SMOOTH_WAVE("Smooth Wave"),
    DUAL_RIBBON("Dual Ribbon"),
    PULSE_DOTS("Glow Dots"),
    LED_MATRIX("LED Spectrum")
}

enum class HaloMode(val label: String) {
    PRISMATIC("Prismatic Glow"),
    BREATHING("Soft Breathe"),
    NEON_RING("Electric Ring"),
    MINIMAL("Minimal Glass")
}

enum class ArtShape(val label: String) {
    ROUNDED_SQUARE("Rounded Glass"),
    CIRCLE("Circle Glow"),
    VINYL_DISC("Spinning Vinyl")
}

enum class CatDanceMode(val label: String) {
    FLOATING("Floating Cat"),
    STAGE("Center Stage"),
    OFF("Off")
}

enum class CatDanceStyle(val label: String, val desc: String) {
    HIP_HOP("Hip-Hop Groove", "Smooth side-step, bounce & all 4 poses"),
    BEAT_DROP("Beat Drop Jump", "High-energy jumps & bass squash-stretch"),
    CHILL_VIBE("Chill Vibe Sway", "Gentle relaxed sway & head bob"),
    PARTY_SPIN("Party Flip & Spark", "Playful mirror flips & extra music notes"),
    ORIGINAL_PHOTO("Original Photo", "Exact original cat photo bouncing to the beat")
}

enum class LiveTheme(
    val id: String,
    val label: String,
    val bgResId: Int,
    val bgTopColor: Int,
    val bgMidColor: Int,
    val bgBottomColor: Int,
    val defaultAccent: Int,
    val secondaryAccent: Int,
    val glassTint: Int
) {
    SPRING_BLOSSOM(
        "spring_blossom", "Spring Blossom",
        R.drawable.bg_spring_stage,
        Color.parseColor("#28362D"),
        Color.parseColor("#1B2822"),
        Color.parseColor("#101815"),
        Color.parseColor("#88E8FF"),
        Color.parseColor("#FFA6C9"),
        Color.parseColor("#FFFFFF")
    ),
    MIDNIGHT_AURORA(
        "midnight_aurora", "Midnight Aurora",
        0,
        Color.parseColor("#0A1F2E"),
        Color.parseColor("#0E2D3A"),
        Color.parseColor("#09111E"),
        Color.parseColor("#54F7D8"),
        Color.parseColor("#9B82FF"),
        Color.parseColor("#D8F8FF")
    ),
    ROSE_VELVET(
        "rose_velvet", "Rose Gold Velvet",
        0,
        Color.parseColor("#341826"),
        Color.parseColor("#241120"),
        Color.parseColor("#110A14"),
        Color.parseColor("#FF9AC2"),
        Color.parseColor("#FFD29D"),
        Color.parseColor("#FFE8F1")
    ),
    OCEAN_CRYSTAL(
        "ocean_crystal", "Ocean Crystal",
        0,
        Color.parseColor("#0A2A3B"),
        Color.parseColor("#0E3C4C"),
        Color.parseColor("#061722"),
        Color.parseColor("#5CE1FF"),
        Color.parseColor("#6BFFB8"),
        Color.parseColor("#E0F9FF")
    ),
    CYBER_NEON(
        "cyber_neon", "Cyberpunk Neon",
        0,
        Color.parseColor("#1B0F38"),
        Color.parseColor("#2B1142"),
        Color.parseColor("#0B0A1A"),
        Color.parseColor("#FF5CD6"),
        Color.parseColor("#38F2FF"),
        Color.parseColor("#F5E2FF")
    ),
    GOLDEN_AMBER(
        "golden_amber", "Golden Amber",
        0,
        Color.parseColor("#2E1F0F"),
        Color.parseColor("#24180E"),
        Color.parseColor("#120C08"),
        Color.parseColor("#FFD26A"),
        Color.parseColor("#FF8F66"),
        Color.parseColor("#FFF4DF")
    ),
    PURE_GLASS(
        "pure_glass", "Pure Clear Glass",
        R.drawable.bg_spring_blur,
        Color.parseColor("#1E2428"),
        Color.parseColor("#161C20"),
        Color.parseColor("#0C1013"),
        Color.parseColor("#FFFFFF"),
        Color.parseColor("#AEE6FF"),
        Color.parseColor("#FFFFFF")
    ),
    ADAPTIVE_ART(
        "adaptive_art", "Adaptive Album Art",
        0,
        Color.parseColor("#1E2A30"),
        Color.parseColor("#141E24"),
        Color.parseColor("#0C1216"),
        Color.parseColor("#88E8FF"),
        Color.parseColor("#FFC4D6"),
        Color.parseColor("#FFFFFF")
    );

    companion object {
        fun fromId(id: String?): LiveTheme = values().firstOrNull { it.id == id } ?: SPRING_BLOSSOM
    }
}

data class EqPreset(
    val id: String,
    val name: String,
    val bandsDb: FloatArray, // 10 bands: 31,62,125,250,500,1k,2k,4k,8k,16k (-12..+12 dB)
    val bassBoost: Int,      // 0..1000
    val virtualizer: Int,    // 0..1000
    val loudness: Int        // 0..1000
) {
    override fun equals(other: Any?): Boolean = other is EqPreset && id == other.id
    override fun hashCode(): Int = id.hashCode()
}

object EqPresets {
    val FREQ_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    val ALL = listOf(
        EqPreset("hires_crystal", "Hi-Res Crystal", floatArrayOf(2.5f, 3.0f, 1.5f, 0.0f, 0.0f, 1.0f, 2.5f, 3.5f, 4.0f, 3.5f), 260, 420, 180),
        EqPreset("flat", "Pure Studio Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0, 0, 0),
        EqPreset("deep_bass", "Deep Bass", floatArrayOf(7.5f, 6.5f, 5.0f, 2.0f, 0.0f, 0.0f, 1.0f, 1.5f, 2.0f, 1.5f), 780, 350, 260),
        EqPreset("vocal_clarity", "Vocal Clarity", floatArrayOf(-1.5f, -1.0f, 0.0f, 1.5f, 3.0f, 4.5f, 4.0f, 2.5f, 1.5f, 0.5f), 120, 260, 200),
        EqPreset("dolby_wide", "3D Surround", floatArrayOf(3.0f, 2.5f, 1.0f, 0.0f, 0.5f, 1.5f, 2.5f, 3.5f, 4.5f, 4.0f), 420, 920, 220),
        EqPreset("bollywood", "Bollywood Pop", floatArrayOf(4.5f, 4.0f, 2.5f, 0.5f, 1.0f, 2.0f, 3.0f, 3.5f, 3.0f, 2.5f), 520, 480, 240),
        EqPreset("warm_vinyl", "Warm Vinyl", floatArrayOf(3.5f, 3.0f, 2.5f, 1.5f, 1.0f, 0.0f, -0.5f, -1.0f, -1.5f, -2.0f), 340, 200, 150),
        EqPreset("classical", "Classical Hall", floatArrayOf(1.5f, 1.0f, 0.0f, 0.5f, 0.0f, 0.5f, 1.5f, 2.5f, 3.0f, 2.5f), 100, 620, 100),
        EqPreset("rock", "Rock Live", floatArrayOf(4.5f, 3.5f, 2.0f, 0.5f, -1.0f, 0.5f, 2.5f, 4.0f, 4.5f, 3.5f), 420, 500, 200),
        EqPreset("electronic", "EDM Club", floatArrayOf(6.5f, 5.5f, 3.5f, 0.5f, -1.0f, 1.0f, 2.5f, 4.0f, 5.0f, 4.5f), 700, 680, 280),
        EqPreset("lofi", "Lo-Fi Chill", floatArrayOf(4.0f, 3.5f, 2.5f, 1.5f, 0.5f, -1.0f, -2.0f, -2.5f, -3.0f, -3.5f), 360, 400, 100)
    )

    val REVERB_NAMES = listOf("Off", "Small Room", "Medium Room", "Large Hall", "Studio Plate", "Grand Arena")
}

object AccentColors {
    val PRESETS = listOf(
        0xFF88E8FF.toInt() to "Spring Cyan",
        0xFFFF9AC2.toInt() to "Blossom Pink",
        0xFFFFD26A.toInt() to "Warm Gold",
        0xFFA78BFA.toInt() to "Aurora Violet",
        0xFF5CE6B0.toInt() to "Mint Emerald",
        0xFFFF8F70.toInt() to "Sunset Coral",
        0xFF5DA9FF.toInt() to "Electric Blue",
        0xFFFFFFFF.toInt() to "Pure Glass"
    )
}
