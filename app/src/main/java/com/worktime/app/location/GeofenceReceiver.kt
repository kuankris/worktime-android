package com.worktime.app.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.worktime.app.data.Fmt
import com.worktime.app.data.MINUTE
import com.worktime.app.data.Store
import com.worktime.app.data.WorkCalc
import com.worktime.app.notify.Notifier

/** 系統送來的「進入 / 離開工作地點」事件，App 關著也會收到 */
class GeofenceReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val ids = event.triggeringGeofences?.map { it.requestId } ?: return
        val settings = Store.data.value.settings
        if (!settings.autoClockEnabled) return
        val places = settings.workplaces.filter { (GeofenceManager.REQUEST_PREFIX + it.id) in ids }
        if (places.isEmpty()) return
        val now = System.currentTimeMillis()

        when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> {
                if (Store.data.value.active != null) return
                val place = places.first()
                if (Store.resumeRecentShift(15 * MINUTE, now, place)) {
                    GeofenceManager.lastMessage.value = "${Fmt.hm(now)} 回到${place.name}，接續剛才的工時"
                    Notifier.post(context, "已回到${place.name}", "${Fmt.hm(now)} 回到${place.name}，接續剛才的工時。")
                } else if (Store.clockIn(now, auto = true, place = place)) {
                    GeofenceManager.lastMessage.value = "${Fmt.hm(now)} 抵達${place.name}，自動上班打卡"
                    Notifier.post(context, "已自動上班打卡", "${Fmt.hm(now)} 抵達${place.name}，開始計時。")
                }
            }

            Geofence.GEOFENCE_TRANSITION_EXIT -> {
                val active = Store.data.value.active ?: return
                // 上班打卡時在別的地點，離開這裡不算下班
                val place = if (active.placeId != null) {
                    places.firstOrNull { it.id == active.placeId } ?: return
                } else {
                    places.first()
                }
                val shift = Store.clockOut(now) ?: return
                val today = Store.days(now)[WorkCalc.dayOf(shift.start)]?.worked ?: shift.netMillis
                GeofenceManager.lastMessage.value = "${Fmt.hm(now)} 離開${place.name}，自動下班打卡"
                Notifier.post(
                    context, "已自動下班打卡",
                    "${Fmt.hm(now)} 離開${place.name}，今天共工作 ${Fmt.hours(today)} 小時。15 分鐘內回來會接續計時。",
                )
            }
        }
    }
}

/** 開機或 App 更新後，地理圍欄會被系統清掉，要重新登記 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        GeofenceManager.sync(context)
        val d = Store.data.value
        Notifier.scheduleEndOfDay(
            context,
            if (d.settings.notifyEndOfDay) Store.estimatedEnd(System.currentTimeMillis()) else null,
        )
    }
}
