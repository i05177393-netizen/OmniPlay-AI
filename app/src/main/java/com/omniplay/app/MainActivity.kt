package com.omniplay.app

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
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp

private val DarkBg = Color(0xFF0A0A0F)
private val CardBg = Color(0xFF181822)
private val AccentPink = Color(0xFFFA2D48)

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentPink,
                    background = DarkBg,
                    surface = CardBg
                )
            ) {
                OmniPlayApp()
            }
        }
    }
}

@Composable
private fun OmniPlayApp() {
    val tabs = listOf(
        NavTab("Music", Icons.Rounded.MusicNote),
        NavTab("YT+Apple", Icons.Rounded.PlayCircle),
        NavTab("AI", Icons.Rounded.AutoAwesome),
        NavTab("Settings", Icons.Rounded.Settings)
    )
    var selectedIndex by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = DarkBg,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF12121A)) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedIndex == index,
                        onClick = { selectedIndex = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AccentPink,
                            selectedTextColor = AccentPink,
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray,
                            indicatorColor = AccentPink.copy(alpha = 0.15f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedIndex) {
                0 -> MusicScreen()
                1 -> HubScreen()
                2 -> AiScreen(onOpenSettings = { selectedIndex = 3 })
                else -> SettingsScreen()
            }
        }
    }
}
