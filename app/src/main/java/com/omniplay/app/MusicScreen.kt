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
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private val BLOCKED_AD_DOMAINS = listOf(
    "doubleclick.net", "googlesyndication.com", "googleadservices.com",
    "adservice.google.com", "taboola.com", "outbrain.com", "adnxs.com",
    "scorecardresearch.com", "amazon-adsystem.com", "pubmatic.com", "criteo.com"
)

private fun isBlockedAdHost(host: String): Boolean {
    if (host.isEmpty()) return false
    return BLOCKED_AD_DOMAINS.any { host == it || host.endsWith(".$it") }
}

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
    val sourceMode = prefs.getString(KEY_MUSIC_SOURCE, "youtube") ?: "youtube"
    val glass = prefs.getFloat(KEY_GLASS_INTENSITY, 0.7f)

    if (sourceMode == "offline") {
        OfflineAndRadioPlayer(glass)
    } else {
        YouTubeMusicPlayer(glass)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeMusicPlayer(glass: Float) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val shieldOn = prefs.getBoolean(KEY_AD_BLOCKER, true)
    var webView by remember { mutableStateOf<WebView?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glass, cornerRadius = 20.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("OmniPlay Music", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (shieldOn) Color(0xFF1B5E20) else Color(0xFF2B2B3A))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (shieldOn) "Shield ON" else "Shield OFF",
                        color = if (shieldOn) Color(0xFF81C784) else Color.Gray,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row {
                IconButton(onClick = { if (webView?.canGoBack() == true) webView?.goBack() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                IconButton(onClick = { webView?.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = Color.White)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            if (prefs.getBoolean(KEY_AD_BLOCKER, true)) {
                                val host = request?.url?.host?.lowercase(Locale.US) ?: ""
                                if (isBlockedAdHost(host)) {
                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }
                    }
                    webChromeClient = WebChromeClient()
                    loadUrl("https://music.youtube.com")
                    webView = this
                }
            },
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))
        )
    }
}

@Composable
private fun OfflineAndRadioPlayer(glass: Float) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED)
    }
    var searchQuery by remember { mutableStateOf("Bollywood") }
    var songs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var currentSong by remember { mutableStateOf<SongItem?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPos by remember { mutableLongStateOf(0L) }
    var totalDur by remember { mutableLongStateOf(1L) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPerm = it
    }

    fun loadTracks(q: String) {
        scope.launch {
            isLoading = true
            val live = searchLiveStreams(q.trim().ifBlank { "Bollywood" })
            val local = if (hasPerm) loadLocalSongs(context) else emptyList()
            songs = local + live
            isLoading = false
        }
    }

    LaunchedEffect(hasPerm) { loadTracks(searchQuery) }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }
    fun playSong(song: SongItem) {
        currentSong = song
        exoPlayer.setMediaItem(MediaItem.fromUri(song.uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    val latestSongs by rememberUpdatedState(songs)
    val latestCurrent by rememberUpdatedState(currentSong)

    fun playNext() {
        if (latestSongs.isEmpty()) return
        val idx = latestSongs.indexOfFirst { it.id == latestCurrent?.id }
        playSong(latestSongs[(idx + 1) % latestSongs.size])
    }

    fun playPrev() {
        if (latestSongs.isEmpty()) return
        val idx = latestSongs.indexOfFirst { it.id == latestCurrent?.id }
        playSong(latestSongs[if (idx <= 0) latestSongs.lastIndex else idx - 1])
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) totalDur = exoPlayer.duration.coerceAtLeast(1L)
                if (state == Player.STATE_ENDED) playNext()
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener); exoPlayer.release() }
    }

    LaunchedEffect(isPlaying, currentSong) {
        while (isPlaying) {
            currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            totalDur = exoPlayer.duration.coerceAtLeast(1L)
            delay(400)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().liquidGlass(glass, 20.dp).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Offline & Radio", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (!hasPerm) {
                TextButton(onClick = { permLauncher.launch(audioPerm) }) {
                    Text("+ Phone Songs", color = GlassPink, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Live Radio...", color = Color.Gray) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GlassPink,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { loadTracks(searchQuery) },
                colors = ButtonDefaults.buttonColors(containerColor = GlassPink),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
            ) { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White) }
        }

        currentSong?.let { song ->
            Spacer(Modifier.height(10.dp))
            Column(modifier = Modifier.fillMaxWidth().liquidGlass(glass, 24.dp, GlassPink).padding(14.dp)) {
                Text(song.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Color(0xFFD0D0E0), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!song.isLive) {
                    val safeMax = totalDur.coerceAtLeast(1L).toFloat()
                    Slider(
                        value = currentPos.toFloat().coerceIn(0f, safeMax),
                        onValueChange = { currentPos = it.toLong(); exoPlayer.seekTo(it.toLong()) },
                        valueRange = 0f..safeMax,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = GlassPink)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(currentPos), color = Color(0xFFB0B0C8), fontSize = 11.sp)
                        Text(formatDuration(totalDur), color = Color(0xFFB0B0C8), fontSize = 11.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { playPrev() }) { Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White)
                            .clickable { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        contentAlignment = Alignment.Center
                    ) { Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(28.dp)) }
                    IconButton(onClick = { playNext() }) { Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = GlassPink) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(songs) { _, song ->
                    val active = currentSong?.id == song.id
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .liquidGlass(glass, 18.dp, if (active) GlassPink else Color.White)
                            .clickable { playSong(song) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(if (song.isLive) Icons.Rounded.Radio else Icons.Rounded.MusicNote, null, tint = if (active) GlassPink else Color.White)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, color = Color(0xFFB0B0C8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (song.isLive) "LIVE" else formatDuration(song.duration), color = GlassCyan, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private suspend fun searchLiveStreams(query: String): List<SongItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<SongItem>()
    try {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://de1.api.radio-browser.info/json/stations/search?name=$enc&limit=20&hidebroken=true&order=clickcount&reverse=true")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 10000; readTimeout = 10000
            setRequestProperty("User-Agent", "OmniPlayAI/1.0")
        }
        val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val stream = item.optString("url_resolved", "")
            val name = item.optString("name", "").trim()
            if (stream.startsWith("https://") && name.isNotEmpty()) {
                result.add(SongItem("live_${item.optString("stationuuid", "$i")}", name, item.optString("country", "Radio"), 0L, Uri.parse(stream), true))
            }
        }
    } catch (_: Exception) {}
    result
}

private fun loadLocalSongs(context: Context): List<SongItem> {
    val result = mutableListOf<SongItem>()
    try {
        val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION)
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0); val dur = c.getLong(3)
                if (dur > 5000L) {
                    result.add(SongItem("local_$id", c.getString(1) ?: "Song", c.getString(2) ?: "Artist", dur, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)))
                }
            }
        }
    } catch (_: Exception) {}
    return result
}

private fun formatDuration(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)
}
