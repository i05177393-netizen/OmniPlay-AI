package com.omniplay.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.viewinterop.AndroidView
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
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val sourceMode = prefs.getString(KEY_MUSIC_SOURCE, "merged") ?: "merged"

    // Agar user ne Settings mein Apple Only ya YT Only choose kiya hai:
    if (sourceMode == "apple") {
        SingleWebMusicMode(
            title = "Apple Music",
            baseUrl = "https://music.apple.com",
            searchPrefix = "https://music.apple.com/us/search?term=",
            accent = MusicPink
        )
        return
    }

    if (sourceMode == "youtube") {
        SingleWebMusicMode(
            title = "YouTube Music",
            baseUrl = "https://music.youtube.com",
            searchPrefix = "https://music.youtube.com/search?q=",
            accent = Color(0xFFFF0033)
        )
        return
    }

    // Default: Seamless Merged Feed (Zero separate tabs!)
    MergedMusicPlayer()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SingleWebMusicMode(
    title: String,
    baseUrl: String,
    searchPrefix: String,
    accent: Color
) {
    var searchText by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(baseUrl) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MusicBg)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row {
                IconButton(onClick = { if (webView?.canGoBack() == true) webView?.goBack() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                IconButton(onClick = { webView?.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = Color.White)
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = { Text("Search on $title...", color = Color.Gray, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color(0xFF2B2B3A),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    if (searchText.isNotBlank()) {
                        val enc = URLEncoder.encode(searchText.trim(), "UTF-8")
                        currentUrl = "$searchPrefix$enc"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 15.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
            }
        }

        Spacer(Modifier.height(8.dp))
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    tag = currentUrl
                    loadUrl(currentUrl)
                    webView = this
                }
            },
            update = { view ->
                if (view.tag != currentUrl) {
                    view.tag = currentUrl
                    view.loadUrl(currentUrl)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
        )
    }
}

@Composable
private fun MergedMusicPlayer() {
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

    var searchQuery by remember { mutableStateOf("Arijit Singh") }
    var mergedSongs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    var currentSong by remember { mutableStateOf<SongItem?>(null) }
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
    }

    fun loadMergedFeed(query: String) {
        val q = query.trim().ifBlank { "Bollywood" }
        scope.launch {
            isLoading = true
            val onlineTracks = searchOnlineTracks(q)
            val liveStreams = searchLiveStreams(q)
            val localTracks = if (hasPermission) {
                loadLocalSongs(context).filter {
                    q.equals("Arijit Singh", ignoreCase = true) ||
                        it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true)
                }
            } else {
                emptyList()
            }

            // Seamlessly interleave all sources into ONE unified feed
            val combined = mutableListOf<SongItem>()
            val maxSize = maxOf(onlineTracks.size, liveStreams.size, localTracks.size)
            for (i in 0 until maxSize) {
                if (i < onlineTracks.size) combined.add(onlineTracks[i])
                if (i < liveStreams.size) combined.add(liveStreams[i])
                if (i < localTracks.size) combined.add(localTracks[i])
            }
            mergedSongs = combined
            isLoading = false
        }
    }

    LaunchedEffect(hasPermission) {
        loadMergedFeed(searchQuery)
    }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }

    fun playSong(song: SongItem) {
        currentSong = song
        exoPlayer.setMediaItem(MediaItem.fromUri(song.uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    val latestSongs by rememberUpdatedState(mergedSongs)
    val latestCurrent by rememberUpdatedState(currentSong)
    val latestShuffle by rememberUpdatedState(isShuffle)
    val latestRepeat by rememberUpdatedState(isRepeat)

    fun playNext() {
        val list = latestSongs
        if (list.isEmpty()) return
        val next = if (latestShuffle) {
            list.random()
        } else {
            val idx = list.indexOfFirst { it.id == latestCurrent?.id }
            list[(idx + 1) % list.size]
        }
        playSong(next)
    }

    fun playPrev() {
        val list = latestSongs
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == latestCurrent?.id }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        playSong(list[prevIdx])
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
                Brush.verticalGradient(listOf(MusicPink.copy(alpha = 0.22f), MusicBg, MusicBg))
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("OmniPlay", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (!hasPermission) {
                TextButton(onClick = { permissionLauncher.launch(audioPermission) }) {
                    Text("+ Local Songs", color = MusicPink, fontSize = 12.sp)
                }
            }
        }

        // Single Unified Search Bar
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search any song, artist, mood...", color = Color.Gray) },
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
                onClick = { loadMergedFeed(searchQuery) },
                colors = ButtonDefaults.buttonColors(containerColor = MusicPink),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
            }
        }

        // Unified Now Playing Card
        currentSong?.let { song ->
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2B1424), Color(0xFF1A1A28))))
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
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MusicPink, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(song.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (isBuffering) "Loading stream..." else song.artist,
                            color = if (isBuffering) MusicPink else Color(0xFFB8B8C8),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
                            .clickable { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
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
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MusicPink)
            }
        } else if (mergedSongs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Koi song nahi mila—kuch aur search karein.", color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(mergedSongs) { _, song ->
                    val active = currentSong?.id == song.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) MusicPink.copy(alpha = 0.16f) else MusicCard)
                            .clickable { playSong(song) }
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
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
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
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

private suspend fun searchOnlineTracks(query: String): List<SongItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<SongItem>()
    try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://itunes.apple.com/search?term=$encoded&media=music&limit=20")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("User-Agent", "OmniPlayAI/1.0")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val preview = item.optString("previewUrl", "")
            if (preview.startsWith("https://")) {
                result.add(
                    SongItem(
                        id = "track_${item.optLong("trackId", i.toLong())}",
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

private suspend fun searchLiveStreams(query: String): List<SongItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<SongItem>()
    try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://de1.api.radio-browser.info/json/stations/search?name=$encoded&limit=10&hidebroken=true&order=clickcount&reverse=true")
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
                result.add(
                    SongItem(
                        id = "live_${item.optString("stationuuid", i.toString())}",
                        title = name,
                        artist = item.optString("country", "Nonstop Stream").ifBlank { "Nonstop Stream" },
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
