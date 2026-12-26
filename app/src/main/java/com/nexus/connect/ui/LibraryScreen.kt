package com.nexus.connect.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.library.LocalGame
import com.nexus.connect.library.QueueItem
import com.nexus.connect.library.RemoteGame
import com.nexus.connect.transfers.TransferDirection
import com.nexus.connect.transfers.TransferState
import com.nexus.connect.transfers.TransferTask
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(app: AppContainer, onBackToGamepad: () -> Unit = {}) {
    val accent = LocalNexusAccent.current
    val repo = app.libraryRepository
    val transfers = app.transferManager
    val games by repo.games.collectAsStateWithLifecycle()
    val queue by repo.queue.collectAsStateWithLifecycle()
    val localGames by repo.localGames.collectAsStateWithLifecycle()
    val loading by repo.loading.collectAsStateWithLifecycle()
    val error by repo.error.collectAsStateWithLifecycle()
    val lastRefreshed by repo.lastRefreshed.collectAsStateWithLifecycle()
    val tasks by transfers.tasks.collectAsStateWithLifecycle()
    val snapshot by app.connectionManager.snapshot.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            repo.addLocalUris(uris)
            message = "Added ${uris.size} phone game(s) to the local index."
        }
    }

    LaunchedEffect(snapshot.connected, snapshot.sessionId) {
        if (snapshot.connected) {
            repo.refresh()
        }
    }

    Box(Modifier.fillMaxSize().background(NexusBg), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1040.dp).fillMaxSize()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                NexusSectionHeader(
                    "Library",
                    "Browse the NEXUS Engine library, index phone games via the file picker, and manage verified transfers.",
                    onBackToGamepad = onBackToGamepad
                )
                Spacer(Modifier.height(12.dp))
                ChipRow {
                    NexusChip("NEXUS library" + if (games.isNotEmpty()) " · ${games.size}" else "", selected = tab == 0, onClick = { tab = 0 })
                    NexusChip("This phone" + if (localGames.isNotEmpty()) " · ${localGames.size}" else "", selected = tab == 1, onClick = { tab = 1 })
                    val activeCount = tasks.count { !it.state.isFinished }
                    NexusChip("Transfers" + if (activeCount > 0) " · $activeCount active" else if (tasks.isNotEmpty()) " · ${tasks.size}" else "", selected = tab == 2, onClick = { tab = 2 })
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                            Text(message, color = NexusText, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                            IconButton(onClick = { message = "" }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = NexusMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            when (tab) {
                0 -> RemoteLibraryTab(
                    app = app, games = games, queue = queue, loading = loading, error = error,
                    connected = snapshot.connected, lastRefreshed = lastRefreshed, tasks = tasks,
                    onRefresh = { scope.launch { repo.refresh() } },
                    onDownload = { game ->
                        val existing = transfers.tasks.value.any {
                            it.direction == TransferDirection.DOWNLOAD && it.gameId == game.id && !it.state.isFinished
                        }
                        if (existing) {
                            message = "\"${game.title}\" already has an active download."
                        } else {
                            transfers.enqueueDownload(game.id, game.title, game.sizeBytes, game.sha256)
                            message = "Queued download: ${game.title}. Track progress and pause/resume in Transfers."
                        }
                    },
                    onQueueOnPc = { game ->
                        scope.launch {
                            message = runCatching { repo.queueOnPc(game.id) }.getOrDefault("Could not queue game")
                        }
                    },
                    onRemoveQueue = { item ->
                        scope.launch { message = repo.removeQueueItem(item.id) }
                    }
                )
                1 -> PhoneLibraryTab(
                    localGames = localGames, connected = snapshot.connected, tasks = tasks,
                    onAdd = { picker.launch(arrayOf("*/*")) },
                    onSend = { game ->
                        transfers.enqueueUpload(Uri.parse(game.uri), game.name, game.sizeBytes)
                        message = "Queued upload: ${game.name}. Track progress and pause/resume in Transfers."
                    },
                    onSendAll = {
                        localGames.forEach { game ->
                            transfers.enqueueUpload(Uri.parse(game.uri), game.name, game.sizeBytes)
                        }
                        if (localGames.isNotEmpty()) {
                            message = "Queued ${localGames.size} phone game(s) for upload. Track progress in Transfers."
                        }
                    },
                    onRemove = { game ->
                        repo.removeLocalGame(game.uri)
                        message = "Removed ${game.name} from the local index."
                    }
                )
                else -> TransfersTab(
                    tasks = tasks,
                    onPause = transfers::pause,
                    onResume = transfers::resume,
                    onCancel = transfers::cancel,
                    onClearFinished = transfers::clearFinished,
                    downloadDir = transfers.downloadDir.absolutePath
                )
            }
        }
    }
}

@Composable
private fun RemoteLibraryTab(
    app: AppContainer,
    games: List<RemoteGame>,
    queue: List<QueueItem>,
    loading: Boolean,
    error: String,
    connected: Boolean,
    lastRefreshed: Long,
    tasks: List<TransferTask>,
    onRefresh: () -> Unit,
    onDownload: (RemoteGame) -> Unit,
    onQueueOnPc: (RemoteGame) -> Unit,
    onRemoveQueue: (QueueItem) -> Unit
) {
    val accent = LocalNexusAccent.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    when {
                        !connected -> "Connect to NEXUS Engine in the Connection tab to browse its library."
                        lastRefreshed > 0 -> "Last refreshed just now · ${games.size} game(s)"
                        else -> "Remote library"
                    },
                    color = NexusMuted, fontSize = 12.sp, modifier = Modifier.weight(1f)
                )
                SecondaryAction("Refresh", onClick = onRefresh, enabled = connected && !loading, icon = Icons.Rounded.Refresh)
            }
        }
        if (!connected) {
            item { EmptyNotice("Not connected", "Pair with NEXUS Engine in Connection first. Once linked, your PC's catalog appears here.") }
        }
        if (error.isNotBlank() && connected) {
            item { ErrorNotice(error) }
        }
        if (loading && games.isEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp)
                }
            }
        }
        if (connected && !loading && games.isEmpty() && error.isBlank()) {
            item {
                EmptyNotice(
                    "No games in the NEXUS library yet",
                    "Add games on the PC, then refresh. You can also send homebrew or personally-owned files from this phone using the This phone tab. NEXUS Connect bundles no ROMs or BIOS files."
                )
            }
        }
        items(games, key = { "game-${it.id}" }) { game ->
            val downloadActive = tasks.any {
                it.direction == TransferDirection.DOWNLOAD && it.gameId == game.id && !it.state.isFinished
            }
            RemoteGameCard(
                app = app, game = game, connected = connected, downloadActive = downloadActive,
                onDownload = { onDownload(game) }, onQueueOnPc = { onQueueOnPc(game) }
            )
        }
        if (queue.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Queue on NEXUS Engine · ${queue.size}", color = NexusText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            items(queue, key = { "queue-${it.id}" }) { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp), color = NexusSurface,
                    border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.7f)), modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${item.id}. ${item.filename}", color = NexusText, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Status: ${item.status}", color = NexusMuted, fontSize = 11.sp)
                        }
                        IconButton(onClick = { onRemoveQueue(item) }) {
                            Icon(NexusIcons.DeleteOutline, contentDescription = "Remove from PC queue", tint = NexusAmber, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteGameCard(app: AppContainer, game: RemoteGame, connected: Boolean, downloadActive: Boolean, onDownload: () -> Unit, onQueueOnPc: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NexusSurface,
        border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EngineArtwork(
                    app = app,
                    artPath = game.coverUrl,
                    modifier = Modifier.width(78.dp).height(110.dp)
                )
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (game.favorite) {
                            Icon(Icons.Rounded.Star, contentDescription = "Favorite", tint = NexusAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(game.title, color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        listOfNotNull(
                            game.platform.takeIf { it.isNotBlank() },
                            game.genre.takeIf { it.isNotBlank() },
                            if (game.sizeBytes > 0) formatBytesShort(game.sizeBytes) else null,
                            game.status.takeIf { it.isNotBlank() }
                        ).joinToString(" · ").ifBlank { "No metadata" },
                        color = NexusMuted, fontSize = 12.sp
                    )
                }
                if (game.sha256.length >= 12) {
                    Pill("SHA-256 ${game.sha256.take(8)}…", NexusMuted)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryAction(
                    when {
                        downloadActive -> "Downloading…"
                        game.sizeBytes > 0 -> "Download · ${formatBytesShort(game.sizeBytes)}"
                        else -> "Download"
                    },
                    onClick = onDownload,
                    enabled = connected && !downloadActive,
                    icon = NexusIcons.Download,
                    modifier = Modifier.weight(1.15f)
                )
                SecondaryAction(
                    "Queue on PC", onClick = onQueueOnPc, enabled = connected,
                    icon = NexusIcons.PlaylistAdd, modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PhoneLibraryTab(
    localGames: List<LocalGame>,
    connected: Boolean,
    tasks: List<TransferTask>,
    onAdd: () -> Unit,
    onSend: (LocalGame) -> Unit,
    onSendAll: () -> Unit,
    onRemove: (LocalGame) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            NexusCard(
                title = "Games on this phone",
                subtitle = "Pick files with Android's document picker. Only the files you select are readable — no broad storage permission is requested."
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PrimaryAction("Add phone games", onClick = onAdd, icon = Icons.Rounded.Add, modifier = Modifier.weight(1f))
                    SecondaryAction(
                        "Send all to PC", onClick = onSendAll,
                        enabled = connected && localGames.isNotEmpty(), icon = NexusIcons.Upload, modifier = Modifier.weight(1f)
                    )
                }
                if (!connected && localGames.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Connect in the Connection tab to send files to NEXUS Engine.", color = NexusAmber, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Uploads are hashed with SHA-256 on the phone, sent in resumable chunks, re-hashed by NEXUS Engine, then queued on the PC. NEXUS Connect does not bundle any copyrighted ROMs or BIOS files.",
                    color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp
                )
            }
        }
        if (localGames.isEmpty()) {
            item { EmptyNotice("No phone games indexed", "Tap “Add phone games” and choose your own legally obtained files (homebrew, backups you own, or demos).") }
        }
        items(localGames, key = { it.uri }) { game ->
            val active = tasks.any {
                it.direction == TransferDirection.UPLOAD && it.localUri == game.uri && !it.state.isFinished
            }
            Surface(
                shape = RoundedCornerShape(16.dp), color = NexusSurface,
                border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.75f)), modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(game.name, color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (game.sizeBytes > 0) formatBytesShort(game.sizeBytes) + " · selected from phone storage"
                                else "Size is resolved while hashing · selected from phone storage",
                                color = NexusMuted, fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = { onRemove(game) }) {
                            Icon(NexusIcons.DeleteOutline, contentDescription = "Remove from local index", tint = NexusMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PrimaryAction(
                            if (active) "Upload in progress…" else "Send to NEXUS Engine",
                            onClick = { onSend(game) },
                            enabled = connected && !active,
                            icon = NexusIcons.Upload,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransfersTab(
    tasks: List<TransferTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onClearFinished: () -> Unit,
    downloadDir: String
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Downloads are saved to app storage: $downloadDir",
                    color = NexusMuted, fontSize = 11.sp, modifier = Modifier.weight(1f)
                )
                SecondaryAction(
                    "Clear finished", onClick = onClearFinished,
                    enabled = tasks.any { it.state.isFinished }, icon = NexusIcons.DeleteOutline
                )
            }
        }
        if (tasks.isEmpty()) {
            item { EmptyNotice("No transfers yet", "Download games from the NEXUS library or send phone games to the PC. Progress, pause/resume, cancel and SHA-256 verification appear here.") }
        }
        items(tasks, key = { it.id }) { task ->
            TransferCard(task, onPause, onResume, onCancel)
        }
    }
}

@Composable
private fun TransferCard(task: TransferTask, onPause: (String) -> Unit, onResume: (String) -> Unit, onCancel: (String) -> Unit) {
    val accent = LocalNexusAccent.current
    val color = when (task.state) {
        TransferState.COMPLETED -> NexusGreen
        TransferState.FAILED -> NexusRed
        TransferState.CANCELLED -> NexusMuted
        TransferState.PAUSED -> NexusAmber
        TransferState.QUEUED -> NexusMuted
        else -> accent
    }
    Surface(
        shape = RoundedCornerShape(16.dp), color = NexusSurface,
        border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.75f)), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (task.direction == TransferDirection.DOWNLOAD) NexusIcons.Download else NexusIcons.Upload,
                    contentDescription = null, tint = color, modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    task.title, color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Pill(task.stateLabel, color)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(NexusOutline)
            ) {
                Box(
                    Modifier.fillMaxWidth(task.progress.coerceIn(0f, 1f)).fillMaxHeight().background(color)
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        task.totalBytes > 0 -> "${formatBytesShort(task.bytesDone)} / ${formatBytesShort(task.totalBytes)} · ${(task.progress * 100).toInt()}%"
                        task.bytesDone > 0 -> formatBytesShort(task.bytesDone)
                        else -> "Waiting for metadata"
                    },
                    color = NexusMuted, fontSize = 11.sp, modifier = Modifier.weight(1f)
                )
                if (task.direction == TransferDirection.UPLOAD && task.state.isActive && task.state != TransferState.QUEUED) {
                    Text("Resumable", color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (task.message.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(task.message, color = if (task.state == TransferState.FAILED) NexusRed else NexusMuted, fontSize = 12.sp)
            }
            if (task.direction == TransferDirection.DOWNLOAD && task.state == TransferState.COMPLETED && !task.localPath.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("Saved: ${task.localPath}", color = NexusGreen.copy(alpha = 0.85f), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (task.state.isActive || task.state == TransferState.PAUSED || task.state == TransferState.FAILED) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    when {
                        task.state.isActive -> {
                            SecondaryAction("Pause", onClick = { onPause(task.id) }, icon = NexusIcons.Pause, modifier = Modifier.weight(1f))
                            SecondaryAction("Cancel", onClick = { onCancel(task.id) }, tint = NexusRed, modifier = Modifier.weight(1f))
                        }
                        task.state == TransferState.PAUSED || task.state == TransferState.FAILED -> {
                            PrimaryAction(
                                if (task.state == TransferState.PAUSED) "Resume" else "Retry",
                                onClick = { onResume(task.id) }, icon = Icons.Rounded.Refresh, modifier = Modifier.weight(1f)
                            )
                            SecondaryAction("Cancel", onClick = { onCancel(task.id) }, tint = NexusRed, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotice(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = NexusSurface,
        border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.7f)), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(body, color = NexusMuted, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun ErrorNotice(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp), color = NexusRed.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, NexusRed.copy(alpha = 0.4f)), modifier = Modifier.fillMaxWidth()
    ) {
        Text(message, color = NexusRed, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
    }
}
