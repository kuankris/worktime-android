package com.worktime.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.worktime.app.data.Fmt
import com.worktime.app.data.HOUR
import com.worktime.app.data.MINUTE
import com.worktime.app.data.Shift
import com.worktime.app.data.Store
import com.worktime.app.data.WorkCalc
import kotlin.math.max

/** 補登、編輯紀錄，或修改上班中的開始時間 */
@Composable
fun ShiftEditorDialog(target: EditorTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val d = Store.data.value
    val isActive = target is EditorTarget.Active
    val initial: Shift? = (target as? EditorTarget.Edit)?.shift
    val baseStart = remember {
        when {
            isActive -> d.active?.start ?: System.currentTimeMillis()
            initial != null -> initial.start
            else -> WorkCalc.startOfDay(WorkCalc.dayOf(System.currentTimeMillis())) + 9 * HOUR
        }
    }

    var date by remember { mutableStateOf(WorkCalc.dayOf(baseStart)) }
    var startMin by remember { mutableIntStateOf(WorkCalc.minutesOfDay(baseStart)) }
    var endMin by remember { mutableIntStateOf(initial?.let { WorkCalc.minutesOfDay(it.end) } ?: (18 * 60)) }
    var breakMin by remember { mutableIntStateOf(initial?.breakMinutes ?: 0) }
    var breakTouched by remember { mutableStateOf(initial != null) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val startMs = WorkCalc.startOfDay(date) + startMin * MINUTE
    val endMs = (WorkCalc.startOfDay(date) + endMin * MINUTE).let { if (it <= startMs) it + 24 * HOUR else it }
    val autoBreak = (WorkCalc.lunchOverlap(startMs, endMs, d.settings) / MINUTE).toInt()
    val breakValue = if (breakTouched) breakMin else autoBreak
    val crossesDay = WorkCalc.dayOf(endMs) != date

    val title = when (target) {
        EditorTarget.New -> "補登打卡"
        is EditorTarget.Edit -> "編輯紀錄"
        EditorTarget.Active -> "修改上班時間"
    }

    fun save() {
        val now = System.currentTimeMillis()
        if (isActive) {
            if (startMs > now) {
                error = "上班時間不能晚於現在"
                return
            }
            Store.updateActiveStart(startMs)
            onDismiss()
            return
        }
        if (endMs > now + MINUTE) {
            error = "不能登記未來的時間"
            return
        }
        if (endMs - startMs <= breakValue * MINUTE) {
            error = "休息時間比上班時間還長"
            return
        }
        val base = initial ?: Shift(start = startMs, end = endMs, breakMinutes = breakValue)
        Store.upsert(base.copy(start = startMs, end = endMs, breakMinutes = breakValue, note = note.trim().take(60)))
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingRow("日期") {
                    TextButton(onClick = { pickDate(context, date) { date = it } }) {
                        Text("${Fmt.ymd(date)} ${Fmt.weekday(date)}")
                    }
                }
                SettingRow("上班") {
                    TextButton(onClick = { pickTime(context, startMin) { startMin = it } }) { Text(Fmt.minutesOfDay(startMin)) }
                }
                if (!isActive) {
                    SettingRow("下班", subtitle = if (crossesDay) "隔天" else null) {
                        TextButton(onClick = { pickTime(context, endMin) { endMin = it } }) { Text(Fmt.minutesOfDay(endMin)) }
                    }
                    SettingRow("休息", subtitle = if (!breakTouched) "依午休設定自動帶入" else null) {
                        TextButton(onClick = { breakMin = max(0, breakValue - 5); breakTouched = true }) { Text("－") }
                        Text("$breakValue 分")
                        TextButton(onClick = { breakMin = breakValue + 5; breakTouched = true }) { Text("＋") }
                    }
                    SettingRow("工時") {
                        Text(
                            "${Fmt.hours(max(0L, endMs - startMs - breakValue * MINUTE))} 小時",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(60) },
                        label = { Text("備註（選填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text("儲存") } },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("刪除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("確定要刪除這筆紀錄？") },
            confirmButton = {
                TextButton(onClick = {
                    Store.delete(initial)
                    confirmDelete = false
                    onDismiss()
                }) { Text("刪除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}
