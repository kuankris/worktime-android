package com.worktime.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.worktime.app.data.Store
import kotlinx.coroutines.flow.MutableStateFlow

/** 工作地點地理圍欄：抵達自動上班打卡、離開自動下班打卡 */
object GeofenceManager {
    const val REQUEST_PREFIX = "wp-"

    val lastMessage = MutableStateFlow("")

    /** 最近一次取得的位置，給新增地點時當地圖起點 */
    var lastKnown: Pair<Double, Double>? = null
        private set

    fun hasFine(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasBackground(context: Context): Boolean =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java)
        // 地理圍欄的 PendingIntent 必須是 MUTABLE，系統才能放入事件資料
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    /** 依設定重新登記所有工作地點 */
    @SuppressLint("MissingPermission")
    fun sync(context: Context) {
        val ctx = context.applicationContext
        val client = LocationServices.getGeofencingClient(ctx)
        val s = Store.data.value.settings
        client.removeGeofences(pendingIntent(ctx)).addOnCompleteListener {
            if (!s.autoClockEnabled || s.workplaces.isEmpty()) return@addOnCompleteListener
            if (!hasFine(ctx) || !hasBackground(ctx)) {
                lastMessage.value = "定位權限需要設為「一律允許」，自動打卡才會作用"
                return@addOnCompleteListener
            }
            val fences = s.workplaces.take(100).map { w ->
                Geofence.Builder()
                    .setRequestId(REQUEST_PREFIX + w.id)
                    .setCircularRegion(w.latitude, w.longitude, w.radius.coerceIn(100f, 500f))
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                    .setNotificationResponsiveness(60_000)
                    .build()
            }
            val request = GeofencingRequest.Builder()
                .setInitialTrigger(0) // 登記當下不觸發，只在之後進出時打卡
                .addGeofences(fences)
                .build()
            client.addGeofences(request, pendingIntent(ctx))
                .addOnSuccessListener {
                    if (lastMessage.value.startsWith("定位權限") || lastMessage.value.startsWith("無法")) lastMessage.value = ""
                }
                .addOnFailureListener { e ->
                    lastMessage.value = "無法設定工作地點偵測：${e.message ?: "請確認定位已開啟"}"
                }
        }
    }

    /** 取得目前位置一次 */
    @SuppressLint("MissingPermission")
    fun requestCurrentLocation(context: Context, callback: (Pair<Double, Double>?) -> Unit) {
        if (!hasFine(context)) {
            callback(null)
            return
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
            .addOnSuccessListener { loc ->
                val p = loc?.let { it.latitude to it.longitude }
                if (p != null) lastKnown = p
                callback(p)
            }
            .addOnFailureListener {
                lastMessage.value = "定位失敗，請確認手機定位已開啟"
                callback(null)
            }
    }
}
