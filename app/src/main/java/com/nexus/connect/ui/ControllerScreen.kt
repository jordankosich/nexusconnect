package com.nexus.connect.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.BuildConfig
import com.nexus.connect.controller.ControllerCanvasView
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.effectiveThemeId
import kotlinx.coroutines.isActive

@Composable
fun ControllerScreen(
    app: AppContainer,
    brandColor: Color,
    onOpenNavigation: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenQuitMenu: () -> Unit
) {
    val config by app.controllerRepository.config.collectAsStateWithLifecycle()
    val themePreference by app.settingsRepository.controllerThemePreference.collectAsStateWithLifecycle()
    val themes by app.themeRepository.themes.collectAsStateWithLifecycle()
    val rgb by app.rgbRepository.settings.collectAsStateWithLifecycle()
    val connection by app.connectionManager.snapshot.collectAsStateWithLifecycle()
    val perf by app.performanceRepository.snapshot.collectAsStateWithLifecycle()
    val showGameArtBackground by app.settingsRepository.showGameArtBackground.collectAsStateWithLifecycle()
    val showGameBoxArt by app.settingsRepository.showGameBoxArt.collectAsStateWithLifecycle()
    val activeThemeId = effectiveThemeId(themePreference, config.themeId)
    val theme = themes.firstOrNull { it.id == activeThemeId } ?: BuiltInThemes.byId(activeThemeId)
    val game = perf.game
    val artPath = game?.coverUrl
    val artBackgroundVisible = showGameArtBackground && !artPath.isNullOrBlank()
    val configuration = LocalConfiguration.current
    val artworkOffset = if (configuration.screenWidthDp > configuration.screenHeightDp) {
        (-configuration.screenHeightDp * 0.22f).dp
    } else {
        (-configuration.screenHeightDp * 0.06f).dp
    }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var rgbTimeMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(game?.title, game?.platform) {
        app.profileRepository.onGameChanged(game?.title, game?.platform)
    }
    LaunchedEffect(config) {
        app.engine.updateConfig(config)
    }
    LaunchedEffect(rgb.enabled, rgb.mode, rgb.speed, rgb.brightness) {
        if (rgb.animates) {
            while (isActive) {
                withFrameNanos { rgbTimeMs = it / 1_000_000L }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AnimatedVisibility(
            visible = artBackgroundVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                EngineArtwork(
                    app = app,
                    artPath = artPath,
                    modifier = Modifier.fillMaxSize().blur(24.dp),
                    contentDescription = "Blurred game artwork",
                    blurred = true
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)))
            }
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                ControllerCanvasView(context).also { view ->
                    view.attachEngine(app.engine)
                    view.onOffsetsEdited = { offsets ->
                        app.updateController { it.copy(layoutOffsets = offsets) }
                    }
                    view.setTransparent(artBackgroundVisible)
                }
            },
            update = { view ->
                view.setTransparent(artBackgroundVisible)
                view.updateState(
                    newTheme = theme,
                    newRgb = rgb,
                    newConfig = config,
                    newRgbTimeMs = rgbTimeMs,
                    newEditMode = editMode,
                    newHaptics = config.haptics
                )
            }
        )

        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            NexusBrandLockup(brandColor, Color(theme.textColor), BuildConfig.VERSION_NAME)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TopControllerAction(
                    icon = NexusIcons.Navigation,
                    label = "Open navigation",
                    tint = brandColor,
                    onClick = onOpenNavigation
                )
                TopControllerAction(
                    icon = NexusIcons.Menu,
                    label = "Open game menu",
                    tint = Color(theme.textColor),
                    onClick = onOpenQuitMenu
                )
                TopControllerAction(
                    icon = NexusIcons.SportsEsports,
                    label = "Connect controller",
                    tint = Color(theme.textColor),
                    onClick = onOpenConnection
                )
                TopControllerAction(
                    icon = NexusIcons.Edit,
                    label = if (editMode) "Finish editing layout" else "Edit layout",
                    tint = if (editMode) brandColor else Color(theme.textColor),
                    onClick = { editMode = !editMode }
                )
            }
        }

        AnimatedVisibility(
            visible = showGameBoxArt && game != null && !artPath.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center).offset(y = artworkOffset)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(132.dp)
                    .background(Color(0xE6080B12), RoundedCornerShape(16.dp))
                    .padding(9.dp)
            ) {
                EngineArtwork(
                    app = app,
                    artPath = artPath,
                    modifier = Modifier
                        .width(114.dp)
                        .height(138.dp)
                        .background(Color(0xFF080B12), RoundedCornerShape(11.dp))
                        .clip(RoundedCornerShape(11.dp)),
                    contentDescription = "${game?.title} box art"
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = game?.title.orEmpty(),
                    color = Color(theme.textColor),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF080B12).copy(alpha = 0.82f),
            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                StatusDot(
                    if (connection.udpConnected && connection.sessionActive) NexusGreen else NexusMuted,
                    7
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    when {
                        connection.udpConnected && connection.sessionActive -> "Controller linked"
                        connection.connected -> "Waiting for NEXUS Engine"
                        else -> "Not connected"
                    },
                    color = NexusText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (editMode) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF080B12).copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 62.dp)
            ) {
                Text(
                    "Drag a control group to reposition it.",
                    color = Color(theme.textColor),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun TopControllerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF080B12).copy(alpha = 0.76f),
        border = androidx.compose.foundation.BorderStroke(1.dp, NexusOutline.copy(alpha = 0.78f)),
        modifier = Modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        }
    }
}
