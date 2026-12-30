package com.springmelody.musicplayer.ui.sheets

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.springmelody.musicplayer.audio.PlayerController
import com.springmelody.musicplayer.data.MusicRepository
import com.springmelody.musicplayer.data.PlayerPreferences
import com.springmelody.musicplayer.data.Playlist
import com.springmelody.musicplayer.data.Song
import com.springmelody.musicplayer.data.SortOrder
import com.springmelody.musicplayer.ui.views.BitmapLoader
import java.util.UUID

object LibrarySheet {

    private enum class Tab(val label: String) {
        SONGS("All Songs"),
        FAVS("Favorites"),
        ALBUMS("Albums"),
        ARTISTS("Artists"),
        FOLDERS("Folders"),
        PLAYLISTS("Playlists"),
        RECENT("Recent")
    }

    fun show(
        context: Context,
        onPickAudioFile: () -> Unit,
        onRescanDevice: () -> Unit,
        onPlayedSong: () -> Unit
    ) {
        val svc = PlayerController.service ?: return
        var activeTab = Tab.SONGS
        var searchQuery = ""
        var selectedGroupTitle: String? = null
        var selectedGroupSongs: List<Song>? = null

        val (dialog, body) = GlassSheetFactory.create(
            context, "Music Library", "${svc.getAllSongs().size} tracks ready", maxHeightFraction = 0.90f
        )

        val listContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tabsHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Search input
        val searchBox = EditText(context).apply {
            hint = "Search songs, artists, albums, folders..."
            setHintTextColor(Color.argb(140, 235, 245, 255))
            setTextColor(Color.WHITE)
            textSize = 13.5f
            isSingleLine = true
            background = GradientDrawable().apply {
                setColor(Color.argb(46, 255, 255, 255))
                cornerRadius = GlassSheetFactory.dp(context, 16).toFloat()
                setStroke(GlassSheetFactory.dp(context, 1), Color.argb(55, 255, 255, 255))
            }
            setPadding(GlassSheetFactory.dp(context, 14), GlassSheetFactory.dp(context, 10), GlassSheetFactory.dp(context, 14), GlassSheetFactory.dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = GlassSheetFactory.dp(context, 10)
            }
        }
        body.addView(searchBox)
        body.addView(tabsHost)

        // Quick action bar: Rescan | Import Audio | Sort
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = GlassSheetFactory.dp(context, 10)
            }
        }
        fun smallAction(text: String, onClick: () -> Unit): TextView = TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 11.8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GlassSheetFactory.pillBg(context, false)
            setPadding(GlassSheetFactory.dp(context, 10), GlassSheetFactory.dp(context, 7), GlassSheetFactory.dp(context, 10), GlassSheetFactory.dp(context, 7))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = GlassSheetFactory.dp(context, 6)
            }
            setOnClickListener { onClick() }
        }
        actionsRow.addView(smallAction("⟳ Rescan") {
            onRescanDevice()
            Toast.makeText(context, "Scanning device music...", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        })
        actionsRow.addView(smallAction("+ Pick File") {
            dialog.dismiss()
            onPickAudioFile()
        })
        actionsRow.addView(smallAction("⇅ Sort") {
            val orders = SortOrder.values()
            AlertDialog.Builder(context)
                .setTitle("Sort Songs")
                .setItems(orders.map { it.label }.toTypedArray()) { _, which ->
                    PlayerPreferences.sortOrder = orders[which]
                    svc.refreshLibrary(keepCurrent = true)
                }
                .show()
        })
        body.addView(actionsRow)
        body.addView(listContainer)

        fun renderList() {
            tabsHost.removeAllViews()
            tabsHost.addView(
                GlassSheetFactory.chipRow(
                    context,
                    Tab.values().map { it.label to (it == activeTab) }
                ) { idx ->
                    activeTab = Tab.values()[idx]
                    selectedGroupTitle = null
                    selectedGroupSongs = null
                    renderList()
                }
            )

            listContainer.removeAllViews()
            val all = svc.getAllSongs()
            val q = searchQuery.trim().lowercase()
            fun filterSongs(src: List<Song>): List<Song> = if (q.isEmpty()) src else src.filter {
                it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) || it.folder.lowercase().contains(q)
            }

            if (selectedGroupSongs != null && selectedGroupTitle != null) {
                listContainer.addView(GlassSheetFactory.actionButton(context, "← Back to ${activeTab.label}") {
                    selectedGroupTitle = null
                    selectedGroupSongs = null
                    renderList()
                })
                listContainer.addView(GlassSheetFactory.sectionLabel(context, "$selectedGroupTitle (${selectedGroupSongs!!.size})"))
                val grp = filterSongs(selectedGroupSongs!!)
                grp.forEachIndexed { idx, song ->
                    listContainer.addView(buildSongRow(context, song, grp, idx, dialog, onPlayedSong))
                }
                return
            }

            when (activeTab) {
                Tab.SONGS -> {
                    val list = filterSongs(MusicRepository.sortSongs(all, PlayerPreferences.sortOrder))
                    if (list.isEmpty()) emptyHint(context, listContainer, "No matching songs found.")
                    list.forEachIndexed { idx, song ->
                        listContainer.addView(buildSongRow(context, song, list, idx, dialog, onPlayedSong))
                    }
                }
                Tab.FAVS -> {
                    val favIds = PlayerPreferences.getFavorites()
                    val list = filterSongs(all.filter { favIds.contains(it.id) })
                    if (list.isEmpty()) emptyHint(context, listContainer, "Tap ♥ on any song to save it to Favorites!")
                    list.forEachIndexed { idx, song ->
                        listContainer.addView(buildSongRow(context, song, list, idx, dialog, onPlayedSong))
                    }
                }
                Tab.RECENT -> {
                    val recentIds = PlayerPreferences.getRecentlyPlayedIds()
                    val byId = all.associateBy { it.id }
                    val list = filterSongs(recentIds.mapNotNull { byId[it] })
                    if (list.isEmpty()) emptyHint(context, listContainer, "Play some songs to see your history here.")
                    list.forEachIndexed { idx, song ->
                        listContainer.addView(buildSongRow(context, song, list, idx, dialog, onPlayedSong))
                    }
                }
                Tab.ALBUMS -> {
                    val groups = filterSongs(all).groupBy { it.album }.toSortedMap()
                    groups.forEach { (album, tracks) ->
                        listContainer.addView(buildGroupRow(context, album, "${tracks.size} tracks • ${tracks.first().artist}") {
                            selectedGroupTitle = album
                            selectedGroupSongs = tracks
                            renderList()
                        })
                    }
                }
                Tab.ARTISTS -> {
                    val groups = filterSongs(all).groupBy { it.artist }.toSortedMap()
                    groups.forEach { (artist, tracks) ->
                        listContainer.addView(buildGroupRow(context, artist, "${tracks.size} tracks") {
                            selectedGroupTitle = artist
                            selectedGroupSongs = tracks
                            renderList()
                        })
                    }
                }
                Tab.FOLDERS -> {
                    val groups = filterSongs(all).groupBy { it.folder }.toSortedMap()
                    groups.forEach { (folder, tracks) ->
                        listContainer.addView(buildGroupRow(context, "📁 $folder", "${tracks.size} tracks") {
                            selectedGroupTitle = folder
                            selectedGroupSongs = tracks
                            renderList()
                        })
                    }
                }
                Tab.PLAYLISTS -> {
                    listContainer.addView(GlassSheetFactory.actionButton(context, "+ Create New Playlist", primary = true) {
                        showCreatePlaylistDialog(context) { renderList() }
                    })
                    val playlists = PlayerPreferences.getPlaylists()
                    val byId = all.associateBy { it.id }
                    if (playlists.isEmpty()) emptyHint(context, listContainer, "No playlists yet. Tap Create New Playlist above!")
                    playlists.forEach { pl ->
                        val tracks = pl.songIds.mapNotNull { byId[it] }
                        listContainer.addView(buildGroupRow(context, "♪ ${pl.name}", "${tracks.size} tracks • Long press to delete", onLongClick = {
                            AlertDialog.Builder(context)
                                .setTitle("Delete playlist '${pl.name}'?")
                                .setPositiveButton("Delete") { _, _ ->
                                    val updated = PlayerPreferences.getPlaylists().filter { it.id != pl.id }
                                    PlayerPreferences.savePlaylists(updated)
                                    renderList()
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }) {
                            selectedGroupTitle = pl.name
                            selectedGroupSongs = tracks
                            renderList()
                        })
                    }
                }
            }
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) = Unit
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                searchQuery = s?.toString() ?: ""
                renderList()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        renderList()
        dialog.show()
    }

    fun showAddToPlaylistDialog(context: Context, song: Song) {
        val playlists = PlayerPreferences.getPlaylists()
        val names = (playlists.map { it.name } + "+ Create New Playlist").toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Add '${song.title}' to Playlist")
            .setItems(names) { _, which ->
                if (which == playlists.size) {
                    showCreatePlaylistDialog(context, song) {}
                } else {
                    val pl = playlists[which]
                    if (!pl.songIds.contains(song.id)) {
                        pl.songIds.add(song.id)
                        PlayerPreferences.savePlaylists(playlists)
                        Toast.makeText(context, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Already in ${pl.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showCreatePlaylistDialog(context: Context, initialSong: Song? = null, onCreated: () -> Unit) {
        val input = EditText(context).apply {
            hint = "Playlist name (e.g. Romantic Evening)"
            setPadding(40, 30, 40, 30)
        }
        AlertDialog.Builder(context)
            .setTitle("New Playlist")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "My Playlist" }
                val list = PlayerPreferences.getPlaylists()
                val pl = Playlist(UUID.randomUUID().toString(), name, if (initialSong != null) mutableListOf(initialSong.id) else mutableListOf())
                list.add(pl)
                PlayerPreferences.savePlaylists(list)
                Toast.makeText(context, "Created '$name'", Toast.LENGTH_SHORT).show()
                onCreated()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun buildSongRow(
        context: Context,
        song: Song,
        sourceList: List<Song>,
        index: Int,
        dialog: android.app.Dialog,
        onPlayed: () -> Unit
    ): LinearLayout {
        val active = PlayerController.state.value.currentSong?.id == song.id
        val row = GlassSheetFactory.glassCard(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(GlassSheetFactory.dp(context, 10), GlassSheetFactory.dp(context, 8), GlassSheetFactory.dp(context, 10), GlassSheetFactory.dp(context, 8))
            if (active) {
                background = GradientDrawable().apply {
                    val ac = GlassSheetFactory.accent()
                    setColor(Color.argb(60, Color.red(ac), Color.green(ac), Color.blue(ac)))
                    cornerRadius = GlassSheetFactory.dp(context, 16).toFloat()
                    setStroke(GlassSheetFactory.dp(context, 1), ac)
                }
            }
            setOnClickListener {
                PlayerController.service?.playFromList(sourceList, index, autoPlay = true)
                onPlayed()
                dialog.dismiss()
            }
        }
        val thumb = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(BitmapLoader.getSongArt(context, song, 144))
            clipToOutline = true
            background = GradientDrawable().apply { cornerRadius = GlassSheetFactory.dp(context, 10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(GlassSheetFactory.dp(context, 46), GlassSheetFactory.dp(context, 46)).apply {
                marginEnd = GlassSheetFactory.dp(context, 10)
            }
        }
        row.addView(thumb)

        val meta = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        meta.addView(TextView(context).apply {
            text = song.title
            setTextColor(if (active) GlassSheetFactory.accent() else Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
        })
        meta.addView(TextView(context).apply {
            text = "${song.artist} • ${MusicRepository.formatMs(song.durationMs)}"
            setTextColor(Color.argb(180, 230, 240, 248))
            textSize = 11.8f
            isSingleLine = true
        })
        row.addView(meta)

        val more = TextView(context).apply {
            text = "⋮"
            setTextColor(Color.WHITE)
            textSize = 19f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(GlassSheetFactory.dp(context, 34), GlassSheetFactory.dp(context, 34))
            setOnClickListener {
                AlertDialog.Builder(context)
                    .setTitle(song.title)
                    .setItems(arrayOf("Play Next", "Add to Queue", "Add to Playlist", if (PlayerPreferences.isFavorite(song.id)) "Remove Favorite" else "Add to Favorites")) { _, w ->
                        when (w) {
                            0 -> { PlayerController.service?.addToQueueNext(song); Toast.makeText(context, "Will play next", Toast.LENGTH_SHORT).show() }
                            1 -> { PlayerController.service?.addToQueueEnd(song); Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show() }
                            2 -> showAddToPlaylistDialog(context, song)
                            3 -> { PlayerPreferences.toggleFavorite(song.id); PlayerController.refreshFavoritesAndEffects() }
                        }
                    }
                    .show()
            }
        }
        row.addView(more)
        return row
    }

    private fun buildGroupRow(
        context: Context,
        title: String,
        subtitle: String,
        onLongClick: (() -> Unit)? = null,
        onClick: () -> Unit
    ): LinearLayout = GlassSheetFactory.glassCard(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setOnClickListener { onClick() }
        if (onLongClick != null) setOnLongClickListener { onLongClick(); true }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
        })
        col.addView(TextView(context).apply {
            text = subtitle
            setTextColor(Color.argb(180, 230, 240, 248))
            textSize = 11.8f
        })
        addView(col)
        addView(TextView(context).apply {
            text = "›"
            setTextColor(Color.argb(180, 255, 255, 255))
            textSize = 20f
        })
    }

    private fun emptyHint(context: Context, container: LinearLayout, msg: String) {
        container.addView(TextView(context).apply {
            text = msg
            setTextColor(Color.argb(180, 230, 240, 248))
            textSize = 13.5f
            gravity = Gravity.CENTER
            setPadding(0, GlassSheetFactory.dp(context, 28), 0, GlassSheetFactory.dp(context, 28))
        })
    }
}
