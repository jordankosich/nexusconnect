package com.nexus.connect.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.nexus.connect.connection.ConnectionManager
import com.nexus.connect.networking.NexusApi
import com.nexus.connect.settings.NEXUS_PREFS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class RemoteGame(
    val id: Int,
    val title: String,
    val platform: String,
    val genre: String,
    val status: String,
    val favorite: Boolean,
    val sizeBytes: Long,
    val sha256: String,
    val coverUrl: String? = null
)

data class QueueItem(
    val id: Int,
    val filename: String,
    val gameId: Int,
    val status: String,
    val addedAt: Double
)

/** A user-picked document from phone storage; never a bundled ROM or BIOS. */
data class LocalGame(
    val uri: String,
    val name: String,
    val sizeBytes: Long,
    val addedAt: Long
)

/**
 * Remote NEXUS library + phone document index. Minimal permissions: only files
 * explicitly chosen through the Storage Access Framework are readable.
 */
class LibraryRepository(
    context: Context,
    private val api: NexusApi,
    private val connection: ConnectionManager
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val _games = MutableStateFlow<List<RemoteGame>>(emptyList())
    val games: StateFlow<List<RemoteGame>> = _games
    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue: StateFlow<List<QueueItem>> = _queue
    private val _localGames = MutableStateFlow<List<LocalGame>>(emptyList())
    val localGames: StateFlow<List<LocalGame>> = _localGames
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private val _error = MutableStateFlow("")
    val error: StateFlow<String> = _error
    private val _lastRefreshed = MutableStateFlow(0L)
    val lastRefreshed: StateFlow<Long> = _lastRefreshed

    init {
        loadLocalGames()
    }

    private fun loadLocalGames() {
        val list = mutableListOf<LocalGame>()
        val raw = prefs.getString("local_games", null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uri = obj.optString("uri")
                    if (uri.isBlank()) continue
                    list.add(
                        LocalGame(
                            uri = uri,
                            name = obj.optString("name", "game.bin").ifBlank { "game.bin" },
                            sizeBytes = obj.optLong("size", 0L),
                            addedAt = obj.optLong("addedAt", 0L)
                        )
                    )
                }
            } catch (_: Exception) {
                list.clear()
            }
        }
        _localGames.value = list
    }

    private fun persistLocalGames() {
        val array = JSONArray()
        for (game in _localGames.value) {
            array.put(
                JSONObject().put("uri", game.uri).put("name", game.name)
                    .put("size", game.sizeBytes).put("addedAt", game.addedAt)
            )
        }
        prefs.edit().putString("local_games", array.toString()).apply()
    }

    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        val active = connection.session.value
        if (active == null) {
            _error.value = "Not connected to NEXUS Engine. Pair in Connection first."
            return@withContext false
        }
        _loading.value = true
        _error.value = ""
        try {
            val result = api.get(active.endpoint, "/api/library")
            if (result.code != 200) {
                if (result.code == 401 || result.code == 403) connection.handleUnauthorizedFromPolling()
                _error.value = result.errorMessage()
                return@withContext false
            }
            val obj = result.json() ?: run {
                _error.value = "Invalid library response"
                return@withContext false
            }
            val games = mutableListOf<RemoteGame>()
            val array = obj.optJSONArray("games") ?: JSONArray()
            for (i in 0 until array.length()) {
                val g = array.optJSONObject(i) ?: continue
                games.add(
                    RemoteGame(
                        id = g.optInt("id", 0),
                        title = g.optString("title", "Untitled").ifBlank { "Untitled" },
                        platform = g.optString("platform", ""),
                        genre = g.optString("genre", ""),
                        status = g.optString("status", ""),
                        favorite = g.optBoolean("favorite", false),
                        sizeBytes = g.optLong("size_bytes", 0L),
                        sha256 = g.optString("sha256", ""),
                        coverUrl = g.optString("cover_url", g.optString("cover", ""))
                            .takeIf { it.isNotBlank() }
                    )
                )
            }
            _games.value = games.sortedWith(compareByDescending<RemoteGame> { it.favorite }.thenBy { it.title.lowercase() })
            val queue = mutableListOf<QueueItem>()
            val qArray = obj.optJSONArray("queue") ?: JSONArray()
            for (i in 0 until qArray.length()) {
                val q = qArray.optJSONObject(i) ?: continue
                queue.add(
                    QueueItem(
                        id = q.optInt("id", 0),
                        filename = q.optString("filename", "game").ifBlank { "game" },
                        gameId = q.optInt("game_id", 0),
                        status = q.optString("status", "queued"),
                        addedAt = q.optDouble("added_at", 0.0)
                    )
                )
            }
            _queue.value = queue
            _lastRefreshed.value = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            _error.value = e.message ?: "Could not load library"
            false
        } finally {
            _loading.value = false
        }
    }

    /** Queue a PC-side library game for launch/transfer inside NEXUS Engine. */
    suspend fun queueOnPc(gameId: Int): String = withContext(Dispatchers.IO) {
        val active = connection.session.value ?: return@withContext "Not connected"
        val result = api.post(active.endpoint, "/api/queue", JSONObject().put("game_id", gameId))
        if (result.code == 200) {
            refresh()
            "Queued on NEXUS Engine"
        } else {
            result.errorMessage()
        }
    }

    suspend fun removeQueueItem(queueId: Int): String = withContext(Dispatchers.IO) {
        val active = connection.session.value ?: return@withContext "Not connected"
        val result = api.delete(active.endpoint, "/api/queue?id=$queueId")
        if (result.code == 200) {
            refresh()
            "Removed from queue"
        } else result.errorMessage()
    }

    /** Index documents explicitly chosen by the user through ACTION_OPEN_DOCUMENT. */
    fun addLocalUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val list = _localGames.value.toMutableList()
        for (uri in uris) {
            try {
                appContext.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some providers grant access only for the lifetime of the process.
            }
            if (list.any { it.uri == uri.toString() }) continue
            var name = uri.lastPathSegment ?: "game.bin"
            var size = 0L
            try {
                appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
            } catch (_: Exception) {
            }
            list.add(LocalGame(uri.toString(), name, if (size > 0) size else 0L, System.currentTimeMillis()))
        }
        _localGames.value = list
        persistLocalGames()
    }

    fun removeLocalGame(uri: String) {
        _localGames.value = _localGames.value.filterNot { it.uri == uri }
        persistLocalGames()
        try {
            appContext.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
    }
}
