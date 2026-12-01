package com.worktime.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.worktime.app.R
import com.worktime.app.data.BackgroundImage
import com.worktime.app.data.Store
import com.worktime.app.data.Workplace

@Composable
fun MainScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editingPlace by remember { mutableStateOf<Workplace?>(null) }

    val place = editingPlace
    if (place != null) {
        BackHandler { editingPlace = null }
        val isNew = Store.data.value.settings.workplaces.none { it.id == place.id }
        WorkplaceEditorScreen(place = place, isNew = isNew, onClose = { editingPlace = null })
        return
    }

    // 自選背景圖片：圖片上再蓋一層半透明底色，讓文字看得清楚
    val context = LocalContext.current
    val data by Store.data.collectAsState()
    val version = data.settings.backgroundVersion
    val backgroundImage by produceState<ImageBitmap?>(null, version) {
        value = if (version > 0) BackgroundImage.load(context) else null
    }
    val baseColor = MaterialTheme.colorScheme.background

    Box(Modifier.fillMaxSize().background(baseColor)) {
        backgroundImage?.let { img ->
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(baseColor.copy(alpha = data.settings.backgroundDim)))
        }
        AppScaffold(tab = tab, onTab = { tab = it }, onEditPlace = { editingPlace = it })
    }
}

@Composable
private fun AppScaffold(tab: Int, onTab: (Int) -> Unit, onEditPlace: (Workplace) -> Unit) {
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { onTab(0) },
                    icon = { Icon(painterResource(R.drawable.ic_stat_clock), contentDescription = null) },
                    label = { Text("今日") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { onTab(1) },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text("紀錄") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { onTab(2) },
                    icon = { Icon(painterResource(R.drawable.ic_bar_chart), contentDescription = null) },
                    label = { Text("統計") },
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { onTab(3) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("設定") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> TodayScreen()
                1 -> HistoryScreen()
                2 -> StatsScreen()
                else -> SettingsScreen(onEditPlace = onEditPlace)
            }
        }
    }
}
