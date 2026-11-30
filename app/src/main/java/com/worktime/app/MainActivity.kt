package com.worktime.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.worktime.app.data.Fmt
import com.worktime.app.data.Store
import com.worktime.app.ui.MainScreen
import com.worktime.app.ui.WorkTimeTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_CLOCK_IN = "com.worktime.app.CLOCK_IN"
        const val ACTION_CLOCK_OUT = "com.worktime.app.CLOCK_OUT"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShortcut(intent)
        setContent {
            val data by Store.data.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val dark = when (data.settings.themeMode) {
                "dark" -> true
                "system" -> systemDark
                else -> false
            }
            // 狀態列與導覽列的圖示顏色跟著 App 的深淺色切換
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            WorkTimeTheme(dark = dark) {
                MainScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    /** 長按 App 圖示的「上班打卡 / 下班打卡」捷徑 */
    private fun handleShortcut(intent: Intent?) {
        val now = System.currentTimeMillis()
        when (intent?.action) {
            ACTION_CLOCK_IN -> {
                val a = Store.data.value.active
                if (a != null) {
                    toast("已經是上班中（${Fmt.hm(a.start)} 打卡）")
                } else {
                    Store.clockIn(now)
                    toast("已上班打卡 ${Fmt.hm(now)}")
                }
            }
            ACTION_CLOCK_OUT -> {
                val shift = Store.clockOut(now)
                if (shift == null) toast("目前沒有上班中的紀錄") else toast("已下班打卡 ${Fmt.hm(now)}")
            }
            else -> return
        }
        // 避免畫面重建時又打一次卡
        intent?.action = Intent.ACTION_MAIN
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
