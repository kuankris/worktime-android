package com.worktime.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.worktime.app.data.Fmt
import com.worktime.app.data.Store
import com.worktime.app.data.WorkCalc
import java.time.YearMonth

@Composable
fun HistoryScreen() {
    val d by Store.data.collectAsState()
    var month by remember { mutableStateOf(YearMonth.now(WorkCalc.zone)) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    val amber = LocalAmber.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val days = remember(d) { Store.days(System.currentTimeMillis(), d) }
    val list = days.values.filter { YearMonth.from(it.day) == month }.sortedByDescending { it.day }
    val total = list.sumOf { it.worked }
    val overtime = list.sumOf { WorkCalc.overtime(it.worked, d.settings) }
    val workDays = list.count { it.worked > 0 }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("出勤紀錄", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { editor = EditorTarget.New }) { Text("＋ 補登") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上個月")
                }
                Text(
                    Fmt.yearMonth(month),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下個月")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("出勤天數", "$workDays", Modifier.weight(1f), unit = "天")
                StatTile("總工時", Fmt.hours(total), Modifier.weight(1f), unit = "h")
                StatTile("加班", Fmt.hours(overtime), Modifier.weight(1f), unit = "h", tint = amber)
            }
        }
        if (list.isEmpty()) {
            item {
                SectionCard {
                    Text("這個月還沒有紀錄。到「今日」打卡，或按右上角「補登」新增。", color = muted)
                }
            }
        }
        items(list, key = { it.day.toString() }) { day ->
            val ot = WorkCalc.overtime(day.worked, d.settings)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${day.day.dayOfMonth} 日", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("  ${Fmt.weekday(day.day)}", color = muted, modifier = Modifier.weight(1f))
                    Text("${Fmt.hours(day.worked)} 小時", color = muted)
                    if (ot > 0) {
                        Surface(shape = RoundedCornerShape(50), color = amber.copy(alpha = 0.12f), modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                "加班 ${Fmt.hours(ot)}h",
                                color = amber,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                day.shifts.forEach { s ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    ShiftRow(s) { editor = EditorTarget.Edit(s) }
                }
                val active = d.active
                if (day.hasLive && active != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Column(Modifier.fillMaxWidth().clickable { editor = EditorTarget.Active }.padding(vertical = 10.dp)) {
                        Text("${Fmt.hm(active.start)} – 上班中", color = MaterialTheme.colorScheme.primary)
                        Text("點此修改上班時間", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
            }
        }
    }

    editor?.let { target -> ShiftEditorDialog(target = target, onDismiss = { editor = null }) }
}
