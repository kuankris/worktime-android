package com.worktime.app.data

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

const val MINUTE = 60_000L
const val HOUR = 3_600_000L

/** 一段已完成的工作紀錄（時間都是 epoch 毫秒） */
@Serializable
data class Shift(
    val id: String = UUID.randomUUID().toString(),
    val start: Long,
    val end: Long,
    /** 扣除的休息分鐘數（含午休與手動休息） */
    val breakMinutes: Int,
    val note: String = "",
    /** 是否由定位自動打卡產生 */
    val isAuto: Boolean = false,
    val placeName: String? = null,
) {
    val netMillis: Long get() = max(0L, end - start - breakMinutes * MINUTE)
}

/** 目前正在進行中的上班狀態 */
@Serializable
data class ActiveShift(
    val start: Long,
    val breakStart: Long? = null,
    val breakMillis: Long = 0,
    val isAuto: Boolean = false,
    val placeId: String? = null,
    val placeName: String? = null,
) {
    val isOnBreak: Boolean get() = breakStart != null
    fun manualBreak(now: Long): Long = breakMillis + (breakStart?.let { now - it } ?: 0L)
}

/** 工作地點（自動打卡用的範圍） */
@Serializable
data class Workplace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radius: Float = 150f,
    val address: String = "",
)

@Serializable
data class WorkSettings(
    val targetHours: Double = 8.0,
    val lunchEnabled: Boolean = true,
    val lunchStartMinutes: Int = 12 * 60,
    val lunchEndMinutes: Int = 13 * 60,
    val overtimeUnitMinutes: Int = 30,
    val hourlyRate: Double = 200.0,
    val notifyEndOfDay: Boolean = true,
    val autoClockEnabled: Boolean = false,
    val workplaces: List<Workplace> = emptyList(),
    /** 外觀：light 淺色、dark 深色、system 跟隨系統 */
    val themeMode: String = "light",
    /** 背景圖片的版本（0 = 沒有背景圖片），換圖時更新以重新載入 */
    val backgroundVersion: Long = 0L,
    /** 背景圖片上蓋一層底色的濃度，越高文字越清楚 */
    val backgroundDim: Float = 0.6f,
) {
    val targetMillis: Long get() = (targetHours * HOUR).toLong()

    companion object {
        /** Android 一個 App 最多同時 100 個地理圍欄 */
        const val MAX_WORKPLACES = 100
    }
}

@Serializable
data class AppData(
    val shifts: List<Shift> = emptyList(),
    val active: ActiveShift? = null,
    val settings: WorkSettings = WorkSettings(),
)

/** 某一天的彙總 */
data class DaySummary(
    val day: LocalDate,
    val worked: Long = 0,
    val shifts: List<Shift> = emptyList(),
    val hasLive: Boolean = false,
    val firstIn: Long? = null,
    val lastOut: Long? = null,
    val breakMillis: Long = 0,
)

object WorkCalc {
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun minutesOfDay(millis: Long): Int {
        val t = Instant.ofEpochMilli(millis).atZone(zone)
        return t.hour * 60 + t.minute
    }

    /** 午休規則：不管幾點上班，上班滿 4 小時後的那 1 小時算午休（不計工時）。
     *  例：09:00 上班 → 13:00–14:00 午休；07:00 上班 → 11:00–12:00 午休。
     *  所以待滿 9 小時 = 工作 8 小時。 */
    const val LUNCH_AFTER: Long = 4 * 60 * MINUTE
    const val LUNCH_LENGTH: Long = 60 * MINUTE

    /** 這段上班（shiftStart 開始）裡，a~b 之間落在午休的毫秒數 */
    fun lunchOverlap(shiftStart: Long, a: Long, b: Long, s: WorkSettings): Long {
        if (!s.lunchEnabled || b <= a) return 0
        val ls = shiftStart + LUNCH_AFTER
        val le = ls + LUNCH_LENGTH
        return max(0L, min(b, le) - max(a, ls))
    }

    /** 一整段上班 a~b 要扣的午休毫秒數 */
    fun lunchOverlap(a: Long, b: Long, s: WorkSettings): Long = lunchOverlap(a, a, b, s)

    /** 依加班計算單位，回傳可計的加班毫秒數 */
    fun overtime(worked: Long, s: WorkSettings): Long {
        val raw = worked - s.targetMillis
        val unit = max(1, s.overtimeUnitMinutes) * MINUTE
        return if (raw < unit) 0 else (raw / unit) * unit
    }

    /** 平日加班費：前 2 小時 ×1.34、之後 ×1.67（勞基法第 24 條） */
    fun overtimePay(overtime: Long, s: WorkSettings): Double {
        val h = overtime / HOUR.toDouble()
        return min(h, 2.0) * s.hourlyRate * 1.34 + max(0.0, h - 2.0) * s.hourlyRate * 1.67
    }

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

object Fmt {
    private val hmFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val weekNames = arrayOf("一", "二", "三", "四", "五", "六", "日")

    fun hm(millis: Long): String = Instant.ofEpochMilli(millis).atZone(WorkCalc.zone).format(hmFormatter)
    fun ymd(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    fun md(date: LocalDate): String = "${date.monthValue}/${date.dayOfMonth}"
    fun yearMonth(ym: YearMonth): String = "${ym.year} 年 ${ym.monthValue} 月"
    fun weekday(date: LocalDate): String = "週" + weekNames[date.dayOfWeek.value - 1]
    fun monthDayWeek(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日 ${weekday(date)}"

    /** 例：8.5 */
    fun hours(ms: Long): String = String.format(Locale.US, "%.1f", max(0L, ms) / HOUR.toDouble())

    /** 例：1:05 */
    fun dur(ms: Long): String {
        val m = max(0L, ms) / MINUTE
        return String.format(Locale.US, "%d:%02d", m / 60, m % 60)
    }

    /** 例：7:42:15 */
    fun hms(ms: Long): String {
        val s = max(0L, ms) / 1000
        return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    fun minutesOfDay(m: Int): String {
        val v = ((m % 1440) + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", v / 60, v % 60)
    }

    fun money(v: Double): String = String.format(Locale.US, "%,d", Math.round(v))
}
