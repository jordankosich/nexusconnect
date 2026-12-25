package com.nexus.connect.profiles

import android.content.Context
import com.nexus.connect.controller.ConsoleType
import com.nexus.connect.controller.ControllerConfig
import com.nexus.connect.controller.ControllerRepository
import com.nexus.connect.controller.defaultConfigFor
import com.nexus.connect.rgb.RgbRepository
import com.nexus.connect.rgb.RgbSettings
import com.nexus.connect.settings.NEXUS_PREFS
import com.nexus.connect.settings.controllerConfigFromJson
import com.nexus.connect.settings.rgbSettingsFromJson
import com.nexus.connect.settings.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class GameProfile(
    val id: String,
    val name: String,
    val gameName: String = "",
    val console: ConsoleType = ConsoleType.ALL,
    val controller: ControllerConfig = ControllerConfig(),
    val rgb: RgbSettings = RgbSettings(),
    val builtIn: Boolean = false
) {
    val scopeLabel: String
        get() = if (gameName.isNotBlank()) "$gameName • ${console.displayName}" else "${console.displayName} default"
}

/**
 * Adaptive resolution order:
 *  1. exact (case-insensitive) game-title profile,
 *  2. default profile for the detected console,
 *  3. universal fallback profile.
 * Pure function so the selection rules are covered by JVM unit tests.
 */
fun resolveProfileForGame(profiles: List<GameProfile>, gameTitle: String?, platform: String?): GameProfile? {
    val cleanTitle = gameTitle?.trim().orEmpty()
    if (cleanTitle.isNotEmpty()) {
        profiles.firstOrNull { it.gameName.isNotBlank() && it.gameName.equals(cleanTitle, ignoreCase = true) }?.let { return it }
    }
    val console = ConsoleType.fromPlatform(platform)
    if (console != ConsoleType.ALL && console != ConsoleType.OTHER) {
        profiles.firstOrNull { it.console == console && it.gameName.isBlank() }?.let { return it }
    }
    return profiles.firstOrNull { it.console == ConsoleType.ALL && it.gameName.isBlank() } ?: profiles.firstOrNull()
}

/**
 * Adaptive controller profiles. Saved per game or per console default and
 * applied automatically whenever NEXUS Engine reports a different running game.
 */
class ProfileRepository(
    context: Context,
    private val controllerRepo: ControllerRepository,
    private val rgbRepo: RgbRepository
) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val profiles = mutableListOf<GameProfile>()
    private val _profiles = MutableStateFlow<List<GameProfile>>(emptyList())
    val profilesFlow: StateFlow<List<GameProfile>> = _profiles

    private val _activeProfileId = MutableStateFlow("builtin_all")
    val activeProfileId: StateFlow<String> = _activeProfileId

    private var lastGameKey: String? = null

    init {
        load()
        val savedActive = prefs.getString("active_profile", null)
        _activeProfileId.value = profiles.firstOrNull { it.id == savedActive }?.id ?: fallbackProfile().id
        publish()
    }

    private fun defaultProfiles(): List<GameProfile> {
        val list = mutableListOf(
            GameProfile(
                id = "builtin_all", name = "Controller Default", gameName = "",
                console = ConsoleType.ALL, controller = defaultConfigFor(ConsoleType.ALL),
                rgb = RgbSettings(), builtIn = true
            )
        )
        for (console in ConsoleType.entries) {
            if (console == ConsoleType.ALL || console == ConsoleType.OTHER) continue
            list.add(
                GameProfile(
                    id = "builtin_${console.key}",
                    name = "${console.displayName} Default",
                    gameName = "",
                    console = console,
                    controller = defaultConfigFor(console),
                    rgb = RgbSettings(),
                    builtIn = true
                )
            )
        }
        return list
    }

    private fun load() {
        profiles.clear()
        val raw = prefs.getString("profiles", null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    profiles.add(profileFromJson(obj))
                }
            } catch (_: Exception) {
                profiles.clear()
            }
        }
        val defaults = defaultProfiles()
        // Always keep the fallback profile; add a console default only if the
        // user has not replaced that console's default with a custom profile.
        for (default in defaults) {
            val hasConsoleDefault = profiles.any { it.console == default.console && it.gameName.isBlank() }
            if (profiles.none { it.id == default.id } && !hasConsoleDefault) profiles.add(default)
        }
        if (profiles.none { it.console == ConsoleType.ALL && it.gameName.isBlank() }) {
            profiles.add(0, defaults.first())
        }
    }

    private fun profileFromJson(obj: JSONObject): GameProfile = GameProfile(
        id = obj.optString("id", "custom_${UUID.randomUUID()}"),
        name = obj.optString("name", "Profile").ifBlank { "Profile" }.take(40),
        gameName = obj.optString("gameName", "").trim().take(80),
        console = ConsoleType.fromKey(obj.optString("console", ConsoleType.ALL.key)),
        controller = controllerConfigFromJson(obj.optJSONObject("controller")),
        rgb = rgbSettingsFromJson(obj.optJSONObject("rgb")),
        builtIn = obj.optBoolean("builtIn", false)
    )

    private fun profileToJson(profile: GameProfile): JSONObject = JSONObject()
        .put("id", profile.id)
        .put("name", profile.name)
        .put("gameName", profile.gameName)
        .put("console", profile.console.key)
        .put("builtIn", profile.builtIn)
        .put("controller", profile.controller.toJson())
        .put("rgb", profile.rgb.toJson())

    private fun persist() {
        val array = JSONArray()
        for (profile in profiles) array.put(profileToJson(profile))
        prefs.edit()
            .putString("profiles", array.toString())
            .putString("active_profile", _activeProfileId.value)
            .apply()
    }

    private fun publish() {
        _profiles.value = profiles.toList()
    }

    private fun fallbackProfile(): GameProfile =
        profiles.firstOrNull { it.id == "builtin_all" }
            ?: profiles.firstOrNull { it.console == ConsoleType.ALL && it.gameName.isBlank() }
            ?: profiles.firstOrNull()
            ?: defaultProfiles().first().also { profiles.add(0, it) }

    private fun defaultForConsole(console: ConsoleType): GameProfile? {
        if (console == ConsoleType.ALL || console == ConsoleType.OTHER) return null
        return profiles.firstOrNull { it.console == console && it.gameName.isBlank() }
    }

    private fun resolveForGame(title: String, platform: String): GameProfile =
        resolveProfileForGame(profiles.toList(), title, platform) ?: fallbackProfile()

    /** Called by the root UI whenever NEXUS Engine reports a game change. */
    fun onGameChanged(gameTitle: String?, platform: String?) {
        val key = if (gameTitle.isNullOrBlank()) "idle" else "$gameTitle|${platform.orEmpty()}"
        if (key == lastGameKey) return
        lastGameKey = key
        val target = if (gameTitle.isNullOrBlank()) fallbackProfile() else resolveForGame(gameTitle, platform.orEmpty())
        applyInternal(target)
    }

    fun applyProfile(id: String) {
        val profile = profiles.firstOrNull { it.id == id } ?: fallbackProfile()
        applyInternal(profile)
    }

    private fun applyInternal(profile: GameProfile) {
        _activeProfileId.value = profile.id
        controllerRepo.replace(profile.controller)
        rgbRepo.replace(profile.rgb)
        persist()
    }

    /** Persist the current editor state into the active profile. */
    fun saveCurrentToActive() {
        val index = profiles.indexOfFirst { it.id == _activeProfileId.value }
        if (index < 0) return
        val current = profiles[index]
        profiles[index] = current.copy(controller = controllerRepo.config.value, rgb = rgbRepo.settings.value)
        publish()
        persist()
    }

    /** Restore the active profile from the repositories (used after failed edits). */
    fun activeProfile(): GameProfile? = profiles.firstOrNull { it.id == _activeProfileId.value }

    fun saveAsProfile(name: String, gameName: String, console: ConsoleType): GameProfile {
        val cleanName = name.trim().ifBlank { "Custom Profile" }.take(40)
        val cleanGame = gameName.trim().take(80)
        // A blank game name means "default for this console"; replace the old default.
        if (cleanGame.isBlank()) {
            val existingDefaultIds = profiles
                .filter { it.console == console && it.gameName.isBlank() && it.console != ConsoleType.ALL }
                .map { it.id }
            profiles.removeAll { it.id in existingDefaultIds }
        }
        val profile = GameProfile(
            id = "custom_${UUID.randomUUID()}",
            name = cleanName,
            gameName = cleanGame,
            console = console,
            controller = controllerRepo.config.value,
            rgb = rgbRepo.settings.value,
            builtIn = false
        )
        profiles.add(profile)
        _activeProfileId.value = profile.id
        lastGameKey = if (cleanGame.isBlank()) lastGameKey else "idle"
        publish()
        persist()
        return profile
    }

    fun deleteProfile(id: String): Boolean {
        val profile = profiles.firstOrNull { it.id == id } ?: return false
        if (profiles.size <= 1) return false
        if (profile.console == ConsoleType.ALL && profile.gameName.isBlank() && profiles.count { it.console == ConsoleType.ALL && it.gameName.isBlank() } <= 1) {
            return false // keep at least one fallback for unprofiled games
        }
        profiles.remove(profile)
        if (_activeProfileId.value == id) {
            val fallback = fallbackProfile()
            applyInternal(fallback)
        } else {
            publish()
            persist()
        }
        return true
    }

    fun resetDefaults() {
        profiles.clear()
        profiles.addAll(defaultProfiles())
        val fallback = fallbackProfile()
        _activeProfileId.value = fallback.id
        applyInternal(fallback)
    }
}
