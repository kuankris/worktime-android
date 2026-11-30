package com.worktime.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worktime.app.data.Fmt
import com.worktime.app.data.Store
import com.worktime.app.data.WorkCalc

@Composable
fun TodayScreen() {
    val d by Store.data.collectAsState()
    val now = rememberNow()
    var editor by remember { mutableStateOf<EditorTarget?>(null) }

    val days = remember(d, now) { Store.days(now, d) }
    val todayDate = WorkCalc.dayOf(now)
    val today = days[todayDate]
    val target = d.settings.targetMillis
    val worked = today?.worked ?: 0L
    val over = worked >= target
    val overtime = WorkCalc.overtime(worked, d.settings)
    val active = d.active
    val amber = LocalAmber.current
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 標題與狀態
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(Fmt.monthDayWeek(todayDate), style = MaterialTheme.typography.bodyMedium, color = muted)
                Text("今日工時", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            val (label, color) = when {
                active?.isOnBreak == true -> "休息中" to amber
                active != null -> "上班中" to accent
                today?.shifts?.isNotEmpty() == true -> "已下班" to muted
                else -> "尚未上班" to muted
            }
            Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(6.dp))
                    Text(label, color = color, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 圓環
        SectionCard {
            val progress = if (target > 0) (worked.toFloat() / target).coerceIn(0f, 1f) else 0f
            val track = MaterialTheme.colorScheme.surfaceVariant
            Box(Modifier.size(232.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    if (worked >= 60_000) {
                        drawArc(
                            if (over) amber else accent, -90f, 360f * progress, false, topLeft, arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("今日已工作", style = MaterialTheme.typography.bodySmall, color = muted)
                    Text(Fmt.hms(worked), fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (over) "超過標準 ${Fmt.dur(worked - target)}" + (if (overtime > 0) " · 加班 ${Fmt.dur(overtime)}" else "")
                        else "距離下班還有 ${Fmt.dur(target - worked)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (over) amber else muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(12.dp))
            val (outLabel, outValue) = when {
                active != null && over -> "滿工時於" to Fmt.hm(now - (worked - target))
                active != null && active.isOnBreak -> "預計下班" to "休息中"
                active != null -> "預計下班" to (Store.estimatedEnd(now, d)?.let { Fmt.hm(it) } ?: "—")
                else -> today?.lastOut?.let { "下班" to Fmt.hm(it) } ?: ("預計下班" to "—")
            }
            Row(Modifier.fillMaxWidth()) {
                TrioItem("上班", today?.firstIn?.let { Fmt.hm(it) } ?: "—", Modifier.weight(1f))
                TrioItem("休息", "${(today?.breakMillis ?: 0L) / 60_000} 分", Modifier.weight(1f))
                TrioItem(outLabel, outValue, Modifier.weight(1f))
            }
        }

        // 按鈕
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { if (active != null) Store.clockOut() else Store.clockIn() },
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (active != null) MaterialTheme.colorScheme.primaryContainer else accent,
                    contentColor = if (active != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(if (active != null) "下班打卡" else "上班打卡", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { Store.toggleBreak() },
                enabled = active != null,
                modifier = Modifier.width(104.dp).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (active?.isOnBreak == true) amber.copy(alpha = 0.15f) else Color.Transparent,
                    contentColor = if (active?.isOnBreak == true) amber else MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text(if (active?.isOnBreak == true) "結束休息" else "休息")
            }
        }

        // 本週
        SectionCard {
            val start = WorkCalc.weekStart(todayDate)
            val week = (0..6).map { i -> start.plusDays(i.toLong()).let { it to (days[it]?.worked ?: 0L) } }
            val total = week.sumOf { it.second }
            val maxV = maxOf(target * 1.25, week.maxOf { it.second }.toDouble())
            Row(verticalAlignment = Alignment.Bottom) {
                Text("本週累計", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(Fmt.hours(total), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(" / ${Fmt.hours(target * 5)} 小時", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                week.forEach { (day, v) ->
                    val isToday = day == todayDate
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight((v / maxV).toFloat().coerceIn(0f, 1f))
                                    .background(if (v > target) amber else accent),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (isToday) "今天" else Fmt.weekday(day),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) MaterialTheme.colorScheme.onSurface else muted,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        // 今日紀錄
        SectionCard {
            val shifts = today?.shifts.orEmpty()
            if (shifts.isEmpty() && active == null) {
                Text("今天還沒有打卡。忘記打卡了嗎？", style = MaterialTheme.typography.bodyMedium, color = muted)
            } else {
                Text("今日紀錄", style = MaterialTheme.typography.titleMedium)
                shifts.forEach { s ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    ShiftRow(s) { editor = EditorTarget.Edit(s) }
                }
                if (active != null && today?.hasLive == true) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Column(Modifier.fillMaxWidth().clickable { editor = EditorTarget.Active }.padding(vertical = 10.dp)) {
                        Text("${Fmt.hm(active.start)} – 上班中", color = accent, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            listOfNotNull(active.placeName, if (active.isAuto) "自動打卡" else null, "點此修改上班時間").joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = muted,
                        )
                    }
                }
            }
            TextButton(onClick = { editor = EditorTarget.New }) { Text("＋ 補登一筆") }
        }
    }

    editor?.let { target -> ShiftEditorDialog(target = target, onDismiss = { editor = null }) }
}

@Composable
private fun TrioItem(title: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}
