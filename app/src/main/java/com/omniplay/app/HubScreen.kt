package com.omniplay.app

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLEncoder

private val HubBg = Color(0xFF0A0A0F)
private val HubCard = Color(0xFF181822)
private val YtRed = Color(0xFFFF0033)
private val ApplePink = Color(0xFFFA2D48)

@Composable
fun HubScreen() {
    var mode by remember { mutableIntStateOf(2) }
    var searchText by remember { mutableStateOf("") }

    var ytUrl by remember { mutableStateOf("https://music.youtube.com") }
    var appleUrl by remember { mutableStateOf("https://music.apple.com") }

    var ytWebView by remember { mutableStateOf<WebView?>(null) }
    var appleWebView by remember { mutableStateOf<WebView?>(null) }

    fun runUnifiedSearch() {
        val q = searchText.trim()
        if (q.isEmpty()) return
        val encoded = URLEncoder.encode(q, "UTF-8")
        ytUrl = "https://music.youtube.com/search?q=$encoded"
        appleUrl = "https://music.apple.com/us/search?term=$encoded"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubBg)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val modes = listOf("YouTube", "Apple Music", "Merged")
            modes.forEachIndexed { idx, label ->
                val selected = mode == idx
                val activeColor = when (idx) {
                    0 -> YtRed
                    1 -> ApplePink
                    else -> Color(0xFF7C4DFF)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) activeColor else HubCard)
                        .clickable { mode = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else Color(0xFFB0B0C0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = { Text("Search song on YT + Apple...", color = Color.Gray, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ApplePink,
                    unfocusedBorderColor = Color(0xFF2B2B3A),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { runUnifiedSearch() },
                colors = ButtonDefaults.buttonColors(containerColor = ApplePink),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 15.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
            }
        }

        Spacer(Modifier.height(8.dp))

        when (mode) {
            0 -> {
                WebPlayerPane(
                    title = "YouTube Music",
                    accent = YtRed,
                    url = ytUrl,
                    webView = ytWebView,
                    onWebViewReady = { ytWebView = it },
                    modifier = Modifier.weight(1f)
                )
            }

            1 -> {
                WebPlayerPane(
                    title = "Apple Music",
                    accent = ApplePink,
                    url = appleUrl,
                    webView = appleWebView,
                    onWebViewReady = { appleWebView = it },
                    modifier = Modifier.weight(1f)
                )
            }

            else -> {
                WebPlayerPane(
                    title = "YouTube Music",
                    accent = YtRed,
                    url = ytUrl,
                    webView = ytWebView,
                    onWebViewReady = { ytWebView = it },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.height(6.dp))
                WebPlayerPane(
                    title = "Apple Music",
                    accent = ApplePink,
                    url = appleUrl,
                    webView = appleWebView,
                    onWebViewReady = { appleWebView = it },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebPlayerPane(
    title: String,
    accent: Color,
    url: String,
    webView: WebView?,
    onWebViewReady: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(HubCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.2f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row {
                IconButton(
                    onClick = { if (webView?.canGoBack() == true) webView.goBack() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { webView?.reload() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    tag = url
                    loadUrl(url)
                    onWebViewReady(this)
                }
            },
            update = { view ->
                if (view.tag != url) {
                    view.tag = url
                    view.loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
