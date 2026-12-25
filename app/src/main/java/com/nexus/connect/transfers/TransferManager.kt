package com.nexus.connect.transfers

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.nexus.connect.connection.ConnectionManager
import com.nexus.connect.networking.ApiEndpoint
import com.nexus.connect.networking.NexusApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class TransferDirection { UPLOAD, DOWNLOAD }

enum class TransferState {
    QUEUED, HASHING, UPLOADING, DOWNLOADING, VERIFYING, PAUSED, COMPLETED, FAILED, CANCELLED;

    val isActive: Boolean get() = this == QUEUED || this == HASHING || this == UPLOADING || this == DOWNLOADING || this == VERIFYING
    val isFinished: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

data class TransferTask(
    val id: String,
    val direction: TransferDirection,
    val title: String,
    val totalBytes: Long,
    val bytesDone: Long,
    val state: TransferState,
    val message: String = "",
    val remoteId: String? = null,
    val gameId: Int = 0,
    val localUri: String? = null,
    val localPath: String? = null,
    val sha256: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDone.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f

    val stateLabel: String
        get() = when (state) {
            TransferState.QUEUED -> "Queued"
            TransferState.HASHING -> "Hashing SHA-256"
            TransferState.UPLOADING -> "Uploading"
            TransferState.DOWNLOADING -> "Downloading"
            TransferState.VERIFYING -> "Verifying SHA-256"
            TransferState.PAUSED -> "Paused"
            TransferState.COMPLETED -> "Completed"
            TransferState.FAILED -> "Failed"
            TransferState.CANCELLED -> "Cancelled"
        }
}

/**
 * Persistent networking queue for verified library transfers.
 *
 * Uploads use resumable sessions (POST /api/transfers then chunk PUTs with
 * Content-Range); downloads use HTTP Range requests into app-specific external
 * storage and always verify the full SHA-256 before being marked complete.
 */
class TransferManager(
    context: Context,
    private val api: NexusApi,
    private val connection: ConnectionManager
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<TransferTask>>(emptyList())
    val tasks: StateFlow<List<TransferTask>> = _tasks
    private val jobs = ConcurrentHashMap<String, Job>()
    private val runIds = ConcurrentHashMap<String, Long>()
    private val runCounter = AtomicLong(0)
    val downloadDir: File = File(
        appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
        "NexusDownloads"
    ).apply { mkdirs() }

    fun enqueueUpload(uri: Uri, displayName: String, sizeBytes: Long): String {
        val id = UUID.randomUUID().toString()
        val safeName = sanitizeFileName(displayName.ifBlank { "game.bin" })
        val task = TransferTask(
            id = id, direction = TransferDirection.UPLOAD, title = safeName,
            totalBytes = sizeBytes.coerceAtLeast(0L), bytesDone = 0L, state = TransferState.QUEUED,
            localUri = uri.toString(), message = "Queued for upload"
        )
        _tasks.update { list -> list + task }
        startTask(id)
        return id
    }

    fun enqueueDownload(gameId: Int, title: String, sizeBytes: Long, sha256: String): String {
        val id = UUID.randomUUID().toString()
        val preferred = sanitizeFileName(title.ifBlank { "game-$gameId.bin" })
        val file = uniqueDestination(preferred)
        val task = TransferTask(
            id = id, direction = TransferDirection.DOWNLOAD, title = preferred,
            totalBytes = sizeBytes.coerceAtLeast(0L), bytesDone = 0L, state = TransferState.QUEUED,
            gameId = gameId, localPath = file.absolutePath, sha256 = sha256,
            message = "Queued for download"
        )
        _tasks.update { list -> list + task }
        startTask(id)
        return id
    }

    fun pause(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (!task.state.isActive && task.state != TransferState.QUEUED) return
        val done = if (task.direction == TransferDirection.DOWNLOAD) {
            task.localPath?.let { File(it).length() } ?: task.bytesDone
        } else task.bytesDone
        nextRun(id) // invalidates the exiting worker
        jobs.remove(id)?.cancel()
        _tasks.update { list ->
            list.map {
                if (it.id == id && !it.state.isFinished) it.copy(
                    state = TransferState.PAUSED, message = "Paused — tap Resume to continue", bytesDone = done
                ) else it
            }
        }
    }

    fun resume(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.state != TransferState.PAUSED && task.state != TransferState.FAILED) return
        _tasks.update { list ->
            list.map { if (it.id == id) it.copy(state = TransferState.QUEUED, message = "Resuming…") else it }
        }
        startTask(id)
    }

    fun cancel(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.state.isFinished) return
        nextRun(id)
        jobs.remove(id)?.cancel()
        _tasks.update { list ->
            list.map { if (it.id == id) it.copy(state = TransferState.CANCELLED, message = "Cancelled") else it }
        }
        if (task.direction == TransferDirection.UPLOAD) {
            val remoteId = task.remoteId
            if (!remoteId.isNullOrBlank()) {
                val endpoint = connection.session.value?.endpoint
                if (endpoint != null) {
                    scope.launch { api.delete(endpoint, "/api/transfers/$remoteId") }
                }
            }
        } else {
            task.localPath?.let { runCatching { File(it).delete() } }
        }
    }

    fun clearFinished() {
        _tasks.update { list -> list.filterNot { it.state.isFinished } }
    }

    private fun nextRun(id: String): Long {
        val value = runCounter.incrementAndGet()
        runIds[id] = value
        return value
    }

    private fun isCurrent(id: String, runId: Long): Boolean = runIds[id] == runId

    private fun updateActive(id: String, runId: Long, transform: (TransferTask) -> TransferTask): Boolean {
        if (!isCurrent(id, runId)) return false
        var changed = false
        _tasks.update { list ->
            list.map { task ->
                if (task.id == id && isCurrent(id, runId) && !task.state.isFinished && task.state != TransferState.PAUSED) {
                    val next = transform(task)
                    changed = true
                    next
                } else task
            }
        }
        return changed
    }

    private fun failTask(id: String, runId: Long, message: String) {
        updateActive(id, runId) { it.copy(state = TransferState.FAILED, message = message) }
    }

    private fun startTask(id: String) {
        jobs.remove(id)?.cancel()
        val runId = nextRun(id)
        val job = scope.launch {
            try {
                val task = _tasks.value.firstOrNull { it.id == id } ?: return@launch
                if (task.direction == TransferDirection.UPLOAD) runUpload(id, runId, task)
                else runDownload(id, runId, task)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failTask(id, runId, e.message ?: "Transfer failed")
            } finally {
                coroutineContext[Job]?.let { jobs.remove(id, it) }
            }
        }
        jobs[id] = job
    }

    // ------------------------------------------------------------------
    // Upload (phone -> NEXUS Engine, resumable, verified on server)
    // ------------------------------------------------------------------
    private suspend fun runUpload(id: String, runId: Long, initial: TransferTask) {
        val active = connection.session.value ?: run {
            failTask(id, runId, "Not connected to NEXUS Engine — reconnect and retry"); return
        }
        val endpoint = active.endpoint
        val uri = Uri.parse(initial.localUri ?: run { failTask(id, runId, "Missing source file"); return })
        var task = _tasks.value.firstOrNull { it.id == id } ?: return

        // 1. Hash the selected document (also resolves its exact size when the provider omitted it).
        if (task.sha256.isBlank() || task.totalBytes <= 0L) {
            updateActive(id, runId) { it.copy(state = TransferState.HASHING, bytesDone = 0L, message = "Computing SHA-256…") }
            val digest = MessageDigest.getInstance("SHA-256")
            var count = 0L
            val buffer = ByteArray(256 * 1024)
            val input = appContext.contentResolver.openInputStream(uri)
                ?: run { failTask(id, runId, "Cannot read the selected file (permission expired?)"); return }
            input.use { stream ->
                while (true) {
                    if (!isCurrent(id, runId)) return
                    val n = stream.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                    count += n
                    if (count > MAX_SIZE_BYTES) {
                        failTask(id, runId, "File exceeds the 16 GB upload limit"); return
                    }
                    val snapshot = count
                    updateActive(id, runId) { it.copy(totalBytes = snapshot, bytesDone = snapshot) }
                }
            }
            if (count <= 0L) {
                failTask(id, runId, "The selected file is empty"); return
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            updateActive(id, runId) {
                it.copy(sha256 = hex, totalBytes = count, bytesDone = 0L, state = TransferState.UPLOADING, message = "Starting resumable upload…")
            }
        }
        task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.state == TransferState.COMPLETED) return
        val total = task.totalBytes
        val sha = task.sha256

        // 2. Create or resume the remote upload session.
        var remoteId = task.remoteId
        var offset = task.bytesDone.coerceIn(0L, total)
        if (!remoteId.isNullOrBlank()) {
            val existing = api.get(endpoint, "/api/transfers/$remoteId")
            val obj = existing.json()
            when {
                existing.code == 200 && obj != null -> {
                    val remoteState = obj.optString("state", "active")
                    if (remoteState == "completed") {
                        updateActive(id, runId) { it.copy(state = TransferState.COMPLETED, bytesDone = it.totalBytes, message = "Uploaded and SHA-256 verified by NEXUS Engine") }
                        return
                    }
                    if (remoteState != "active") {
                        remoteId = null
                        offset = 0L
                    } else {
                        offset = obj.optLong("offset", 0L).coerceIn(0L, total)
                        updateActive(id, runId) { it.copy(bytesDone = offset, state = TransferState.UPLOADING, message = "Resuming upload at ${formatBytes(offset)}") }
                    }
                }
                existing.code == 404 -> {
                    remoteId = null
                    offset = 0L
                }
                existing.code == 401 || existing.code == 403 -> {
                    failTask(id, runId, "Pairing expired — reconnect and resume"); return
                }
                else -> {
                    failTask(id, runId, "Could not resume upload: ${existing.errorMessage()}"); return
                }
            }
        }
        if (remoteId.isNullOrBlank()) {
            updateActive(id, runId) { it.copy(state = TransferState.UPLOADING, bytesDone = 0L, message = "Creating upload session…") }
            val body = JSONObject().put("filename", task.title).put("size", total).put("sha256", sha)
            val created = api.post(endpoint, "/api/transfers", body)
            val obj = created.json()
            if (created.code !in 200..299 || obj == null) {
                if (created.code == 401 || created.code == 403) connection.handleUnauthorizedFromPolling()
                failTask(id, runId, "Could not start upload: ${created.errorMessage()}"); return
            }
            remoteId = obj.optString("id")
            if (remoteId.isNullOrBlank()) {
                failTask(id, runId, "Server did not return a transfer id"); return
            }
            offset = obj.optLong("offset", 0L).coerceIn(0L, total)
            updateActive(id, runId) { it.copy(remoteId = remoteId, bytesDone = offset) }
        }
        if (!isCurrent(id, runId)) return
        val transferId = remoteId!!

        // 3. Push chunks with Content-Range. A 409 response carries the authoritative offset.
        val chunkSize = CHUNK_SIZE
        val buffer = ByteArray(chunkSize)
        var networkFailures = 0
        while (offset < total) {
            if (!isCurrent(id, runId)) return
            val want = minOf(chunkSize.toLong(), total - offset).toInt()
            val input: InputStream = appContext.contentResolver.openInputStream(uri)
                ?: run { failTask(id, runId, "Cannot read the selected file"); return }
            var bytes: ByteArray? = null
            try {
                input.use { stream ->
                    skipFully(stream, offset)
                    val read = readUpTo(stream, buffer, want)
                    if (read <= 0) throw IOException("Source file ended early at ${formatBytes(offset)}")
                    bytes = if (read == chunkSize) buffer.copyOf() else buffer.copyOf(read)
                }
            } catch (e: IOException) {
                failTask(id, runId, e.message ?: "Could not read source file"); return
            }
            val chunk = bytes ?: run { failTask(id, runId, "Could not read source file"); return }
            if (!isCurrent(id, runId)) return
            val start = offset
            val response = api.putTransferChunk(endpoint, transferId, total, start, chunk)
            if (!isCurrent(id, runId)) return
            val obj = response.json()
            when {
                response.code == 200 || response.code == 201 -> {
                    networkFailures = 0
                    val state = obj?.optString("state", "active") ?: "active"
                    if (state == "completed") {
                        val verified = obj?.optBoolean("verified", false) ?: false
                        val queueId = obj?.optLong("queue_id", 0L) ?: 0L
                        if (!verified) {
                            failTask(id, runId, "Server finished upload without SHA-256 verification"); return
                        }
                        val note = if (queueId > 0) "Uploaded, SHA-256 verified, queued (#$queueId)" else "Uploaded and SHA-256 verified"
                        updateActive(id, runId) { it.copy(state = TransferState.COMPLETED, bytesDone = it.totalBytes, message = note) }
                        return
                    }
                    val newOffset = obj?.optLong("offset", start + chunk.size) ?: (start + chunk.size)
                    offset = newOffset.coerceIn(0L, total)
                    val snapshot = offset
                    updateActive(id, runId) { it.copy(bytesDone = snapshot, message = "Uploading… ${formatBytes(snapshot)} / ${formatBytes(total)}") }
                }
                response.code == 409 -> {
                    networkFailures = 0
                    val state = obj?.optString("state", "active") ?: "active"
                    when (state) {
                        "completed" -> {
                            updateActive(id, runId) { it.copy(state = TransferState.COMPLETED, bytesDone = it.totalBytes, message = "Uploaded and SHA-256 verified by NEXUS Engine") }
                            return
                        }
                        "active" -> {
                            offset = (obj?.optLong("offset", 0L) ?: 0L).coerceIn(0L, total)
                            val snapshot = offset
                            updateActive(id, runId) { it.copy(bytesDone = snapshot, message = "Resynchronised at ${formatBytes(snapshot)}") }
                        }
                        else -> {
                            failTask(id, runId, "Server transfer $state: ${response.errorMessage()}"); return
                        }
                    }
                }
                response.code == 401 || response.code == 403 -> {
                    failTask(id, runId, "Pairing expired — reconnect and resume"); return
                }
                response.code == 0 || response.code >= 500 -> {
                    networkFailures++
                    if (networkFailures > MAX_CHUNK_RETRIES) {
                        failTask(id, runId, "Upload interrupted: ${response.errorMessage()} (tap Retry)"); return
                    }
                    updateActive(id, runId) { it.copy(message = "Network hiccup — retrying chunk ($networkFailures/$MAX_CHUNK_RETRIES)…") }
                    delay(400L * networkFailures)
                }
                else -> {
                    failTask(id, runId, "Server rejected chunk: ${response.errorMessage()}"); return
                }
            }
        }
        // Offset reached total without a "completed" response (defensive): confirm with the server.
        val finalCheck = api.get(endpoint, "/api/transfers/$transferId")
        val finalObj = finalCheck.json()
        if (finalCheck.code == 200 && finalObj?.optString("state") == "completed" && finalObj.optBoolean("verified", false)) {
            updateActive(id, runId) { it.copy(state = TransferState.COMPLETED, bytesDone = it.totalBytes, message = "Uploaded and SHA-256 verified") }
        } else {
            failTask(id, runId, finalObj?.optString("error")?.takeIf { it.isNotBlank() } ?: "Upload stopped before verification")
        }
    }

    // ------------------------------------------------------------------
    // Download (NEXUS Engine -> phone, ranged, resumable, verified locally)
    // ------------------------------------------------------------------
    private suspend fun runDownload(id: String, runId: Long, initial: TransferTask) {
        val active = connection.session.value ?: run {
            failTask(id, runId, "Not connected to NEXUS Engine — reconnect and retry"); return
        }
        val endpoint = active.endpoint
        var task = _tasks.value.firstOrNull { it.id == id } ?: return
        var dest = File(task.localPath ?: run { failTask(id, runId, "Missing download path"); return })
        dest.parentFile?.mkdirs()
        var total = task.totalBytes
        var expectedSha = task.sha256
        updateActive(id, runId) { it.copy(state = TransferState.DOWNLOADING, message = "Starting download…") }

        // Unknown total size: fall back to one streamed GET without Range.
        if (total <= 0L) {
            val req = api.call(endpoint, "GET", "/api/games/${task.gameId}/file")
            req.execute().use { response ->
                if (!isCurrent(id, runId)) return
                if (response.code != 200) {
                    failTask(id, runId, downloadError(response.code, response.body?.string().orEmpty())); return
                }
                val hSha = response.header("X-Nexus-Sha256").orEmpty().lowercase()
                if (hSha.isNotBlank()) expectedSha = hSha
                val body = response.body ?: run { failTask(id, runId, "Empty response body"); return }
                dest = renameFromDisposition(dest, response.header("Content-Disposition"), id, runId)
                var written = 0L
                FileOutputStream(dest, false).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    body.byteStream().use { stream ->
                        while (true) {
                            if (!isCurrent(id, runId)) return
                            val n = stream.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            written += n
                            val snapshot = written
                            updateActive(id, runId) { it.copy(bytesDone = snapshot, totalBytes = snapshot) }
                        }
                    }
                }
                total = written
                updateActive(id, runId) { it.copy(totalBytes = total, bytesDone = total, sha256 = expectedSha) }
            }
        } else {
            var networkFailures = 0
            updateActive(id, runId) { it.copy(sha256 = expectedSha) }
            while (true) {
                if (!isCurrent(id, runId)) return
                // Recompute the resume offset from the bytes actually on disk.
                val have = if (dest.exists()) dest.length().coerceAtMost(total) else 0L
                if (have >= total) break
                val start = have
                val end = minOf(start + CHUNK_SIZE - 1, total - 1)
                val range = "bytes=$start-$end"
                val call = api.call(endpoint, "GET", "/api/games/${task.gameId}/file", headers = mapOf("Range" to range))
                var madeProgress = false
                var rangeAlreadyComplete = false
                try {
                    call.execute().use { response ->
                        if (!isCurrent(id, runId)) return
                        when (response.code) {
                            206, 200 -> {
                                if (response.code == 200 && start > 0L) {
                                    failTask(id, runId, "Server ignored the Range request"); return
                                }
                                val headerSha = response.header("X-Nexus-Sha256").orEmpty().lowercase()
                                if (headerSha.isNotBlank() && headerSha != expectedSha) {
                                    expectedSha = headerSha
                                    updateActive(id, runId) { it.copy(sha256 = headerSha) }
                                }
                                dest = renameFromDisposition(dest, response.header("Content-Disposition"), id, runId)
                                val contentRange = response.header("Content-Range")
                                if (contentRange != null) {
                                    parseContentRange(contentRange)?.let { (crStart, _, crTotal) ->
                                        if (crStart != start) throw IOException("Server range mismatch ($crStart != $start)")
                                        if (crTotal > 0 && crTotal != total) total = crTotal
                                    }
                                }
                                val body = response.body ?: run { failTask(id, runId, "Empty response body"); return }
                                FileOutputStream(dest, true).use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    var written = 0L
                                    var lastReport = 0L
                                    body.byteStream().use { stream ->
                                        while (true) {
                                            if (!isCurrent(id, runId)) return
                                            val n = stream.read(buffer)
                                            if (n < 0) break
                                            output.write(buffer, 0, n)
                                            written += n
                                            if (written - lastReport >= 256 * 1024) {
                                                lastReport = written
                                                val done = start + written
                                                updateActive(id, runId) {
                                                    it.copy(bytesDone = done, totalBytes = total, message = "Downloading… ${formatBytes(done)} / ${formatBytes(total)}")
                                                }
                                            }
                                            if (written >= CHUNK_SIZE) break
                                        }
                                    }
                                    output.flush()
                                    val done = start + written
                                    madeProgress = written > 0
                                    updateActive(id, runId) {
                                        it.copy(bytesDone = done.coerceAtMost(total), totalBytes = total, message = "Downloading… ${formatBytes(done.coerceAtMost(total))} / ${formatBytes(total)}")
                                    }
                                    if (written > 0) {
                                        networkFailures = 0
                                    } else {
                                        throw IOException("Server returned an empty range")
                                    }
                                }
                            }
                            416 -> {
                                // Some servers signal "already complete" with 416; only accept if file length matches.
                                if (dest.exists() && dest.length() >= total) {
                                    rangeAlreadyComplete = true
                                } else {
                                    failTask(id, runId, "Range not satisfiable by server"); return
                                }
                            }
                            401, 403 -> {
                                failTask(id, runId, "Pairing expired — reconnect and resume"); return
                            }
                            404 -> {
                                failTask(id, runId, "Game file is no longer available on the PC"); return
                            }
                            else -> {
                                failTask(id, runId, downloadError(response.code, response.body?.string().orEmpty())); return
                            }
                        }
                    }
                    if (rangeAlreadyComplete) break
                } catch (e: IOException) {
                    if (!isCurrent(id, runId)) return
                    if (!madeProgress) {
                        networkFailures++
                        if (networkFailures > MAX_CHUNK_RETRIES) {
                            failTask(id, runId, "Download interrupted: ${e.message ?: "network error"} (tap Retry)"); return
                        }
                        updateActive(id, runId) { it.copy(message = "Network hiccup — retrying ($networkFailures/$MAX_CHUNK_RETRIES)…") }
                        delay(500L * networkFailures)
                    } else {
                        // Partial bytes are valid; recompute the offset from disk and continue.
                        val doneNow = if (dest.exists()) dest.length().coerceAtMost(total) else 0L
                        updateActive(id, runId) { it.copy(bytesDone = doneNow, message = "Resuming download at ${formatBytes(doneNow)}") }
                    }
                }
            }
        }

        if (!isCurrent(id, runId)) return
        if (dest.length() != total) {
            val length = dest.length()
            failTask(id, runId, "Size mismatch after download (got $length of $total bytes)"); return
        }
        updateActive(id, runId) { it.copy(state = TransferState.VERIFYING, bytesDone = total, message = "Verifying SHA-256…") }

        val actual = hashFile(dest, id, runId) ?: return
        if (!isCurrent(id, runId)) return
        if (expectedSha.isBlank()) {
            updateActive(id, runId) {
                it.copy(state = TransferState.COMPLETED, sha256 = actual, bytesDone = total, message = "Downloaded (${formatBytes(total)}) — server did not advertise a checksum")
            }
        } else if (!actual.equals(expectedSha, ignoreCase = true)) {
            runCatching { dest.delete() }
            failTask(id, runId, "SHA-256 mismatch — downloaded file was discarded")
        } else {
            updateActive(id, runId) {
                it.copy(state = TransferState.COMPLETED, sha256 = actual, bytesDone = total, message = "Downloaded and SHA-256 verified (${formatBytes(total)})")
            }
        }
    }

    private fun renameFromDisposition(current: File, header: String?, id: String, runId: Long): File {
        if (header == null) return current
        val match = Regex("filename=\"([^\"]+)\"").find(header) ?: return current
        val candidate = sanitizeFileName(match.groupValues[1])
        if (candidate.isBlank() || candidate == current.name) return current
        // Only rename before any bytes have been written to the placeholder destination.
        if (current.exists() && current.length() > 0L) return current
        val target = if (File(downloadDir, candidate).exists()) uniqueDestination(candidate) else File(downloadDir, candidate)
        val fixed = target
        updateActive(id, runId) { it.copy(localPath = fixed.absolutePath, title = fixed.name) }
        return target
    }

    private fun hashFile(file: File, id: String, runId: Long): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { stream ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    if (!isCurrent(id, runId)) return null
                    val n = stream.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: IOException) {
            failTask(id, runId, "Could not verify downloaded file: ${e.message}")
            null
        }
    }

    private fun downloadError(code: Int, body: String): String {
        val msg = try {
            if (body.isNotBlank()) JSONObject(body).optString("error") else ""
        } catch (_: Exception) {
            ""
        }
        return when {
            msg.isNotBlank() -> msg
            code == 0 -> "Network error"
            else -> "Download failed (HTTP $code)"
        }
    }

    private fun parseContentRange(value: String): Triple<Long, Long, Long>? {
        val m = Regex("bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)").find(value) ?: return null
        val start = m.groupValues[1].toLongOrNull() ?: return null
        val end = m.groupValues[2].toLongOrNull() ?: return null
        val total = m.groupValues[3].toLongOrNull() ?: 0L
        return Triple(start, end, total)
    }

    private fun skipFully(stream: InputStream, bytes: Long) {
        var remaining = bytes
        val buffer = ByteArray(64 * 1024)
        while (remaining > 0) {
            val want = minOf(buffer.size.toLong(), remaining).toInt()
            val n = stream.read(buffer, 0, want)
            if (n < 0) throw IOException("Unexpected end of source while resuming upload")
            remaining -= n
        }
    }

    private fun readUpTo(stream: InputStream, buffer: ByteArray, want: Int): Int {
        var total = 0
        while (total < want) {
            val n = stream.read(buffer, total, want - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun uniqueDestination(preferred: String): File {
        var candidate = File(downloadDir, preferred)
        if (!candidate.exists()) return candidate
        val name = candidate.name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(downloadDir, "$stem ($index)$ext")
            index++
        }
        return candidate
    }

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim().trimEnd('.')
        return cleaned.take(160).ifBlank { "game.bin" }
    }

    companion object {
        const val CHUNK_SIZE = 1024 * 1024
        const val MAX_CHUNK_RETRIES = 4
        const val MAX_SIZE_BYTES = 16L * 1024L * 1024L * 1024L

        fun formatBytes(bytes: Long): String {
            if (bytes < 0) return "—"
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format(java.util.Locale.US, "%.1f MB", mb)
            return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
        }
    }
}
