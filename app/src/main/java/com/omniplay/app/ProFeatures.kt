package com.omniplay.app

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Free Open-Source Lyrics Fetcher via lrclib.net (Zero API Key)
 */
suspend fun fetchLyrics(songQuery: String): String = withContext(Dispatchers.IO) {
    if (songQuery.isBlank()) return@withContext "Koi song title likhein lyrics dekhne ke liye."
    try {
        val enc = URLEncoder.encode(songQuery.trim(), "UTF-8")
        val url = URL("https://lrclib.net/api/search?q=$enc")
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
            val plain = item.optString("plainLyrics", "").trim()
            val synced = item.optString("syncedLyrics", "").trim()
            if (plain.isNotEmpty()) return@withContext plain
            if (synced.isNotEmpty()) return@withContext synced
        }
        "Is song ke lyrics nahi mile—song ka exact naam try karein."
    } catch (_: Exception) {
        "Lyrics load nahi ho paye—internet connection check karein."
    }
}

/**
 * Safe Hardware Equalizer + Bass Boost Controller
 */
class AudioFxController(audioSessionId: Int) {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    init {
        if (audioSessionId > 0) {
            try {
                equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            } catch (_: Exception) {
            }
            try {
                bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            } catch (_: Exception) {
            }
        }
    }

    fun applyPreset(presetName: String) {
        val eq = equalizer ?: return
        try {
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            for (b in 0 until bands) {
                val target = when (presetName) {
                    "Bass" -> if (b <= 1) (max * 0.85).toInt() else 0
                    "Vocal" -> if (b in 1..3) (max * 0.65).toInt() else (min * 0.2).toInt()
                    "Pop" -> if (b == 0 || b == bands - 1) (max * 0.55).toInt() else (max * 0.2).toInt()
                    "Rock" -> if (b == 0 || b == bands - 1) (max * 0.75).toInt() else (min * 0.15).toInt()
                    else -> 0
                }
                eq.setBandLevel(b.toShort(), target.coerceIn(min, max).toShort())
            }
        } catch (_: Exception) {
        }
    }

    fun setBassStrength(fraction: Float) {
        try {
            val strength = (fraction.coerceIn(0f, 1f) * 1000f).toInt().toShort()
            bassBoost?.setStrength(strength)
        } catch (_: Exception) {
        }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
    }
}

@Composable
fun LyricsOverlayCard(
    initialQuery: String,
    glass: Float,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }
    var lyricsText by remember { mutableStateOf("Lyrics load ho rahe hain...") }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(initialQuery) {
        loading = true
        lyricsText = fetchLyrics(initialQuery)
        loading = false
    }

    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .liquidGlass(intensity = (glass + 0.15f).coerceAtMost(1f), cornerRadius = 26.dp)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = GlassPink)
                    Spacer(Modifier.width(8.dp))
                    Text("Live Lyrics", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Song name likhein...", color = Color.Gray) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GlassPink,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            lyricsText = fetchLyrics(query)
                            loading = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GlassPink),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Find", color = Color.White) }
            }

            Spacer(Modifier.height(12.dp))
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = GlassPink)
                }
            } else {
                Text(
                    text = lyricsText,
                    color = Color.White,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                )
            }
        }
    }
}

@Composable
fun EqualizerOverlayCard(
    glass: Float,
    selectedPreset: String,
    bassLevel: Float,
    onPresetChange: (String) -> Unit,
    onBassChange: (Float) -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = (glass + 0.15f).coerceAtMost(1f), cornerRadius = 26.dp)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = GlassCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Audio Equalizer", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Normal", "Bass", "Vocal", "Pop", "Rock").forEach { preset ->
                    val active = selectedPreset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) GlassPink else Color.White.copy(alpha = 0.1f))
                            .clickable { onPresetChange(preset) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(preset, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Bass Boost", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("${(bassLevel * 100).toInt()}%", color = GlassCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = bassLevel,
                onValueChange = onBassChange,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = GlassCyan)
            )
        }
    }
}

@Composable
fun SleepTimerOverlayCard(
    glass: Float,
    remainingMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = (glass + 0.15f).coerceAtMost(1f), cornerRadius = 26.dp)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = GlassPink)
                    Spacer(Modifier.width(8.dp))
                    Text("Sleep Timer", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (remainingMinutes > 0) "Music $remainingMinutes min baad auto-pause ho jayega." else "Timer set karein—music apne aap band ho jayega.",
                color = Color(0xFFB0B0C8),
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0 to "Off", 15 to "15m", 30 to "30m", 60 to "60m").forEach { (mins, label) ->
                    val active = remainingMinutes == mins
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) GlassPink else Color.White.copy(alpha = 0.1f))
                            .clickable {
                                onSelectMinutes(mins)
                                onClose()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
