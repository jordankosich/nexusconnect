package com.nexus.connect.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.BuildConfig
import com.nexus.connect.rgb.RgbEngine
import com.nexus.connect.rgb.RgbMode
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ControllerTheme
import com.nexus.connect.themes.effectiveThemeId
import kotlinx.coroutines.isActive

private data class AppDestination(val key: String, val label: String, val description: String, val icon: ImageVector)

private val destinations = listOf(
    AppDestination("controller", "Controller", "Touch controls and live game status", NexusIcons.SportsEsports),
    AppDestination("library", "Game library", "Browse NEXUS Engine games and transfers", NexusIcons.VideoLibrary),
    AppDestination("performance", "Performance", "Live engine and controller telemetry", NexusIcons.Speed),
    AppDestination("settings", "Settings", "Controller, themes, lighting and profiles", NexusIcons.Tune),
    AppDestination("connect", "Connect", "Pair with the NEXUS Engine desktop app", NexusIcons.Wifi)
)

@Composable
fun NexusRoot(app: AppContainer) {
    val context = LocalContext.current
    val config by app.controllerRepository.config.collectAsStateWithLifecycle()
    val themePreference by app.settingsRepository.controllerThemePreference.collectAsStateWithLifecycle()
    val themes by app.themeRepository.themes.collectAsStateWithLifecycle()
    val rgb by app.rgbRepository.settings.collectAsStateWithLifecycle()
    val performance by app.performanceRepository.snapshot.collectAsStateWithLifecycle()
    val activeThemeId = effectiveThemeId(themePreference, config.themeId)
    val theme = themes.firstOrNull { it.id == activeThemeId } ?: BuiltInThemes.byId(activeThemeId)
    var tabKey by rememberSaveable { mutableStateOf("controller") }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var quitMenuOpen by rememberSaveable { mutableStateOf(false) }
    var rgbTimeMs by remember { mutableLongStateOf(0L) }

    androidx.compose.runtime.LaunchedEffect(rgb.enabled, rgb.mode, rgb.speed, rgb.brightness) {
        if (rgb.animates) {
            while (isActive) {
                withFrameNanos { rgbTimeMs = it / 1_000_000L }
            }
        }
    }
    val brandColor = if (rgb.enabled && rgb.mode != RgbMode.OFF && theme.rgbLighting) {
        Color(RgbEngine.colorAt(rgb, theme, rgbTimeMs, 0f).toInt())
    } else {
        Color(theme.accent)
    }
    androidx.compose.runtime.LaunchedEffect(theme.accent) {
        NexusLauncherIcon.update(context, theme)
    }

    NexusTheme(accent = brandColor, theme = theme) {
        Box(Modifier.fillMaxSize().background(NexusBg)) {
            BackHandler(enabled = menuOpen || quitMenuOpen || tabKey != "controller") {
                when {
                    quitMenuOpen -> quitMenuOpen = false
                    menuOpen -> menuOpen = false
                    else -> tabKey = "controller"
                }
            }
            AnimatedContent(
                targetState = tabKey,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "NEXUS screen fade"
            ) { destination ->
                when (destination) {
                    "controller" -> ControllerScreen(
                        app = app,
                        brandColor = brandColor,
                        onOpenNavigation = { menuOpen = true },
                        onOpenConnection = { tabKey = "connect" },
                        onOpenQuitMenu = { quitMenuOpen = true }
                    )
                    "library" -> LibraryScreen(app, onBackToGamepad = { tabKey = "controller" })
                    "performance" -> PerformanceScreen(app, onBackToGamepad = { tabKey = "controller" })
                    "settings" -> SettingsScreen(app)
                    "connect" -> ConnectionScreen(app, onBackToGamepad = { tabKey = "controller" })
                    else -> ControllerScreen(
                        app = app,
                        brandColor = brandColor,
                        onOpenNavigation = { menuOpen = true },
                        onOpenConnection = { tabKey = "connect" },
                        onOpenQuitMenu = { quitMenuOpen = true }
                    )
                }
            }

            AnimatedVisibility(
                visible = menuOpen,
                enter = fadeIn() + scaleIn(initialScale = 0.98f),
                exit = fadeOut() + scaleOut(targetScale = 0.98f),
                modifier = Modifier.fillMaxSize()
            ) {
                NavigationScreen(
                    theme = theme,
                    brandColor = brandColor,
                    currentDestination = tabKey,
                    onClose = { menuOpen = false },
                    onSelect = { key ->
                        tabKey = key
                        menuOpen = false
                    }
                )
            }

            if (tabKey != "controller" && !menuOpen) {
                Surface(
                    onClick = { menuOpen = true },
                    shape = RoundedCornerShape(14.dp),
                    color = NexusSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, NexusOutline),
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(NexusIcons.Navigation, contentDescription = "Open navigation", tint = brandColor, modifier = Modifier.size(19.dp))
                    }
                }
            }

            if (quitMenuOpen) {
                AlertDialog(
                    onDismissRequest = { quitMenuOpen = false },
                    containerColor = NexusSurface,
                    titleContentColor = NexusText,
                    textContentColor = NexusMuted,
                    title = { Text("Game menu") },
                    text = {
                        Text(
                            if (performance.game?.native == true) {
                                "A NEXUS native core is running, but the current Engine Connect API does not expose a quit command. " +
                                    "Quit it from NEXUS Engine on the desktop."
                            } else {
                                "Quit is available only for NEXUS native cores. No native core is currently running."
                            }
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { quitMenuOpen = false }) {
                            Text("Close", color = NexusMuted)
                        }
                    }
                )
            }
            }
    }
}

@Composable
private fun NavigationScreen(
    theme: ControllerTheme,
    brandColor: Color,
    currentDestination: String,
    onClose: () -> Unit,
    onSelect: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(NexusBg.copy(alpha = 0.98f))
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NexusBrandLockup(brandColor, Color(theme.textColor), BuildConfig.VERSION_NAME)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose) {
                Icon(NexusIcons.DeleteOutline, contentDescription = "Close navigation", tint = Color(theme.mutedColor))
            }
        }
        Spacer(Modifier.height(32.dp))
        Text("NEXUS CONNECT", color = Color(theme.mutedColor), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
        Text("Choose a destination", color = Color(theme.textColor), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(18.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(destinations) { destination ->
                val selected = currentDestination == destination.key
                Surface(
                    onClick = { onSelect(destination.key) },
                    shape = RoundedCornerShape(20.dp),
                    color = if (selected) brandColor.copy(alpha = 0.12f) else NexusSurface,
                    border = BorderStroke(1.dp, if (selected) brandColor.copy(alpha = 0.62f) else NexusOutline),
                    modifier = Modifier.width(230.dp).height(156.dp)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(destination.icon, contentDescription = null, tint = brandColor, modifier = Modifier.size(34.dp))
                        Column {
                            Text(destination.label, color = Color(theme.textColor), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(3.dp))
                            Text(destination.description, color = Color(theme.mutedColor), fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NexusBrandLockup(accent: Color, text: Color, version: String) {
    Column {
        Text("NNXXSS", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.15.sp, lineHeight = 18.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Connect", color = text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp, lineHeight = 12.sp)
            Spacer(Modifier.width(8.dp))
            Text("v$version", color = NexusMuted, fontSize = 10.sp)
        }
    }
}
