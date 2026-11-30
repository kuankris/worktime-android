package com.worktime.app.ui

import android.Manifest
import android.content.Context
import android.location.Geocoder
import android.view.ViewOutlineProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.worktime.app.data.Store
import com.worktime.app.data.Workplace
import com.worktime.app.location.GeofenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polygon
import java.util.Locale

private data class SearchHit(val name: String, val address: String, val lat: Double, val lon: Double)

/** 新增或編輯工作地點：搜尋地址、拖動地圖選點、或用目前位置 */
@Composable
fun WorkplaceEditorScreen(place: Workplace, isNew: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    var name by remember { mutableStateOf(place.name) }
    var nameEdited by remember { mutableStateOf(false) }
    var radius by remember { mutableFloatStateOf(place.radius) }
    var center by remember { mutableStateOf(GeoPoint(place.latitude, place.longitude)) }
    var address by remember { mutableStateOf(place.address) }
    var skipGeocode by remember { mutableStateOf(place.address.isNotEmpty()) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            // 地圖只畫在自己的範圍內，避免蓋到上方標題列和下方欄位
            outlineProvider = ViewOutlineProvider.BOUNDS
            clipToOutline = true
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(17.0)
            controller.setCenter(GeoPoint(place.latitude, place.longitude))
        }
    }
    val circle = remember {
        Polygon(mapView).apply {
            fillPaint.color = 0x2E3451D1
            outlinePaint.color = 0xFF3451D1.toInt()
            outlinePaint.strokeWidth = 4f
        }
    }

    DisposableEffect(Unit) {
        mapView.overlays.add(circle)
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val c = mapView.mapCenter
                center = GeoPoint(c.latitude, c.longitude)
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean = false
        }
        mapView.addMapListener(listener)
        mapView.onResume()
        onDispose {
            mapView.removeMapListener(listener)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // 範圍圓圈跟著地圖中心移動
    LaunchedEffect(center, radius) {
        circle.points = Polygon.pointsAsCircle(center, radius.toDouble())
        mapView.invalidate()
    }

    // 地圖停下來後查地址
    LaunchedEffect(center) {
        if (skipGeocode) {
            skipGeocode = false
            return@LaunchedEffect
        }
        delay(700)
        reverseGeocode(context, center)?.let { address = it }
    }

    fun moveTo(lat: Double, lon: Double) {
        center = GeoPoint(lat, lon)
        mapView.controller.animateTo(GeoPoint(lat, lon))
    }

    fun locate() {
        locating = true
        GeofenceManager.requestCurrentLocation(context) { p ->
            locating = false
            if (p != null) moveTo(p.first, p.second)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.ACCESS_FINE_LOCATION] == true) locate()
    }

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        focus.clearFocus()
        searching = true
        searchMessage = null
        scope.launch {
            results = search(context, q, center)
            searchMessage = if (results.isEmpty()) "找不到符合的地點，換個關鍵字試試" else null
            searching = false
        }
    }

    fun save() {
        Store.saveWorkplace(
            place.copy(
                name = name.trim().ifEmpty { "工作地點" },
                latitude = center.latitude,
                longitude = center.longitude,
                radius = radius,
                address = address,
            ),
        )
        onClose()
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding(),
    ) {
        // 標題列
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose) { Text("取消") }
            Text(
                if (isNew) "新增工作地點" else "編輯工作地點",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { save() }) { Text("儲存", fontWeight = FontWeight.Bold) }
        }

        // 地圖
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize().clipToBounds())
            // 大頭針尖端對準地圖正中央
            Icon(
                Icons.Filled.Place, contentDescription = null, tint = accent,
                modifier = Modifier.align(Alignment.Center).offset(y = (-20).dp).size(40.dp),
            )
            Text(
                "© OpenStreetMap contributors",
                fontSize = 10.sp,
                color = Color(0xFF333333),
                modifier = Modifier.align(Alignment.BottomStart).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp, vertical = 1.dp),
            )

            // 搜尋
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜尋地址或公司名稱") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            when {
                                searching -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                query.isNotEmpty() -> IconButton(onClick = { query = ""; results = emptyList(); searchMessage = null }) {
                                    Icon(Icons.Filled.Close, contentDescription = "清除搜尋")
                                }
                                else -> {}
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    searchMessage?.let {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Text(it, color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                    if (results.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        LazyColumn(Modifier.heightIn(max = 260.dp)) {
                            items(results) { hit ->
                                Column(
                                    Modifier.fillMaxWidth().clickable {
                                        skipGeocode = true
                                        address = hit.address
                                        if (isNew && !nameEdited) name = hit.name
                                        results = emptyList()
                                        moveTo(hit.lat, hit.lon)
                                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(hit.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                    if (hit.address.isNotEmpty()) {
                                        Text(hit.address, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2)
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // 下方設定
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30); nameEdited = true },
                label = { Text("名稱，例如：總公司") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (address.isEmpty()) "地址：移動地圖選擇位置" else "地址：$address",
                style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 2,
            )
            SettingRow("偵測範圍", "太小容易漏偵測，建議 150 公尺以上") {
                TextButton(onClick = { radius = (radius - 50f).coerceAtLeast(100f) }) { Text("－") }
                Text("${radius.toInt()} 公尺")
                TextButton(onClick = { radius = (radius + 50f).coerceAtMost(500f) }) { Text("＋") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        if (GeofenceManager.hasFine(context)) {
                            locate()
                        } else {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        }
                    },
                    enabled = !locating,
                ) {
                    if (locating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("移到我目前的位置")
                }
                if (!isNew) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("刪除這個地點", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("確定刪除「${place.name}」？") },
            confirmButton = {
                TextButton(onClick = {
                    Store.deleteWorkplace(place)
                    confirmDelete = false
                    onClose()
                }) { Text("刪除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}

@Suppress("DEPRECATION")
private suspend fun reverseGeocode(context: Context, p: GeoPoint): String? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    try {
        Geocoder(context, Locale.TAIWAN).getFromLocation(p.latitude, p.longitude, 1)
            ?.firstOrNull()?.getAddressLine(0)
    } catch (e: Exception) {
        null
    }
}

@Suppress("DEPRECATION")
private suspend fun search(context: Context, query: String, near: GeoPoint): List<SearchHit> = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext emptyList()
    try {
        val geocoder = Geocoder(context, Locale.TAIWAN)
        // 先找附近（約 50 公里內），找不到再全區搜尋
        val nearby = geocoder.getFromLocationName(
            query, 10,
            near.latitude - 0.5, near.longitude - 0.5, near.latitude + 0.5, near.longitude + 0.5,
        ).orEmpty()
        val list = nearby.ifEmpty { geocoder.getFromLocationName(query, 10).orEmpty() }
        list.map { a ->
            val line = a.getAddressLine(0) ?: ""
            SearchHit(
                name = a.featureName?.takeIf { it.isNotBlank() && !it.all(Char::isDigit) } ?: query,
                address = line,
                lat = a.latitude,
                lon = a.longitude,
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}
