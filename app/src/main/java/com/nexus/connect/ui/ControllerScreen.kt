package com.nexus.connect.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawRoundRect
import androidx.compose.ui.graphics.drawscope.drawRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.layer.graphicsLayer
import androidx.compose.ui.graphics.drawscope.RenderEffect
import androidx.compose.ui.graphics.shader.Shader
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.connection.ConnectionSnapshot
import com.nexus.connect.controller.ButtonSlot
import com.nexus.connect.controller.ControllerCanvasView
import com.nexus.connect.controller.ControllerInputEngine
import com.nexus.connect.controller.LayoutType
import com.nexus.connect.performance.PerformanceSnapshot
import com.nexus.connect.rgb.RgbMode
import com.nexus.connect.shared_protocol.PadState
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ControllerTheme
import com.nexus.connect.ui.NexusIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun ControllerScreen(app: AppContainer) {
    val context = LocalContext.current
    val config by app.controllerRepository.config.collectAsStateWithLifecycle()
    val themes by app.themeRepository.themes.collectAsStateWithLifecycle()
    val rgb by app.rgbRepository.settings.collectAsStateWithLifecycle()
    val connection by app.connectionManager.snapshot.collectAsStateWithLifecycle()
    val perf by app.performanceRepository.snapshot.collectAsStateWithLifecycle()
    val profiles by app.profileRepository.profilesFlow.collectAsStateWithLifecycle()
    val activeProfileId by app.profileRepository.activeProfileId.collectAsStateWithLifecycle()
    val showGameInfo by app.settingsRepository.showGameInfo.collectAsStateWithLifecycle()

    val theme = themes.firstOrNull { it.id == config.themeId } ?: BuiltInThemes.byId(config.themeId)
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var rgbTimeMs by remember { mutableLongStateOf(0L) }
    val latestState = remember { mutableStateOf(PadState()) }

    // Game art bitmap (loaded asynchronously)
    var gameArtBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var gameArtUrl by remember { mutableStateOf<String?>(null) }

    // Scrolling title animation
    var titleOffset by remember { mutableFloat(0f) }
    var titleWidth by remember { mutableFloat(0f) }

    // Adaptive per-game profile switching driven by NEXUS Engine's running game.
    LaunchedEffect(perf.game?.title, perf.game?.platform) {
        app.profileRepository.onGameChanged(perf.game?.title, perf.game?.platform)
    }
    LaunchedEffect(config) {
        app.engine.updateConfig(config)
    }

    // RGB animation clock.
    LaunchedEffect(rgb.enabled, rgb.mode, rgb.speed, rgb.brightness) {
        while (isActive) {
            if (rgb.animates) {
                withFrameNanos { frameNs -> rgbTimeMs = frameNs / 1_000_000L }
            } else {
                delay(350)
                rgbTimeMs = System.nanoTime() / 1_000_000L
            }
        }
    }

    // Load cover art when game changes
    LaunchedEffect(perf.game) {
        gameArtBitmap = null
        gameArtUrl = null
        val game = perf.game
        if (game != null) {
            val coverPath = game.cover
            if (coverPath != null && coverPath.isNotEmpty()) {
                gameArtUrl = coverPath
                loadCoverArt(context, coverPath) { bitmap ->
                    gameArtBitmap = bitmap
                }
            }
        }
    }

    // Read live button / stick state from the input engine for visual feedback.
    val engine: ControllerInputEngine = app.engine

    Box(Modifier.fillMaxSize().background(Color(theme.backgroundTop))) {
        // ------------------------------------------------------------------
        // Blurred game art background (full screen, behind controller)
        // ------------------------------------------------------------------
        if (gameArtBitmap != null) {
            BlurredGameArt(
                bitmap = gameArtBitmap,
                modifier = Modifier.fillMaxSize(),
                blurAmount = 25f
            )
            Box(
                modifier = Modifier.fillMaxSize(),
                background = Color(0xFF000000).copy(alpha = 0.35f)
            )
        }

        // ------------------------------------------------------------------
        // Game title + info overlay (centered, scrolling)
        // ------------------------------------------------------------------
        val game = perf.game
        if (game != null && gameArtBitmap != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ScrollingGameTitle(
                    title = game.title,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    theme = theme
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${game.platform}${if (game.native) " · Native" else ""}",
                    color = Color(theme.mutedColor),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // ------------------------------------------------------------------
        // Controller surface: handles input and draws with the active theme.
        // Transparent when game art is present so blurred art shows through.
        // ------------------------------------------------------------------
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ControllerCanvasView(ctx).also { view ->
                    view.attachEngine(engine)
                    view.onOffsetsEdited = { offsets ->
                        app.updateController { it.copy(layoutOffsets = offsets) }
                    }
                    view.setTransparent(gameArtBitmap != null)
                }
            },
            update = { view ->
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

        // ------------------------------------------------------------------
        // Game menu + power off buttons (top-right, above connection pill)
        // ------------------------------------------------------------------
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            SecondaryAction(
                text = "Game Menu",
                icon = NexusIcons.Tune,
                onClick = { /* open game menu */ },
                enabled = game != null
            )
            Spacer(Modifier.height(8.dp))
            SecondaryAction(
                text = "Power Off",
                icon = NexusIcons.Power,
                onClick = { /* power off */ },
                tint = Color(0xFFFF5C77)
            )
        }

        // ------------------------------------------------------------------
        // Minimal connection status pill (top-right, non-obstructive)
        // ------------------------------------------------------------------
        if (connection.connected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(fromTop = 80.dp, end = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(theme.panel).copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, Color(theme.outlineColor)),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        StatusDot(if (connection.udpConnected && connection.sessionActive) Color(0xFF62E38A) else Color(theme.mutedColor), 6)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (connection.udpConnected && connection.sessionActive) "Linked" else "Paired",
                            color = Color(theme.textColor),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (editMode) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color(theme.panel).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(theme.accent).copy(alpha = 0.6f))
            ) {
                Text(
                    "Drag the D-pad, face cluster, sticks, center buttons or shoulders to reposition. Offsets are saved to your active profile.",
                    color = Color(theme.textColor),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        if (!editMode && rgb.enabled && rgb.mode != RgbMode.OFF) {
            Row(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(if (connection.udpConnected && connection.sessionActive) Color(0xFF62E38A) else Color(theme.mutedColor), 7)
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        connection.udpConnected && connection.sessionActive -> "Controller linked"
                        connection.connected -> "Waiting for receiver…"
                        else -> "Not connected"
                    },
                    color = Color(theme.mutedColor),
                    fontSize = 11.sp
                )
            }
        }
    }
}

/** Scrolling game title that moves left-to-right when text is too wide. */
@Composable
private fun ScrollingGameTitle(
    title: String,
    modifier: Modifier = Modifier,
    theme: ControllerTheme
) {
    var offset by remember { mutableFloat(0f) }
    var width by remember { mutableFloat(0f) }

    Box(
        modifier = modifier
            .onSizeChanged { size ->
                width = size.width.toFloat()
            }
    ) {
        Text(
            text = title,
            color = Color(theme.textColor),
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
        )
    }

    // Animate scroll when text is wider than screen
    LaunchedEffect(title, width) {
        if (width > 0f && width > 200f) {
            var currentOffset = 0f
            while (isActive) {
                offset = currentOffset
                currentOffset -= 1f
                if (currentOffset < -(width + 200f)) {
                    currentOffset = 200f
                }
                delay(16)
            }
        } else {
            offset = 0f
        }
    }
}

/** Draws a bitmap blurred behind the controller. */
@Composable
private fun BlurredGameArt(
    bitmap: android.graphics.Bitmap,
    modifier: Modifier = Modifier,
    blurAmount: Float = 25f
) {
    val imageBitmap = androidx.compose.ui.graphics.ImageBitmap(bitmap)
    androidx.compose.foundation.Image(
        imageBitmap = imageBitmap,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        colorFilter = ColorFilter.tint(Color(0xFFFFFFFF).copy(alpha = 0.6f)),
        modifier = modifier
            .graphicsLayer {
                renderEffect = androidx.compose.ui.graphics.drawscope.RenderEffect.createBlurEffect(blurAmount, blurAmount, androidx.compose.ui.graphics.shader.Shader.TileMode.CLAMP)
            },
        contentDescription = "Game cover art"
    )
}

/** Load cover art bitmap asynchronously. */
private fun loadCoverArt(context: android.content.Context, path: String, callback: (Bitmap) -> Unit) {
    kotlinx.coroutines.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val bitmap = android.graphics.BitmapFactory.decodeFile(path)
            if (bitmap != null) {
                val maxSize = 1024f
                val w = bitmap.width.toFloat()
                val h = bitmap.height.toFloat()
                var scale = 1f
                if (w > maxSize || h > maxSize) {
                    scale = maxSize / max(w, h)
                }
                val scaled = if (scale < 1f) {
                    android.graphics.Bitmap.createScaledBitmap(
                        bitmap,
                        (w * scale).toInt(),
                        (h * scale).toInt(),
                        true
                    )
                } else bitmap
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    callback(scaled)
                }
            }
        } catch (e: Exception) {
            // Ignore load errors
        }
    }
}