package com.worktime.app.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.worktime.app.MainActivity
import com.worktime.app.R
import com.worktime.app.data.Store

/** 本機通知：自動打卡結果、滿工時提醒 */
object Notifier {
    private const val CHANNEL_EVENTS = "events"
    private const val CHANNEL_REMINDER = "reminders"
    private const val REMINDER_ID = 1001

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_EVENTS, "打卡通知", NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, "下班提醒", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun post(context: Context, title: String, body: String, reminder: Boolean = false) {
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, if (reminder) CHANNEL_REMINDER else CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        val id = if (reminder) REMINDER_ID else (System.currentTimeMillis() % 100_000).toInt()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** 排定（或取消）「已滿標準工時」提醒 */
    fun scheduleEndOfDay(context: Context, at: Long?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(pi)
        if (at != null && at > System.currentTimeMillis() + 1000) {
            // 不需要精準鬧鐘權限；系統可能延後幾分鐘
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val d = Store.data.value
        if (d.active == null || !d.settings.notifyEndOfDay) return
        Notifier.post(context, "已滿標準工時", "今天的工時已經達標，可以準備下班了。", reminder = true)
    }
}
