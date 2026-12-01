package com.worktime.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.worktime.app.data.BackgroundImage
import com.worktime.app.data.Fmt
import com.worktime.app.data.Store
import com.worktime.app.data.WorkSettings
import com.worktime.app.data.Workplace
import com.worktime.app.location.GeofenceManager
import com.worktime.app.notify.Notifier
import java.io.File
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onEditPlace: (Workplace) -> Unit) {
    val context = LocalContext.current
    val d by Store.data.collectAsState()
    val s = d.settings
    val message by GeofenceManager.lastMessage.collectAsState()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    // 權限狀態：從系統設定回來時重新檢查
    var permTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permTick++ }
    val hasFine = remember(permTick) { GeofenceManager.hasFine(context) }
    val hasBackground = remember(permTick) { GeofenceManager.hasBackground(context) }
    val canNotify = remember(permTick) { Notifier.canNotify(context) }

    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permTick++
        GeofenceManager.sync(context)
    }
    val fineLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permTick++
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted && Build.VERSION.SDK_INT >= 29 && !GeofenceManager.hasBackground(context)) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            GeofenceManager.sync(context)
        }
    }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val requestLocation = {
        if (!GeofenceManager.hasFine(context)) {
            fineLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (Build.VERSION.SDK_INT >= 29 && !GeofenceManager.hasBackground(context)) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    LaunchedEffect(s.autoClockEnabled, s.workplaces) { GeofenceManager.sync(context) }

    // 背景圖片：用系統的相片挑選器，不需要相簿權限
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                val ok = BackgroundImage.import(context, uri)
                importing = false
                if (ok) {
                    Store.updateSettings { it.copy(backgroundVersion = System.currentTimeMillis()) }
                } else {
                    Toast.makeText(context, "這張圖片無法使用，請換一張試試", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    var dim by remember(s.backgroundDim) { mutableFloatStateOf(s.backgroundDim) }

    var confirmClear by remember { mutableStateOf(false) }
    var rateText by rememberSaveable { mutableStateOf(Fmt.money(s.hourlyRate).replace(",", "")) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("設定", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        // ---------- 外觀 ----------
        SectionLabel("外觀")
        SectionCard {
            Text("主題", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                listOf("light" to "淺色", "dark" to "深色", "system" to "跟隨系統").forEach { (v, label) ->
                    FilterChip(
                        selected = s.themeMode == v,
                        onClick = { Store.updateSettings { it.copy(themeMode = v) } },
                        label = { Text(label) },
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.padding(top = 8.dp))
            val hasBackground = s.backgroundVersion > 0
            SettingRow("背景圖片", if (hasBackground) "已設定自己的照片" else "選一張自己的照片當背景") {
                if (importing) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(if (hasBackground) "更換" else "選擇圖片") }
                    if (hasBackground) {
                        TextButton(onClick = {
                            BackgroundImage.clear(context)
                            Store.updateSettings { it.copy(backgroundVersion = 0L) }
                        }) { Text("移除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            if (hasBackground) {
                Text(
                    "淡化程度 ${(dim * 100).roundToInt()}%（越高文字越清楚）",
                    style = MaterialTheme.typography.bodySmall, color = muted,
                )
                Slider(
                    value = dim,
                    onValueChange = { dim = it },
                    onValueChangeFinished = { Store.updateSettings { it.copy(backgroundDim = dim) } },
                    valueRange = 0.2f..0.9f,
                )
            }
        }

        // ---------- 工作規則 ----------
        SectionLabel("工作規則")
        SectionCard {
            SettingRow("每日標準工時", "不含休息時間") {
                TextButton(onClick = { Store.updateSettings { it.copy(targetHours = (it.targetHours - 0.5).coerceAtLeast(1.0)) } }) { Text("－") }
                Text("${s.targetHours.toString().removeSuffix(".0")} 小時")
                TextButton(onClick = { Store.updateSettings { it.copy(targetHours = (it.targetHours + 0.5).coerceAtMost(16.0)) } }) { Text("＋") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            SettingRow("自動扣除午休", "工作時段遇到午休會自動暫停計時") {
                Switch(checked = s.lunchEnabled, onCheckedChange = { v -> Store.updateSettings { it.copy(lunchEnabled = v) } })
            }
            if (s.lunchEnabled) {
                SettingRow("午休開始") {
                    TextButton(onClick = {
                        pickTime(context, s.lunchStartMinutes) { m -> Store.updateSettings { it.copy(lunchStartMinutes = m) } }
                    }) { Text(Fmt.minutesOfDay(s.lunchStartMinutes)) }
                }
                SettingRow("午休結束") {
                    TextButton(onClick = {
                        pickTime(context, s.lunchEndMinutes) { m -> Store.updateSettings { it.copy(lunchEndMinutes = m) } }
                    }) { Text(Fmt.minutesOfDay(s.lunchEndMinutes)) }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Text("加班計算單位（未滿一個單位不計）", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "每分鐘", 15 to "15 分", 30 to "30 分", 60 to "1 小時").forEach { (v, label) ->
                    FilterChip(
                        selected = s.overtimeUnitMinutes == v,
                        onClick = { Store.updateSettings { it.copy(overtimeUnitMinutes = v) } },
                        label = { Text(label) },
                    )
                }
            }
            OutlinedTextField(
                value = rateText,
                onValueChange = { t ->
                    rateText = t.filter { c -> c.isDigit() || c == '.' }.take(8)
                    rateText.toDoubleOrNull()?.let { r -> Store.updateSettings { it.copy(hourlyRate = r) } }
                },
                label = { Text("時薪 (NT$)") },
                supportingText = { Text("月薪制可用月薪 ÷ 240 估算") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        // ---------- 自動打卡 ----------
        SectionLabel("自動打卡")
        SectionCard {
            SettingRow("抵達 / 離開工作地點自動打卡") {
                Switch(checked = s.autoClockEnabled, onCheckedChange = { v ->
                    Store.updateSettings { it.copy(autoClockEnabled = v) }
                    if (v) requestLocation()
                })
            }
            s.workplaces.forEach { w ->
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingRow(
                        title = w.name,
                        subtitle = (if (w.address.isBlank()) "" else "${w.address} · ") + "範圍 ${w.radius.toInt()} 公尺",
                        onClick = { onEditPlace(w) },
                    ) {
                        Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "編輯", tint = muted)
                    }
                }
            }
            if (s.workplaces.size < WorkSettings.MAX_WORKPLACES) {
                TextButton(onClick = {
                    val (lat, lon) = GeofenceManager.lastKnown ?: (25.0478 to 121.5170) // 預設台北車站
                    val n = s.workplaces.size
                    onEditPlace(Workplace(name = if (n == 0) "公司" else "工作地點 ${n + 1}", latitude = lat, longitude = lon))
                }) { Text(if (s.workplaces.isEmpty()) "＋ 設定工作地點" else "＋ 新增工作地點") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            SettingRow("定位權限") {
                Text(
                    when {
                        !hasFine -> "未允許"
                        !hasBackground -> "僅使用 App 時"
                        else -> "一律允許"
                    },
                    color = if (hasFine && hasBackground) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            if (!hasFine || !hasBackground) {
                Button(onClick = { requestLocation() }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (!hasFine) "允許使用定位" else "改為「一律允許」")
                }
            }
            TextButton(onClick = { openAppSettings(context) }) { Text("打開系統的 App 設定") }
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = muted)
            Text(
                "定位權限要選「一律允許」，App 關著也會在你進出範圍時自動打卡並發通知。偵測通常會晚幾分鐘。離開後 15 分鐘內回來會接續同一段工時。" +
                    "小米、OPPO、vivo、華為等手機會限制背景執行，請到系統設定把「工時」的電池最佳化設為不限制。",
                style = MaterialTheme.typography.bodySmall, color = muted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        // ---------- 提醒 ----------
        SectionLabel("提醒")
        SectionCard {
            SettingRow("滿標準工時時通知我") {
                Switch(checked = s.notifyEndOfDay, onCheckedChange = { v -> Store.updateSettings { it.copy(notifyEndOfDay = v) } })
            }
            if (!canNotify && Build.VERSION.SDK_INT >= 33) {
                Button(onClick = { notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                    Text("允許通知")
                }
            }
        }

        // ---------- 資料 ----------
        SectionLabel("資料")
        SectionCard {
            TextButton(onClick = { shareCsv(context) }) { Text("匯出 CSV（可用 Excel 開啟）") }
            TextButton(onClick = { confirmClear = true }) {
                Text("清除全部紀錄", color = MaterialTheme.colorScheme.error)
            }
            Text(
                "紀錄存在這支手機裡，Android 的 Google 備份也會一起備份。",
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("確定清除全部紀錄？") },
            text = { Text("此動作無法復原。") },
            confirmButton = {
                TextButton(onClick = { Store.deleteAll(); confirmClear = false }) {
                    Text("清除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private fun shareCsv(context: Context) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "工時紀錄-${LocalDate.now()}.csv")
    // 加上 BOM，Excel 打開中文不會亂碼
    file.writeText("﻿" + Store.csv())
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "匯出工時紀錄"))
}
