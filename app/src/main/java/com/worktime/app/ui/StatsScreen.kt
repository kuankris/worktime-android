package com.worktime.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worktime.app.data.AppData
import com.worktime.app.data.Fmt
import com.worktime.app.data.HOUR
import com.worktime.app.data.Store
import com.worktime.app.data.WorkCalc
import java.time.LocalDate
import java.time.YearMonth

private data class StatBar(val label: String, val baseH: Double, val overH: Double)

private data class StatSummary(
    val label: String,
    val bars: List<StatBar>,
    val total: Long,
    val overtime: Long,
    val pay: Double,
    val workDays: Int,
    val longest: Long,
    val avgIn: String,
    val avgOut: String,
)

private fun summarize(d: AppData, week: Boolean, offset: Int): StatSummary {
    val today = LocalDate.now(WorkCalc.zone)
    val dates: List<LocalDate>
    val label: String
    if (week) {
        val start = WorkCalc.weekStart(today).plusWeeks(offset.toLong())
        dates = (0..6).map { start.plusDays(it.toLong()) }
        label = "${Fmt.md(dates.first())} – ${Fmt.md(dates.last())}"
    } else {
        val ym = YearMonth.from(today).plusMonths(offset.toLong())
        dates = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
        label = Fmt.yearMonth(ym)
    }
    val map = Store.days(System.currentTimeMillis(), d)
    val target = d.settings.targetMillis
    var total = 0L
    var overtime = 0L
    var pay = 0.0
    var workDays = 0
    var longest = 0L
    val ins = mutableListOf<Int>()
    val outs = mutableListOf<Int>()
    val bars = dates.map { date ->
        val sum = map[date]
        val worked = sum?.worked ?: 0L
        if (sum != null && worked > 0) {
            total += worked
            workDays++
            longest = maxOf(longest, worked)
            val ot = WorkCalc.overtime(worked, d.settings)
            overtime += ot
            pay += WorkCalc.overtimePay(ot, d.settings)
            sum.firstIn?.let { ins += WorkCalc.minutesOfDay(it) }
            val last = sum.lastOut
            if (!sum.hasLive && last != null) {
                outs += WorkCalc.minutesOfDay(last) + if (WorkCalc.dayOf(last) != date) 1440 else 0
            }
        }
        val barLabel = if (week) Fmt.weekday(date).removePrefix("週")
        else if (date.dayOfMonth == 1 || date.dayOfMonth % 5 == 0) date.dayOfMonth.toString() else ""
        StatBar(barLabel, minOf(worked, target) / HOUR.toDouble(), maxOf(0L, worked - target) / HOUR.toDouble())
    }
    fun avg(list: List<Int>) = if (list.isEmpty()) "—" else Fmt.minutesOfDay(list.sum() / list.size)
    return StatSummary(label, bars, total, overtime, pay, workDays, longest, avg(ins), avg(outs))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen() {
    val d by Store.data.collectAsState()
    var week by remember { mutableStateOf(true) }
    var offset by remember { mutableIntStateOf(0) }
    val s = remember(d, week, offset) { summarize(d, week, offset) }
    val amber = LocalAmber.current
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val targetH = d.settings.targetHours

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("統計", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = week, onClick = { week = true; offset = 0 }, label = { Text("週") })
            FilterChip(selected = !week, onClick = { week = false; offset = 0 }, label = { Text("月") })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一期") }
            Text(s.label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { offset += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一期") }
        }

        SectionCard {
            Text("總工時", style = MaterialTheme.typography.bodySmall, color = muted)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.hours(s.total), fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text(" 小時", color = muted, modifier = Modifier.padding(bottom = 8.dp).weight(1f))
                Surface(shape = RoundedCornerShape(50), color = amber.copy(alpha = 0.12f), modifier = Modifier.padding(bottom = 10.dp)) {
                    Text(
                        "加班 ${Fmt.hours(s.overtime)} h", color = amber,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val outline = MaterialTheme.colorScheme.onSurfaceVariant
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                val n = s.bars.size
                val gap = if (n <= 7) 10.dp.toPx() else 3.dp.toPx()
                val bw = (size.width - gap * (n - 1)) / n
                val top = maxOf(targetH * 1.4, s.bars.maxOf { it.baseH + it.overH })
                val radius = CornerRadius(3.dp.toPx())
                s.bars.forEachIndexed { i, b ->
                    val x = i * (bw + gap)
                    val baseH = (b.baseH / top * size.height).toFloat()
                    val overH = (b.overH / top * size.height).toFloat()
                    if (baseH > 0) drawRoundRect(accent, Offset(x, size.height - baseH), Size(bw, baseH), radius)
                    if (overH > 0) drawRoundRect(amber, Offset(x, size.height - baseH - overH), Size(bw, overH), radius)
                }
                val ty = size.height - (targetH / top * size.height).toFloat()
                drawLine(
                    outline.copy(alpha = 0.6f), Offset(0f, ty), Offset(size.width, ty),
                    strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (s.bars.size <= 7) 10.dp else 3.dp)) {
                s.bars.forEach {
                    Text(it.label, fontSize = 10.sp, color = muted, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(accent, "正常工時")
                Legend(amber, "超出標準")
                Text("虛線：標準工時", style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("出勤天數", "${s.workDays}", Modifier.weight(1f), unit = "天")
            StatTile("平均每日", if (s.workDays > 0) Fmt.hours(s.total / s.workDays) else "0", Modifier.weight(1f), unit = "h")
            StatTile("加班", Fmt.hours(s.overtime), Modifier.weight(1f), unit = "h", tint = amber)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("平均上班", s.avgIn, Modifier.weight(1f))
            StatTile("平均下班", s.avgOut, Modifier.weight(1f))
            StatTile("最長一天", Fmt.hours(s.longest), Modifier.weight(1f), unit = "h")
        }

        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                val onDark = MaterialTheme.colorScheme.onPrimaryContainer
                Text("加班費試算 · 時薪 NT$ ${Fmt.money(d.settings.hourlyRate)}", color = onDark.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                Text("NT$ ${Fmt.money(s.pay)}", color = onDark, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(
                    "平日加班前 2 小時 ×1.34、第 3–4 小時 ×1.67（勞基法第 24 條）。休息日與國定假日倍率不同，實際以公司規定為準。",
                    color = onDark.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
