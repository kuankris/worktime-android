package com.worktime.app

import android.app.Application
import com.worktime.app.data.Store
import com.worktime.app.location.GeofenceManager
import com.worktime.app.notify.Notifier
import org.osmdroid.config.Configuration
import java.io.File

class WorkTimeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.createChannels(this)
        // OpenStreetMap 規定要帶上 App 的識別名稱
        Configuration.getInstance().apply {
            userAgentValue = packageName
            // 地圖快取放在 App 自己的資料夾，不需要儲存空間權限
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
        GeofenceManager.sync(this)
    }
}
