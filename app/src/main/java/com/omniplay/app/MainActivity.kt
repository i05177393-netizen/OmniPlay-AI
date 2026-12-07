package com.omniplay.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = GlassPink,
                    background = GlassDeepBg,
                    surface = Color(0xFF161626)
                )
            ) {
                OmniPlayApp()
            }
        }
    }
}

@Composable
private fun OmniPlayApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    var selectedIndex by remember { mutableIntStateOf(0) }
    var glassIntensity by remember {
        mutableFloatStateOf(prefs.getFloat(KEY_GLASS_INTENSITY, 0.7f))
    }

    val tabs = listOf(
        GlassNavItem("Play", Icons.Rounded.MusicNote),
        GlassNavItem("AI", Icons.Rounded.AutoAwesome),
        GlassNavItem("Settings", Icons.Rounded.Settings)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Live Liquid Orbs Glow Behind Entire App
        LiquidBackdrop(intensity = glassIntensity)

        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                LiquidGlassTabBar(
                    items = tabs,
                    selectedIndex = selectedIndex,
                    intensity = glassIntensity,
                    onSelect = { selectedIndex = it }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedIndex) {
                    0 -> MusicScreen()
                    1 -> AiScreen(
                        glassIntensity = glassIntensity,
                        onOpenSettings = { selectedIndex = 2 }
                    )
                    else -> SettingsScreen(
                        glassIntensity = glassIntensity,
                        onGlassIntensityChange = { glassIntensity = it }
                    )
                }
            }
        }
    }
}
