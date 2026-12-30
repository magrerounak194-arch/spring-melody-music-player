package com.springmelody.musicplayer.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.springmelody.musicplayer.R
import java.io.File
import java.util.Locale

object MusicRepository {

    fun getBuiltInSongs(context: Context): List<Song> {
        val pkg = context.packageName
        return listOf(
            Song(
                id = "builtin_spring",
                title = "Melody of Springtime",
                artist = "Anoop & Priya",
                album = "Spring Serenade",
                genre = "Instrumental Romance",
                durationMs = 52200L,
                uri = "android.resource://$pkg/${R.raw.track_spring_melody}",
                artResId = R.drawable.cover_spring_couple,
                folder = "Spring Serenade",
                year = 2026,
                mimeType = "audio/mp4",
                isBuiltIn = true,
                lyricsAsset = "lyrics/track_spring_melody.lrc"
            ),
            Song(
                id = "builtin_sunset",
                title = "Sunset Embrace",
                artist = "Golden Horizon",
                album = "Evening Breeze",
                genre = "Ambient Flute",
                durationMs = 56300L,
                uri = "android.resource://$pkg/${R.raw.track_sunset_embrace}",
                artResId = R.drawable.cover_sunset_embrace,
                folder = "Spring Serenade",
                year = 2026,
                mimeType = "audio/mp4",
                isBuiltIn = true,
                lyricsAsset = "lyrics/track_sunset_embrace.lrc"
            ),
            Song(
                id = "builtin_lanterns",
                title = "Royal Lanterns",
                artist = "Courtyard Strings",
                album = "Palace Evenings",
                genre = "Acoustic Fusion",
                durationMs = 48700L,
                uri = "android.resource://$pkg/${R.raw.track_royal_lanterns}",
                artResId = R.drawable.cover_royal_lanterns,
                folder = "Spring Serenade",
                year = 2026,
                mimeType = "audio/mp4",
                isBuiltIn = true,
                lyricsAsset = "lyrics/track_royal_lanterns.lrc"
            ),
            Song(
                id = "builtin_starlight",
                title = "Starlight Lake",
                artist = "Aurora Echoes",
                album = "Northern Mirror",
                genre = "Chillout Ambient",
                durationMs = 59500L,
                uri = "android.resource://$pkg/${R.raw.track_starlight_lake}",
                artResId = R.drawable.cover_starlight_lake,
                folder = "Spring Serenade",
                year = 2026,
                mimeType = "audio/mp4",
                isBuiltIn = true,
                lyricsAsset = "lyrics/track_starlight_lake.lrc"
            ),
            Song(
                id = "builtin_piano",
                title = "Blossom Piano",
                artist = "Ivory Morning",
                album = "White Petals",
                genre = "Solo Grand Piano",
                durationMs = 53500L,
                uri = "android.resource://$pkg/${R.raw.track_blossom_piano}",
                artResId = R.drawable.cover_blossom_piano,
                folder = "Spring Serenade",
                year = 2026,
                mimeType = "audio/mp4",
                isBuiltIn = true,
                lyricsAsset = "lyrics/track_blossom_piano.lrc"
            ),
            Song(
                id = "builtin_rain",
                title = "Velvet Rain",
                artist = "Midnight Glass",
                album = "City Reflections",
                genre = "Lo-Fi Lounge",
                durationMs = 54900L,
                uri = "android.resource://$pkg/${R.raw.track_velvet_rain}",
                artResId = R.drawable.cover_velvet_rain,
                folder = "Spring Serenade",
                year = 2026,
                mimeType = "audio/mp4",
                isBuiltIn = true,
                lyricsAsset = "lyrics/track_velvet_rain.lrc"
            )
        )
    }

    fun scanAllSongs(context: Context): List<Song> {
        val result = mutableListOf<Song>()
        val builtIns = getBuiltInSongs(context)
        if (PlayerPreferences.showBuiltInTracks) {
            result.addAll(builtIns)
        }

        val minDurationMs = PlayerPreferences.minDurationSec * 1000L
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.IS_MUSIC
        )

        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minDurationMs.toString())

        val deviceSongs = mutableListOf<Song>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val musicCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_MUSIC)

                val artBase = Uri.parse("content://media/external/audio/albumart")
                while (cursor.moveToNext()) {
                    val isMusic = cursor.getInt(musicCol)
                    val path = cursor.getString(dataCol) ?: ""
                    // Include audio files marked as music or known audio extensions (skip call recordings / ringtones)
                    val lower = path.lowercase(Locale.ROOT)
                    val looksAudio = isMusic != 0 ||
                        lower.endsWith(".mp3") || lower.endsWith(".flac") ||
                        lower.endsWith(".m4a") || lower.endsWith(".wav") ||
                        lower.endsWith(".aac") || lower.endsWith(".ogg") ||
                        lower.endsWith(".opus")
                    if (!looksAudio) continue
                    if (lower.contains("/ringtones/") || lower.contains("/notifications/") || lower.contains("/alarms/")) {
                        if (cursor.getLong(durCol) < 35000L) continue
                    }

                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val albumId = cursor.getLong(albumIdCol)
                    val artUri = ContentUris.withAppendedId(artBase, albumId).toString()
                    val folder = runCatching { File(path).parentFile?.name ?: "Music" }.getOrDefault("Music")
                    val rawTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: File(path).nameWithoutExtension.ifBlank { "Track $mediaId" }
                    val rawArtist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Unknown Artist"
                    val rawAlbum = cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: folder

                    deviceSongs.add(
                        Song(
                            id = "media_$mediaId",
                            title = rawTitle,
                            artist = rawArtist,
                            album = rawAlbum,
                            genre = "Device Audio",
                            durationMs = cursor.getLong(durCol),
                            uri = contentUri.toString(),
                            artUri = artUri,
                            artResId = 0,
                            folder = folder,
                            year = cursor.getInt(yearCol),
                            dateAdded = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            mimeType = cursor.getString(mimeCol) ?: "audio/*",
                            isBuiltIn = false
                        )
                    )
                }
            }
        }

        val sortedDevice = sortSongs(deviceSongs, PlayerPreferences.sortOrder)
        if (!PlayerPreferences.showBuiltInTracks && sortedDevice.isEmpty()) {
            // Ensure player is never completely empty out of the box
            return builtIns
        }
        result.addAll(sortedDevice)
        return result
    }

    fun sortSongs(list: List<Song>, order: SortOrder): List<Song> = when (order) {
        SortOrder.TITLE_ASC -> list.sortedBy { it.title.lowercase(Locale.ROOT) }
        SortOrder.TITLE_DESC -> list.sortedByDescending { it.title.lowercase(Locale.ROOT) }
        SortOrder.ARTIST -> list.sortedBy { it.artist.lowercase(Locale.ROOT) }
        SortOrder.ALBUM -> list.sortedBy { it.album.lowercase(Locale.ROOT) }
        SortOrder.DURATION_DESC -> list.sortedByDescending { it.durationMs }
        SortOrder.DATE_NEW -> list.sortedByDescending { it.dateAdded }
    }

    fun createSongFromUri(context: Context, uri: Uri): Song {
        val mmr = MediaMetadataRetriever()
        var title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Audio Track"
        var artist = "Local File"
        var album = "Imported Audio"
        var duration = 0L
        var mime = context.contentResolver.getType(uri) ?: "audio/*"
        runCatching {
            mmr.setDataSource(context, uri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { artist = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let { album = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { duration = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { mime = it }
        }
        runCatching { mmr.release() }
        return Song(
            id = "uri_${uri.toString().hashCode()}",
            title = title,
            artist = artist,
            album = album,
            genre = "Imported",
            durationMs = duration,
            uri = uri.toString(),
            artResId = R.drawable.cover_spring_couple,
            folder = "Imported",
            mimeType = mime,
            isBuiltIn = false
        )
    }

    fun loadLyrics(context: Context, song: Song): List<LyricLine> {
        // 1. Custom saved lyrics
        PlayerPreferences.getCustomLyrics(song.id)?.takeIf { it.isNotBlank() }?.let {
            return parseLrc(it)
        }
        // 2. Built-in asset lyrics
        if (PlayerPreferences.autoLoadLyrics && song.lyricsAsset != null) {
            runCatching {
                context.assets.open(song.lyricsAsset).bufferedReader().use { r ->
                    val parsed = parseLrc(r.readText())
                    if (parsed.isNotEmpty()) return parsed
                }
            }
        }
        // 3. Default graceful lyrics prompt
        return listOf(
            LyricLine(0L, "♪ ${song.title} ♪"),
            LyricLine(4000L, song.artist),
            LyricLine(9000L, "Enjoy crystal-clear studio playback"),
            LyricLine(15000L, "Tap Edit below to add or import synced .LRC lyrics")
        )
    }

    fun parseLrc(raw: String): List<LyricLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]\s*(.*)""")
        val timed = mutableListOf<LyricLine>()
        val untimed = mutableListOf<String>()
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val m = regex.matchEntire(trimmed)
            if (m != null) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val txt = m.groupValues[4].trim()
                if (txt.isNotEmpty()) timed.add(LyricLine(min * 60_000 + sec * 1000 + ms, txt))
            } else if (!trimmed.startsWith("[")) {
                untimed.add(trimmed)
            }
        }
        if (timed.isNotEmpty()) return timed.sortedBy { it.timeMs }
        return untimed.mapIndexed { idx, txt -> LyricLine(idx * 4500L, txt) }
    }

    fun readAudioSpecs(context: Context, song: Song, engineStatus: String): AudioSpecs {
        val mmr = MediaMetadataRetriever()
        var bitrate = 160
        var sampleRate = 44100
        var channels = "Stereo (2.0)"
        var mime = song.mimeType
        var sizeBytes = song.sizeBytes
        runCatching {
            mmr.setDataSource(context, song.parsedUri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let {
                bitrate = (it / 1000).coerceAtLeast(1)
            }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let {
                sampleRate = it
            }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { mime = it }
        }
        runCatching { mmr.release() }
        val fmt = when {
            mime.contains("flac", true) -> "FLAC Lossless"
            mime.contains("wav", true) -> "WAV PCM"
            mime.contains("mpeg", true) || mime.contains("mp3", true) -> "MP3"
            mime.contains("mp4", true) || mime.contains("aac", true) -> "AAC-LC / M4A"
            mime.contains("ogg", true) -> "OGG Vorbis"
            mime.contains("opus", true) -> "OPUS"
            else -> mime.substringAfter('/').uppercase(Locale.ROOT)
        }
        val sizeStr = if (sizeBytes > 0) {
            String.format(Locale.US, "%.2f MB", sizeBytes / (1024f * 1024f))
        } else if (song.isBuiltIn) {
            "~1.05 MB (HD Studio)"
        } else "Local Stream"
        return AudioSpecs(
            format = fmt,
            bitrateKbps = bitrate,
            sampleRateHz = sampleRate,
            channels = channels,
            sizeText = sizeStr,
            durationText = formatMs(song.durationMs),
            pathOrUri = if (song.isBuiltIn) "Built-in Stereo Asset (${song.album})" else song.uri,
            engineInfo = engineStatus
        )
    }

    fun formatMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.US, "%d:%02d", min, sec)
    }
}
