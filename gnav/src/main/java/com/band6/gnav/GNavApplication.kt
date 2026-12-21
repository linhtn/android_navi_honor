package com.band6.gnav

import android.app.Application
import com.band6.gnav.data.SettingsRepository
import com.band6.gnav.service.Band6AlertEmitter
import org.osmdroid.config.Configuration
import java.io.File

class GNavApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().apply {
            userAgentValue = "Band6GNav/1.0 (Android)"
            val basePath = File(cacheDir, "osmdroid").apply { mkdirs() }
            val tileCache = File(basePath, "tiles").apply { mkdirs() }
            osmdroidBasePath = basePath
            osmdroidTileCache = tileCache
        }
        SettingsRepository.init(this)
        Band6AlertEmitter.ensureChannels(this)
    }
}
