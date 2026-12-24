package com.example.stepcounter

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

sealed interface Screen {
    data object Main : Screen
    data object Plans : Screen
    data object History : Screen
    data object Settings : Screen
    data class Summary(val draft: Draft) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        val store = Store.get(this)
        MidnightWorker.schedule(this)
        setContent { FastStepTheme(store.theme) { Root(store) } }
    }
}

@Composable
fun Root(store: Store) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf<Screen>(Screen.Main) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var granted by remember { mutableStateOf(Notifier.hasAR(ctx)) }
    val resumed = rememberResumed()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = Notifier.hasAR(ctx)
        Notifier.syncService(ctx)
    }
    fun requestPerms() {
        val need = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= 29 && !granted) need += Manifest.permission.ACTIVITY_RECOGNITION
        if (need.isNotEmpty()) launcher.launch(need.toTypedArray())
    }
    LaunchedEffect(Unit) {
        requestPerms()
        store.steps.prune(); store.pruneFasts()
        Notifier.syncService(ctx)
        Alarms.schedule(ctx)
    }
    LaunchedEffect(resumed) {
        if (resumed) { store.todaySteps = store.steps.today(); Notifier.refresh(ctx) }
    }

    // In-app step listener (only while the screen is visible; the service covers the background).
    DisposableEffect(resumed, store.stepsOn, granted) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { store.steps.onSensor(e.values[0].toLong()) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (resumed && store.stepsOn && granted && sensor != null)
            sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }

    val importers = rememberImporters(store)

    val back: (() -> Unit)? = when (val s = screen) {
        Screen.Main -> null
        is Screen.Summary -> ({ screen = if (s.draft.fromActive) Screen.Main else Screen.History })
        else -> ({ screen = Screen.Main })
    }
    BackHandler(enabled = back != null) { back?.invoke() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
      Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val title = when (screen) {
                Screen.Main -> "FastStep"
                Screen.Plans -> "Plans"
                Screen.History -> "History"
                Screen.Settings -> "Settings"
                is Screen.Summary -> "Your fast"
            }
            TopBar(title, back) {
                if (screen == Screen.Main) {
                    IconButton({ screen = Screen.History }) { Icon(HistoryIcon, "History", tint = Color.White) }
                    IconButton({ screen = Screen.Settings }) { Icon(Icons.Filled.Settings, "Settings", tint = Color.White) }
                }
            }
            Box(Modifier.weight(1f)) {
                when (val s = screen) {
                    Screen.Main -> if (tab == 0)
                        FastingScreen(store, { screen = Screen.Plans }, { screen = Screen.Summary(it) })
                    else StepsScreen(store, granted, { requestPerms() }, importers.steps)
                    Screen.Plans -> PlansScreen(store) { screen = Screen.Main }
                    Screen.History -> HistoryScreen(store) { screen = Screen.Summary(it) }
                    Screen.Settings -> SettingsScreen(store, importers)
                    is Screen.Summary -> SummaryScreen(store, s.draft) {
                        screen = if (s.draft.fromActive) Screen.Main else Screen.History
                    }
                }
            }
        }
        if (screen == Screen.Main) {
            BottomNav(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
        }
      }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().background(Orange).statusBarsPadding().height(56.dp)) {
        if (onBack != null) IconButton(onBack, Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
        }
        Text(title, Modifier.align(Alignment.Center), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.align(Alignment.CenterEnd), content = actions)
    }
}

/** Floating, translucent bar with exactly two tabs. */
@Composable
fun BottomNav(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(32.dp)
    val items = listOf<Pair<String, ImageVector>>("Fasting" to TimerIcon, "Steps" to FootprintIcon)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 48.dp, vertical = 14.dp)
            .clip(shape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), shape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp))
                    .background(if (sel) Orange.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val c = if (sel) Orange else MaterialTheme.colorScheme.onSurfaceVariant
                Icon(icon, label, tint = c, modifier = Modifier.size(24.dp))
                Text(label, color = c, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
