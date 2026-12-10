package app.openisland

import android.app.Application
import app.openisland.core.CrashLog
import app.openisland.core.IslandController
import app.openisland.integrations.Tools
import app.openisland.service.IslandServices
import app.openisland.settings.SettingsRepository

class OpenIslandApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        SettingsRepository.init(this)
        IslandController.init(this)
        Tools.init(this)
        IslandServices.createChannels(this)
        // Covers process restarts triggered by the notification listener or accessibility binding.
        IslandServices.sync(this)
    }
}
