package com.nexus.connect

import android.app.Application
import android.content.Context
import com.nexus.connect.connection.ConnectionManager
import com.nexus.connect.controller.ControllerInputEngine
import com.nexus.connect.controller.ControllerRepository
import com.nexus.connect.input.InputTransmitter
import com.nexus.connect.library.LibraryRepository
import com.nexus.connect.networking.DiscoveryClient
import com.nexus.connect.networking.NexusApi
import com.nexus.connect.performance.PerformanceRepository
import com.nexus.connect.profiles.ProfileRepository
import com.nexus.connect.rgb.RgbRepository
import com.nexus.connect.settings.SettingsRepository
import com.nexus.connect.themes.ThemeRepository
import com.nexus.connect.transfers.TransferManager

class NexusApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency container; the app has no annotation processor or DI framework. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val api = NexusApi()
    val controllerRepository = ControllerRepository(appContext)
    val settingsRepository = SettingsRepository(appContext, controllerRepository.config.value.themeId)
    val themeRepository = ThemeRepository(appContext)
    val rgbRepository = RgbRepository(appContext)
    val profileRepository = ProfileRepository(appContext, controllerRepository, rgbRepository)
    val connectionManager = ConnectionManager(appContext, api, DiscoveryClient(appContext))
    val engine = ControllerInputEngine().apply { updateConfig(controllerRepository.config.value) }
    val inputTransmitter = InputTransmitter(connectionManager, engine)
    val libraryRepository = LibraryRepository(appContext, api, connectionManager)
    val transferManager = TransferManager(appContext, api, connectionManager)
    val performanceRepository = PerformanceRepository(connectionManager)

    /** Edit controller settings and persist them into the active adaptive profile. */
    fun updateController(transform: (com.nexus.connect.controller.ControllerConfig) -> com.nexus.connect.controller.ControllerConfig) {
        controllerRepository.update(transform)
        profileRepository.saveCurrentToActive()
    }

    fun applyProfile(id: String) = profileRepository.applyProfile(id)

    /** Edit RGB lighting and persist it into the active adaptive profile. */
    fun updateRgb(transform: (com.nexus.connect.rgb.RgbSettings) -> com.nexus.connect.rgb.RgbSettings) {
        rgbRepository.update(transform)
        profileRepository.saveCurrentToActive()
    }
}
