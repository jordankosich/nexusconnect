package com.nexus.connect.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ControllerTheme

private enum class SidebarTab(val key: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    GAMEPAD("controller", "Gamepad", NexusIcons.SportsEsports),
    LIBRARY("library", "Library", NexusIcons.VideoLibrary),
    PERFORMANCE("performance", "Game Diagnostics", NexusIcons.Speed),
    SETTINGS("settings", "Settings", NexusIcons.Tune),
    CONNECT("connect", "Phone Connect", NexusIcons.Wifi)
}

@Composable
fun NexusRoot(app: AppContainer) {
    val config by app.controllerRepository.config.collectAsStateWithLifecycle()
    val themes by app.themeRepository.themes.collectAsStateWithLifecycle()
    val theme = themes.firstOrNull { it.id == config.themeId } ?: BuiltInThemes.byId(config.themeId)

    NexusTheme(theme) {
        var tabKey by rememberSaveable { mutableStateOf("controller") }
        var sidebarOpen by remember { mutableStateOf(false) }
        var sideHandlePressed by remember { mutableStateOf(false) }
        val version = "1.0.0"
        val returnToGamepad: () -> Unit = { tabKey = "controller" }
        BackHandler(enabled = sidebarOpen || tabKey != "controller") {
            if (sidebarOpen) sidebarOpen = false else returnToGamepad()
        }

        Box(Modifier.fillMaxSize().background(Color(theme.backgroundTop))) {
            // ------------------------------------------------------------------
            // Main content: full-screen controller (priority, displays alone)
            // ------------------------------------------------------------------
            Column(Modifier.fillMaxSize()) {
                when (tabKey) {
                    "controller" -> ControllerScreen(app) {
                        tabKey = "performance"
                    }
                    "library" -> LibraryScreen(app, returnToGamepad)
                    "performance" -> PerformanceScreen(app, returnToGamepad)
                    "settings" -> SettingsScreen(app, returnToGamepad)
                    "connect" -> ConnectionScreen(app, returnToGamepad)
                    else -> ControllerScreen(app) {
                        tabKey = "performance"
                    }
                }
            }

            // Hold the left edge to reveal the navigation handle and open the drawer.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { sidebarOpen = true },
                            onPress = {
                                sideHandlePressed = true
                                try {
                                    awaitRelease()
                                } finally {
                                    sideHandlePressed = false
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                if (sideHandlePressed) {
                    Box(
                        Modifier
                            .padding(start = 4.dp)
                            .width(5.dp)
                            .height(72.dp)
                            .background(Color(theme.accent), RoundedCornerShape(4.dp))
                    )
                }
            }

            // ------------------------------------------------------------------
            // Sidebar drawer: opens from the held left edge
            // ------------------------------------------------------------------
            if (sidebarOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    // Dim overlay (tap to close)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF000000).copy(alpha = 0.4f))
                            .clickable { sidebarOpen = false }
                    )

                    SidebarDrawer(
                        app = app,
                        theme = theme,
                        version = version,
                        tabKey = tabKey,
                        onTabClick = { key ->
                            tabKey = key
                            sidebarOpen = false
                        },
                        onClose = { sidebarOpen = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarDrawer(
    app: AppContainer,
    theme: ControllerTheme,
    version: String,
    tabKey: String,
    onTabClick: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(320.dp)
            .verticalScroll(rememberScrollState())
            .background(Color(theme.backgroundBottom))
    ) {
        // Header with NEXUS Connect branding
        Column(
            modifier = Modifier
                .padding(top = 56.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(theme.panel).copy(alpha = 0.5f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = NexusIcons.SportsEsports,
                        contentDescription = "NEXUS",
                        tint = Color(theme.accent),
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        "NEXUS Connect",
                        color = Color(theme.textColor),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "v$version",
                        color = Color(theme.mutedColor),
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = NexusIcons.DeleteOutline,
                        contentDescription = "Close menu",
                        tint = Color(theme.mutedColor),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Menu items
            SidebarTab.entries.forEach { tab ->
                val selected = tabKey == tab.key
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) Color(theme.accent).copy(alpha = 0.15f) else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, Color(theme.accent).copy(alpha = 0.5f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable {
                            onTabClick(tab.key)
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) Color(theme.accent) else Color(theme.mutedColor),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            tab.label,
                            color = if (selected) Color(theme.accent) else Color(theme.textColor),
                            fontSize = 16.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(Modifier.fillMaxWidth())
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color(theme.outlineColor).copy(alpha = 0.3f)))
            }

            Spacer(Modifier.height(24.dp))

            // Connection status at bottom
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(theme.panel).copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Connection",
                        color = Color(theme.mutedColor),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    val connection = app.connectionManager.snapshot.collectAsStateWithLifecycle().value
                    val linked = connection.udpConnected && connection.sessionActive
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusDot(if (linked) Color(0xFF62E38A) else Color(theme.mutedColor), 8)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (linked) "Controller linked" else "Not connected",
                            color = Color(theme.textColor),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // Power off button
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFF5C77).copy(alpha = 0.15f),
                border = BorderStroke(1.dp, Color(0xFFFF5C77).copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = NexusIcons.Power,
                        contentDescription = "Power off",
                        tint = Color(0xFFFF5C77),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        "Power Off",
                        color = Color(0xFFFF5C77),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.fillMaxWidth())
                    Text(
                        "Shut down NEXUS Engine",
                        color = Color(theme.mutedColor),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}