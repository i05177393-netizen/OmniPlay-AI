package com.omniplay.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

const val PREFS_NAME = "omniplay_prefs"
const val KEY_API = "api_key"
const val KEY_PROVIDER = "api_provider"
const val KEY_MUSIC_SOURCE = "music_source_mode" // "youtube" or "offline"
const val KEY_AD_BLOCKER = "ad_blocker_enabled"

data class ChatMsg(val text: String, val isUser: Boolean)

@Composable
fun AiScreen(
    glassIntensity: Float = 0.7f,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var apiKey by remember { mutableStateOf(prefs.getString(KEY_API, "") ?: "") }
    var provider by remember { mutableStateOf(prefs.getString(KEY_PROVIDER, "gemini") ?: "gemini") }

    LaunchedEffect(Unit) {
        apiKey = prefs.getString(KEY_API, "") ?: ""
        provider = prefs.getString(KEY_PROVIDER, "gemini") ?: "gemini"
    }

    var input by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(
            ChatMsg("Hi! Main OmniPlay AI hoon. Mujhse koi bhi song suggest karwao, playlist banwao, ya kuch bhi pucho!", false)
        )
    }

    fun sendPrompt(promptText: String) {
        val clean = promptText.trim()
        if (clean.isEmpty() || isThinking) return
        val currentKey = prefs.getString(KEY_API, "")?.trim() ?: ""
        val currentProvider = prefs.getString(KEY_PROVIDER, "gemini") ?: "gemini"
        apiKey = currentKey
        provider = currentProvider

        if (currentKey.isEmpty()) {
            messages.add(ChatMsg("Pehle Settings tab mein jakar apni free Gemini ya Groq API key save karein.", false))
            return
        }

        messages.add(ChatMsg(clean, true))
        input = ""
        isThinking = true

        scope.launch {
            listState.animateScrollToItem(messages.lastIndex)
            val reply = if (currentProvider == "groq") {
                callGroqApi(currentKey, clean)
            } else {
                callGeminiApi(currentKey, clean)
            }
            messages.add(ChatMsg(reply, false))
            isThinking = false
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glassIntensity, cornerRadius = 22.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = GlassPink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("OmniPlay AI", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = {
                messages.clear()
                messages.add(ChatMsg("Chat clear ho gayi! Naya sawal pucho.", false))
            }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Clear", tint = Color(0xFFB8B8CC))
            }
        }

        if (apiKey.isBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(intensity = glassIntensity, cornerRadius = 16.dp, tint = GlassPink)
                    .clickable { onOpenSettings() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = GlassPink)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "AI start karne ke liye yahan tap karke free API Key save karein →",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val quickPrompts = listOf(
                "Top 5 Hindi Gym Songs",
                "Late Night Lo-Fi Playlist",
                "Best Arijit Singh Songs",
                "Tell me a tech fact"
            )
            quickPrompts.forEach { q ->
                Box(
                    modifier = Modifier
                        .liquidGlass(intensity = glassIntensity, cornerRadius = 50.dp)
                        .clickable { sendPrompt(q) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(q, color = Color.White, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .liquidGlass(
                                intensity = glassIntensity,
                                cornerRadius = 20.dp,
                                tint = if (msg.isUser) GlassPink else Color.White
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(text = msg.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
            if (isThinking) {
                item {
                    Text("OmniPlay AI soch raha hai...", color = Color(0xFFB0B0C8), fontSize = 12.sp, modifier = Modifier.padding(4.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glassIntensity, cornerRadius = 22.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Kuch bhi pucho...", color = Color(0xFFA0A0B8)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { sendPrompt(input) },
                enabled = !isThinking,
                colors = ButtonDefaults.buttonColors(containerColor = GlassPink),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Icon(Icons.Rounded.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}

@Composable
fun SettingsScreen(
    glassIntensity: Float = 0.7f,
    onGlassIntensityChange: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    var musicSource by remember { mutableStateOf(prefs.getString(KEY_MUSIC_SOURCE, "youtube") ?: "youtube") }
    var adBlockerEnabled by remember { mutableStateOf(prefs.getBoolean(KEY_AD_BLOCKER, true)) }
    var provider by remember { mutableStateOf(prefs.getString(KEY_PROVIDER, "gemini") ?: "gemini") }
    var apiKey by remember { mutableStateOf(prefs.getString(KEY_API, "") ?: "") }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))

        // Liquid Glass Intensity Controller
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glassIntensity, cornerRadius = 24.dp)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Liquid Glass Effect", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${(glassIntensity * 100).toInt()}%",
                    color = GlassCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Slider se iOS Liquid Glass intensity live kam ya zyada karein.",
                color = Color(0xFFB0B0C8),
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = glassIntensity,
                onValueChange = { value ->
                    onGlassIntensityChange(value)
                    prefs.edit().putFloat(KEY_GLASS_INTENSITY, value).apply()
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = GlassCyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0f to "Off", 0.4f to "Soft", 0.7f to "Medium", 1f to "Max").forEach { (preset, label) ->
                    val active = kotlin.math.abs(glassIntensity - preset) < 0.08f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) GlassPink else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                onGlassIntensityChange(preset)
                                prefs.edit().putFloat(KEY_GLASS_INTENSITY, preset).apply()
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Ad & Tracker Blocker Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glassIntensity, cornerRadius = 24.dp)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ad & Tracker Blocker", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (adBlockerEnabled) "ON • Third-party ads & trackers blocked" else "OFF • Normal browsing mode",
                    color = Color(0xFFB0B0C8),
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = adBlockerEnabled,
                onCheckedChange = { enabled ->
                    adBlockerEnabled = enabled
                    prefs.edit().putBoolean(KEY_AD_BLOCKER, enabled).apply()
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = GlassPink
                )
            )
        }

        Spacer(Modifier.height(14.dp))

        // Player Mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glassIntensity, cornerRadius = 24.dp)
                .padding(18.dp)
        ) {
            Text("Music Player Mode", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "YouTube Music mein 100% full songs chalenge, ya Offline + Live Radio chunein.",
                color = Color(0xFFB0B0C8),
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val options = listOf(
                    "youtube" to "YouTube Music",
                    "offline" to "Offline + Radio"
                )
                options.forEach { (id, label) ->
                    val selected = musicSource == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) GlassPink else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                musicSource = id
                                prefs.edit().putString(KEY_MUSIC_SOURCE, id).apply()
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // AI Provider Settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = glassIntensity, cornerRadius = 24.dp)
                .padding(18.dp)
        ) {
            Text("AI Provider Choose Karein", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("gemini" to "Gemini (Free)", "groq" to "Groq / Llama").forEach { (id, label) ->
                    val selected = provider == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) GlassPink else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                provider = id
                                savedBanner = false
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("API Key Paste Karein", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    savedBanner = false
                },
                placeholder = { Text("Apni API key yahan paste karein...", color = Color.Gray) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GlassPink,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    prefs.edit()
                        .putString(KEY_PROVIDER, provider)
                        .putString(KEY_API, apiKey.trim())
                        .apply()
                    savedBanner = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = GlassPink),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save AI Settings", color = Color.White, fontWeight = FontWeight.Bold)
            }

            if (savedBanner) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settings save ho gayi! Ab AI tab use karein.", color = Color(0xFF4CAF50), fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private suspend fun callGeminiApi(apiKey: String, prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Content-Type", "application/json")
        }
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", prompt))
                )
            )
        )
        OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
        val json = JSONObject(body)
        if (conn.responseCode in 200..299) {
            json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        } else {
            val err = json.optJSONObject("error")?.optString("message") ?: "Invalid API key ya network error."
            "Error: $err"
        }
    } catch (e: Exception) {
        "Network error: ${e.localizedMessage ?: "Internet check karein"}"
    }
}

private suspend fun callGroqApi(apiKey: String, prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://api.groq.com/openai/v1/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        val payload = JSONObject()
            .put("model", "llama-3.3-70b-versatile")
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt)
                )
            )
        OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
        val json = JSONObject(body)
        if (conn.responseCode in 200..299) {
            json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        } else {
            val err = json.optJSONObject("error")?.optString("message") ?: "Invalid API key ya network error."
            "Error: $err"
        }
    } catch (e: Exception) {
        "Network error: ${e.localizedMessage ?: "Internet check karein"}"
    }
}
