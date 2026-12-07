package com.omniplay.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.webkit.*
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
import androidx.compose.material.icons.rounded.*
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private val BLOCKED_ADS = listOf(
    "doubleclick.net", "googlesyndication.com", "googleadservices.com",
    "adservice.google.com", "taboola.com", "outbrain.com", "adnxs.com",
    "scorecardresearch.com", "amazon-adsystem.com", "pubmatic.com", "criteo.com"
)

private fun isBlockedAdHost(host: String) =
    host.isNotEmpty() && BLOCKED_ADS.any { host == it || host.endsWith(".$it") }

data class SongItem(
    val id: String, val title: String, val artist: String,
    val duration: Long, val uri: Uri, val isLive: Boolean = false
)

@Composable
fun MusicScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val mode = prefs.getString(KEY_MUSIC_SOURCE, "youtube") ?: "youtube"
    val glass = prefs.getFloat(KEY_GLASS_INTENSITY, 0.7f)
    if (mode == "offline") OfflineAndRadioPlayer(glass) else YouTubeMusicPlayer(glass)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeMusicPlayer(glass: Float) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val shieldOn = prefs.getBoolean(KEY_AD_BLOCKER, true)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var sleepMin by remember { mutableIntStateOf(0) }

    LaunchedEffect(sleepMin) {
        if (sleepMin > 0) {
            delay(60_000L); sleepMin -= 1
            if (sleepMin == 0) webView?.evaluateJavascript("document.querySelectorAll('video,audio').forEach(e=>e.pause());", null)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().liquidGlass(glass, 20.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("OmniPlay", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (shieldOn) Color(0xFF1B5E20) else Color(0xFF2B2B3A)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(if (shieldOn) "Shield" else "Off", color = if (shieldOn) Color(0xFF81C784) else Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row {
                    IconButton(onClick = { showLyrics = true }) { Icon(Icons.Rounded.Lyrics, "Lyrics", tint = GlassPink) }
                    IconButton(onClick = { showTimer = true }) { Icon(Icons.Rounded.Timer, "Timer", tint = if (sleepMin > 0) GlassCyan else Color.White) }
                    IconButton(onClick = { if (webView?.canGoBack() == true) webView?.goBack() }) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White) }
                    IconButton(onClick = { webView?.reload() }) { Icon(Icons.Rounded.Refresh, "Reload", tint = Color.White) }
                }
            }
            Spacer(Modifier.height(6.dp))
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true; settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(v: WebView?, r: WebResourceRequest?): WebResourceResponse? {
                                if (prefs.getBoolean(KEY_AD_BLOCKER, true) && isBlockedAdHost(r?.url?.host?.lowercase(Locale.US) ?: "")) {
                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                }
                                return super.shouldInterceptRequest(v, r)
                            }
                        }
                        webChromeClient = WebChromeClient(); loadUrl("https://music.youtube.com"); webView = this
                    }
                },
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))
            )
        }
        if (showLyrics) LyricsOverlayCard((webView?.title ?: "").replace("- YouTube Music", "").trim().ifBlank { "Kesariya" }, glass) { showLyrics = false }
        if (showTimer) SleepTimerOverlayCard(glass, sleepMin, { sleepMin = it }) { showTimer = false }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun OfflineAndRadioPlayer(glass: Float) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var hasPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED) }
    var query by remember { mutableStateOf("Bollywood") }
    var songs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf<SongItem?>(null) }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }; var dur by remember { mutableLongStateOf(1L) }
    var showLyrics by remember { mutableStateOf(false) }; var showEq by remember { mutableStateOf(false) }; var showTimer by remember { mutableStateOf(false) }
    var eqPreset by remember { mutableStateOf("Normal") }; var bass by remember { mutableFloatStateOf(0.3f) }; var sleepMin by remember { mutableIntStateOf(0) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }
    fun load(q: String) { scope.launch { loading = true; songs = (if (hasPerm) loadLocalSongs(ctx) else emptyList()) + searchLiveStreams(q.trim().ifBlank { "Bollywood" }); loading = false } }
    LaunchedEffect(hasPerm) { load(query) }

    val player = remember { ExoPlayer.Builder(ctx).build() }
    val fx = remember(player) { AudioFxController(player.audioSessionId) }
    fun play(s: SongItem) { current = s; player.setMediaItem(MediaItem.fromUri(s.uri)); player.prepare(); player.play() }
    val lSongs by rememberUpdatedState(songs); val lCur by rememberUpdatedState(current)
    fun next() { if (lSongs.isNotEmpty()) play(lSongs[(lSongs.indexOfFirst { it.id == lCur?.id } + 1) % lSongs.size]) }
    fun prev() { if (lSongs.isNotEmpty()) { val i = lSongs.indexOfFirst { it.id == lCur?.id }; play(lSongs[if (i <= 0) lSongs.lastIndex else i - 1]) } }

    LaunchedEffect(sleepMin) { if (sleepMin > 0) { delay(60_000L); sleepMin -= 1; if (sleepMin == 0) player.pause() } }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(p: Boolean) { playing = p }
            override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_READY) dur = player.duration.coerceAtLeast(1L); if (s == Player.STATE_ENDED) next() }
        }
        player.addListener(l); onDispose { player.removeListener(l); fx.release(); player.release() }
    }
    LaunchedEffect(playing, current) { while (playing) { pos = player.currentPosition.coerceAtLeast(0L); dur = player.duration.coerceAtLeast(1L); delay(400) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().liquidGlass(glass, 20.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Offline & Radio", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row {
                    IconButton(onClick = { showLyrics = true }) { Icon(Icons.Rounded.Lyrics, "Lyrics", tint = GlassPink) }
                    IconButton(onClick = { showEq = true }) { Icon(Icons.Rounded.Equalizer, "EQ", tint = GlassCyan) }
                    IconButton(onClick = { showTimer = true }) { Icon(Icons.Rounded.Timer, "Timer", tint = if (sleepMin > 0) GlassCyan else Color.White) }
                }
            }
            if (!hasPerm) TextButton(onClick = { launcher.launch(perm) }) { Text("+ Allow Phone Songs", color = GlassPink, fontSize = 12.sp) }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, placeholder = { Text("Search Live Radio...", color = Color.Gray) }, singleLine = true, shape = RoundedCornerShape(16.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GlassPink, unfocusedBorderColor = Color.White.copy(alpha = 0.2f), focusedTextColor = Color.White, unfocusedTextColor = Color.White), modifier = Modifier.weight(1f))
                Button(onClick = { load(query) }, colors = ButtonDefaults.buttonColors(containerColor = GlassPink), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(14.dp)) { Icon(Icons.Rounded.Search, "Search", tint = Color.White) }
            }
            current?.let { s ->
                Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().liquidGlass(glass, 24.dp, GlassPink).padding(14.dp)) {
                    Text(s.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artist, color = Color(0xFFD0D0E0), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!s.isLive) {
                        val max = dur.coerceAtLeast(1L).toFloat()
                        Slider(pos.toFloat().coerceIn(0f, max), { pos = it.toLong(); player.seekTo(it.toLong()) }, valueRange = 0f..max, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = GlassPink))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(formatDuration(pos), color = Color(0xFFB0B0C8), fontSize = 11.sp); Text(formatDuration(dur), color = Color(0xFFB0B0C8), fontSize = 11.sp) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { prev() }) { Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White).clickable { if (player.isPlaying) player.pause() else player.play() }, contentAlignment = Alignment.Center) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(28.dp)) }
                        IconButton(onClick = { next() }) { Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = GlassPink) }
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(songs) { _, s ->
                    val active = current?.id == s.id
                    Row(Modifier.fillMaxWidth().liquidGlass(glass, 18.dp, if (active) GlassPink else Color.White).clickable { play(s) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (s.isLive) Icons.Rounded.Radio else Icons.Rounded.MusicNote, null, tint = if (active) GlassPink else Color.White)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artist, color = Color(0xFFB0B0C8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (s.isLive) "LIVE" else formatDuration(s.duration), color = GlassCyan, fontSize = 11.sp)
                    }
                }
            }
        }
        if (showLyrics) LyricsOverlayCard(current?.title ?: "Kesariya", glass) { showLyrics = false }
        if (showEq) EqualizerOverlayCard(glass, eqPreset, bass, { eqPreset = it; fx.applyPreset(it) }, { bass = it; fx.setBassStrength(it) }) { showEq = false }
        if (showTimer) SleepTimerOverlayCard(glass, sleepMin, { sleepMin = it }) { showTimer = false }
    }
}

private suspend fun searchLiveStreams(q: String): List<SongItem> = withContext(Dispatchers.IO) {
    val res = mutableListOf<SongItem>()
    try {
        val u = URL("https://de1.api.radio-browser.info/json/stations/search?name=${URLEncoder.encode(q, "UTF-8")}&limit=20&hidebroken=true&order=clickcount&reverse=true")
        val c = (u.openConnection() as HttpURLConnection).apply { connectTimeout = 10000; readTimeout = 10000; setRequestProperty("User-Agent", "OmniPlayAI/1.0") }
        val arr = JSONArray(c.inputStream.bufferedReader().use { it.readText() })
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i); val s = o.optString("url_resolved", ""); val n = o.optString("name", "").trim()
            if (s.startsWith("https://") && n.isNotEmpty()) res.add(SongItem("live_${o.optString("stationuuid", "$i")}", n, o.optString("country", "Radio"), 0L, Uri.parse(s), true))
        }
    } catch (_: Exception) {}
    res
}

private fun loadLocalSongs(ctx: Context): List<SongItem> {
    val res = mutableListOf<SongItem>()
    try {
        val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION)
        ctx.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0); val d = c.getLong(3)
                if (d > 5000L) res.add(SongItem("local_$id", c.getString(1) ?: "Song", c.getString(2) ?: "Artist", d, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)))
            }
        }
    } catch (_: Exception) {}
    return res
}

private fun formatDuration(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
}
