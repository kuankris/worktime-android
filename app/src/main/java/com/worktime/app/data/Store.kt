package com.worktime.app.data

import android.content.Context
import com.worktime.app.notify.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 所有打卡資料與設定，存成 App 內的 JSON 檔。
 * 定位事件在背景喚醒 App 時也直接讀寫這裡。
 */
object Store {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    private var appContext: Context? = null
    private var file: File? = null

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val f = File(context.filesDir, "worktime.json")
        file = f
        _data.value = try {
            if (f.exists()) json.decodeFromString(AppData.serializer(), f.readText()) else AppData()
        } catch (e: Exception) {
            AppData()
        }
    }

    private fun now() = System.currentTimeMillis()

    @Synchronized
    private fun update(transform: (AppData) -> AppData) {
        val old = _data.value
        val new = transform(old)
        if (new == old) return
        _data.value = new
        file?.let { f ->
            try {
                val tmp = File(f.parentFile, "worktime.json.tmp")
                tmp.writeText(json.encodeToString(AppData.serializer(), new))
                if (!tmp.renameTo(f)) {
                    f.writeText(tmp.readText())
                    tmp.delete()
                }
            } catch (_: Exception) {
            }
        }
        appContext?.let { ctx ->
            val at = if (new.settings.notifyEndOfDay) estimatedEnd(now(), new) else null
            Notifier.scheduleEndOfDay(ctx, at)
        }
    }

    // ---------- 打卡動作 ----------

    fun clockIn(at: Long = now(), auto: Boolean = false, place: Workplace? = null): Boolean {
        var done = false
        update { d ->
            if (d.active != null) {
                d
            } else {
                done = true
                d.copy(active = ActiveShift(start = at, isAuto = auto, placeId = place?.id, placeName = place?.name))
            }
        }
        return done
    }

    fun clockOut(at: Long = now()): Shift? {
        var result: Shift? = null
        update { d ->
            val a = d.active ?: return@update d
            val brk = a.manualBreak(at) + WorkCalc.lunchOverlap(a.start, at, d.settings)
            val shift = Shift(
                start = a.start,
                end = at,
                breakMinutes = (brk / MINUTE.toDouble()).roundToInt(),
                isAuto = a.isAuto,
                placeName = a.placeName,
            )
            result = shift
            d.copy(shifts = (d.shifts + shift).sortedByDescending { it.start }, active = null)
        }
        return result
    }

    fun toggleBreak(at: Long = now()) {
        update { d ->
            val a = d.active ?: return@update d
            val bs = a.breakStart
            val next = if (bs != null) {
                a.copy(breakMillis = a.breakMillis + (at - bs), breakStart = null)
            } else {
                a.copy(breakStart = at)
            }
            d.copy(active = next)
        }
    }

    fun updateActiveStart(start: Long) {
        update { d ->
            val a = d.active ?: return@update d
            d.copy(active = a.copy(start = start))
        }
    }

    /** 離開不久又回來（定位飄移、買午餐），接續同一段工時 */
    fun resumeRecentShift(withinMs: Long, at: Long, place: Workplace?): Boolean {
        var ok = false
        update { d ->
            if (d.active != null) return@update d
            val last = d.shifts.maxByOrNull { it.end } ?: return@update d
            val gap = at - last.end
            if (gap < 0 || gap > withinMs) return@update d
            val lunch = WorkCalc.lunchOverlap(last.start, last.end, d.settings)
            val manualBefore = max(0L, last.breakMinutes * MINUTE - lunch)
            ok = true
            d.copy(
                shifts = d.shifts.filter { it.id != last.id },
                active = ActiveShift(
                    start = last.start,
                    breakMillis = manualBefore + gap,
                    isAuto = last.isAuto,
                    placeId = place?.id,
                    placeName = place?.name ?: last.placeName,
                ),
            )
        }
        return ok
    }

    // ---------- 編輯紀錄 ----------

    fun upsert(shift: Shift) {
        update { d ->
            val list = d.shifts.filter { it.id != shift.id } + shift
            d.copy(shifts = list.sortedByDescending { it.start })
        }
    }

    fun delete(shift: Shift) {
        update { d -> d.copy(shifts = d.shifts.filter { it.id != shift.id }) }
    }

    fun deleteAll() {
        update { d -> d.copy(shifts = emptyList(), active = null) }
    }

    // ---------- 設定 ----------

    fun updateSettings(transform: (WorkSettings) -> WorkSettings) {
        update { d -> d.copy(settings = transform(d.settings)) }
    }

    fun saveWorkplace(place: Workplace) {
        updateSettings { s ->
            val exists = s.workplaces.any { it.id == place.id }
            when {
                exists -> s.copy(workplaces = s.workplaces.map { if (it.id == place.id) place else it })
                s.workplaces.size < WorkSettings.MAX_WORKPLACES -> s.copy(workplaces = s.workplaces + place)
                else -> s
            }
        }
    }

    fun deleteWorkplace(place: Workplace) {
        updateSettings { s -> s.copy(workplaces = s.workplaces.filter { it.id != place.id }) }
    }

    // ---------- 計算 ----------

    fun activeWorked(at: Long, d: AppData = _data.value): Long {
        val a = d.active ?: return 0
        val lunch = WorkCalc.lunchOverlap(a.start, at, d.settings)
        return max(0L, at - a.start - a.manualBreak(at) - lunch)
    }

    /** 以「上班那天」分組的每日彙總 */
    fun days(at: Long, d: AppData = _data.value): Map<LocalDate, DaySummary> {
        val map = HashMap<LocalDate, DaySummary>()
        fun add(day: LocalDate, worked: Long, shift: Shift?, live: Boolean, first: Long, last: Long, brk: Long) {
            val cur = map[day] ?: DaySummary(day = day)
            map[day] = cur.copy(
                worked = cur.worked + worked,
                shifts = if (shift != null) cur.shifts + shift else cur.shifts,
                hasLive = cur.hasLive || live,
                firstIn = minOf(cur.firstIn ?: first, first),
                lastOut = maxOf(cur.lastOut ?: last, last),
                breakMillis = cur.breakMillis + brk,
            )
        }
        for (s in d.shifts) {
            add(WorkCalc.dayOf(s.start), s.netMillis, s, false, s.start, s.end, s.breakMinutes * MINUTE)
        }
        d.active?.let { a ->
            val brk = a.manualBreak(at) + WorkCalc.lunchOverlap(a.start, at, d.settings)
            add(WorkCalc.dayOf(a.start), activeWorked(at, d), null, true, a.start, at, brk)
        }
        return map.mapValues { (_, v) -> v.copy(shifts = v.shifts.sortedBy { it.start }) }
    }

    /** 今天預計滿工時的時間（休息中或已滿則為 null） */
    fun estimatedEnd(at: Long, d: AppData = _data.value): Long? {
        val a = d.active ?: return null
        if (a.isOnBreak) return null
        val today = days(at, d)[WorkCalc.dayOf(at)]?.worked ?: 0L
        val remain = d.settings.targetMillis - today
        if (remain <= 0) return null
        var t = at + remain
        repeat(4) { t = at + remain + WorkCalc.lunchOverlap(a.start, at, t, d.settings) }
        return t
    }

    // ---------- 匯出 ----------

    fun csv(d: AppData = _data.value): String {
        fun cell(s: String) =
            if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val lines = mutableListOf("日期,上班,下班,休息(分),工時(小時),地點,備註,自動打卡")
        for (s in d.shifts.sortedBy { it.start }) {
            lines += listOf(
                Fmt.ymd(WorkCalc.dayOf(s.start)), Fmt.hm(s.start), Fmt.hm(s.end),
                s.breakMinutes.toString(), String.format(java.util.Locale.US, "%.2f", s.netMillis / HOUR.toDouble()),
                cell(s.placeName ?: ""), cell(s.note), if (s.isAuto) "是" else "",
            ).joinToString(",")
        }
        return lines.joinToString("\n")
    }
}
