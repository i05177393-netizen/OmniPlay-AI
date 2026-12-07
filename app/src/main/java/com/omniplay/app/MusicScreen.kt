package com.omniplay.app

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private val MusicBg = Color(0xFF0A0A0F)
private val MusicCard = Color(0xFF181822)
private val MusicPink = Color(0xFFFA2D48)

data class SongItem(
    val id: String,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri,
    val isLive: Boolean = false
)

@Composable
fun MusicScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    // 0 = Online Search, 1 = Live Radio, 2 = Offline
    var musicTab by remember { mutableIntStateOf(0) }

    var offlineSongs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var onlineSongs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var radioStations by remember { mutableStateOf<List<SongItem>>(emptyList()) }

    var searchQuery by remember { mutableStateOf("Arijit Singh") }
    var radioQuery by remember { mutableStateOf("Bollywood") }
    var offlineQuery by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }

    var currentSong by remember { mutableStateOf<SongItem?>(null) }
    var activePlaylist by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var isShuffle by remember { mutableStateOf(false) }
    var isRepeat by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(1L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            offlineSongs = loadLocalSongs(context)
        }
    }

    fun runOnlineSearch(query: String) {
        if (query.isBlank()) return
        scope.launch {
            isLoading = true
            statusMessage = ""
            val results = searchOnlineMusic(query.trim())
            onlineSongs = results
            if (results.isEmpty()) statusMessage = "Koi online track nahi mila—internet ya search word check karein."
            isLoading = false
        }
    }

    fun runRadioSearch(query: String) {
        scope.launch {
            isLoading = true
            statusMessage = ""
            val results = searchOnlineRadio(query.trim().ifBlank { "Bollywood" })
            radioStations = results
            if (results.isEmpty()) statusMessage = "Koi live radio station nahi mila—phir se try karein."
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        runOnlineSearch(searchQuery)
        runRadioSearch(radioQuery)
        if (hasPermission) {
            offlineSongs = loadLocalSongs(context)
        }
    }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }

    fun playSong(song: SongItem, playlist: List<SongItem>) {
        currentSong = song
        activePlaylist = playlist
        exoPlayer.setMediaItem(MediaItem.fromUri(song.uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    val latestPlaylist by rememberUpdatedState(activePlaylist)
    val latestCurrent by rememberUpdatedState(currentSong)
    val latestShuffle by rememberUpdatedState(isShuffle)
    val latestRepeat by rememberUpdatedState(isRepeat)

    fun playNext() {
        val list = latestPlaylist
        if (list.isEmpty()) return
        val next = if (latestShuffle) {
            list.random()
        } else {
            val idx = list.indexOfFirst { it.id == latestCurrent?.id }
            list[(idx + 1) % list.size]
        }
        playSong(next, list)
    }

    fun playPrev() {
        val list = latestPlaylist
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == latestCurrent?.id }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        playSong(list[prevIdx], list)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = (state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) {
                    totalDuration = exoPlayer.duration.coerceAtLeast(1L)
                } else if (state == Player.STATE_ENDED) {
                    if (latestRepeat) {
                        exoPlayer.seekTo(0)
                        exoPlayer.play()
                    } else {
                        playNext()
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying, currentSong) {
        while (isPlaying) {
            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            totalDuration = exoPlayer.duration.coerceAtLeast(1L)
            delay(400)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MusicPink.copy(alpha = 0.22f), MusicBg, MusicBg)
                )
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Header + Mode Switcher Pills
        Text(
            text = "OmniPlay Music",
            color = Color.White,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modeLabels = listOf("Online", "Live Radio", "Offline")
            modeLabels.forEachIndexed { idx, label ->
                val selected = musicTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) MusicPink else MusicCard)
                        .clickable { musicTab = idx }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else Color(0xFFB0B0C0),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Now Playing Card
        currentSong?.let { song ->
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF2B1424), Color(0xFF1A1A28))
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MusicPink.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (song.isLive) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MusicPink,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBuffering) "Buffering online stream..." else song.artist,
                            color = if (isBuffering) MusicPink else Color(0xFFB8B8C8),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (song.isLive) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MusicPink)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (!song.isLive) {
                    Spacer(Modifier.height(6.dp))
                    val safeMax = totalDuration.coerceAtLeast(1L).toFloat()
                    Slider(
                        value = currentPosition.toFloat().coerceIn(0f, safeMax),
                        onValueChange = { pos ->
                            currentPosition = pos.toLong()
                            exoPlayer.seekTo(pos.toLong())
                        },
                        valueRange = 0f..safeMax,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MusicPink,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(currentPosition), color = Color(0xFFA0A0B2), fontSize = 11.sp)
                        Text(formatDuration(totalDuration), color = Color(0xFFA0A0B2), fontSize = 11.sp)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { isShuffle = !isShuffle }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (isShuffle) MusicPink else Color.Gray)
                    }
                    IconButton(onClick = { playPrev() }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    IconButton(onClick = { playNext() }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { isRepeat = !isRepeat }) {
                        Icon(Icons.Rounded.Repeat, contentDescription = "Repeat", tint = if (isRepeat) MusicPink else Color.Gray)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Tab-specific Search Bar & List
        when (musicTab) {
            0 -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search online song / singer...", color = Color.Gray) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MusicPink,
                            unfocusedBorderColor = Color(0xFF2B2B3A),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { runOnlineSearch(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = MusicPink),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(10.dp))
                SongListSection(
                    songs = onlineSongs,
                    currentSong = currentSong,
                    isLoading = isLoading,
                    emptyText = statusMessage.ifBlank { "Online song search karein aur play karein." },
                    onSongClick = { playSong(it, onlineSongs) }
                )
            }

            1 -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = radioQuery,
                        onValueChange = { radioQuery = it },
                        placeholder = { Text("Bollywood, Lo-Fi, Hindi, Pop...", color = Color.Gray) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MusicPink,
                            unfocusedBorderColor = Color(0xFF2B2B3A),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { runRadioSearch(radioQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = MusicPink),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search Radio", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(10.dp))
                SongListSection(
                    songs = radioStations,
                    currentSong = currentSong,
                    isLoading = isLoading,
                    emptyText = statusMessage.ifBlank { "24/7 Live Radio stations load ho rahe hain..." },
                    onSongClick = { playSong(it, radioStations) }
                )
            }

            else -> {
                if (!hasPermission) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(MusicCard)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MusicPink, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("Offline Songs Access", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { permissionLauncher.launch(audioPermission) },
                                colors = ButtonDefaults.buttonColors(containerColor = MusicPink)
                            ) {
                                Text("Allow Music Access", color = Color.White)
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = offlineQuery,
                            onValueChange = { offlineQuery = it },
                            placeholder = { Text("Filter phone songs...", color = Color.Gray) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.Gray) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MusicPink,
                                unfocusedBorderColor = Color(0xFF2B2B3A),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { offlineSongs = loadLocalSongs(context) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val filtered = remember(offlineSongs, offlineQuery) {
                        if (offlineQuery.isBlank()) offlineSongs
                        else offlineSongs.filter {
                            it.title.contains(offlineQuery, ignoreCase = true) ||
                                it.artist.contains(offlineQuery, ignoreCase = true)
                        }
                    }
                    SongListSection(
                        songs = filtered,
                        currentSong = currentSong,
                        isLoading = false,
                        emptyText = "Phone mein koi offline MP3 song nahi mila.",
                        onSongClick = { playSong(it, filtered) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SongListSection(
    songs: List<SongItem>,
    currentSong: SongItem?,
    isLoading: Boolean,
    emptyText: String,
    onSongClick: (SongItem) -> Unit
) {
    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MusicPink)
        }
        return
    }
    if (songs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = emptyText, color = Color.Gray, fontSize = 14.sp)
        }
        return
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(songs) { _, song ->
            val active = currentSong?.id == song.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) MusicPink.copy(alpha = 0.16f) else MusicCard)
                    .clickable { onSongClick(song) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) MusicPink else Color(0xFF262634)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (song.isLive) Icons.Rounded.Radio else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = if (active) MusicPink else Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        color = Color(0xFF9E9EB0),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (song.isLive) "LIVE" else formatDuration(song.duration),
                    color = if (song.isLive) MusicPink else Color(0xFF8E8EA0),
                    fontSize = 11.sp,
                    fontWeight = if (song.isLive) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

private suspend fun searchOnlineMusic(query: String): List<SongItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<SongItem>()
    try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://itunes.apple.com/search?term=$encoded&media=music&limit=25")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("User-Agent", "OmniPlayAI/1.0")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val arr = json.optJSONArray("results") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val preview = item.optString("previewUrl", "")
            if (preview.startsWith("https://")) {
                result.add(
                    SongItem(
                        id = "itunes_${item.optLong("trackId", i.toLong())}",
                        title = item.optString("trackName", "Unknown Track"),
                        artist = item.optString("artistName", "Unknown Artist"),
                        duration = item.optLong("trackTimeMillis", 30000L).coerceAtMost(30000L),
                        uri = Uri.parse(preview),
                        isLive = false
                    )
                )
            }
        }
    } catch (_: Exception) {
    }
    result
}

private suspend fun searchOnlineRadio(query: String): List<SongItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<SongItem>()
    try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://de1.api.radio-browser.info/json/stations/search?name=$encoded&limit=25&hidebroken=true&order=clickcount&reverse=true")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("User-Agent", "OmniPlayAI/1.0")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONArray(body)
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val streamUrl = item.optString("url_resolved", "")
            val name = item.optString("name", "").trim()
            if (streamUrl.startsWith("https://") && name.isNotEmpty()) {
                val country = item.optString("country", "Online Radio")
                result.add(
                    SongItem(
                        id = "radio_${item.optString("stationuuid", i.toString())}",
                        title = name,
                        artist = country.ifBlank { "Live Music Stream" },
                        duration = 0L,
                        uri = Uri.parse(streamUrl),
                        isLive = true
                    )
                )
            }
        }
    } catch (_: Exception) {
    }
    result
}

private fun loadLocalSongs(context: Context): List<SongItem> {
    val result = mutableListOf<SongItem>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
    try {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol) ?: "Unknown Track"
                val artist = cursor.getString(artistCol) ?: "Unknown Artist"
                val duration = cursor.getLong(durCol)
                if (duration > 5000L) {
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    result.add(SongItem("local_$id", title, artist, duration, uri, isLive = false))
                }
            }
        }
    } catch (_: Exception) {
    }
    return result
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
