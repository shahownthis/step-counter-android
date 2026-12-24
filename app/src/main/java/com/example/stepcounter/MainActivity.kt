package com.example.stepcounter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

private const val GOAL = 10_000

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MidnightWorker.schedule(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color(0xFF121212))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { StepScreen() }
            }
        }
    }
}

private fun hasPermission(ctx: Context) =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

@Composable
fun StepScreen() {
    val ctx = LocalContext.current
    val repo = remember { StepRepository(ctx) }
    var granted by remember { mutableStateOf(hasPermission(ctx)) }
    var today by remember { mutableIntStateOf(repo.today()) }
    var history by remember { mutableStateOf(repo.history()) }
    val sm = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember { sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    DisposableEffect(granted, sensor) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                today = repo.onSensor(e.values[0].toLong())
                history = repo.history()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (granted && sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            val progress = (today / GOAL.toFloat()).coerceIn(0f, 1f)
            val track = Color(0xFF2A2A2A)
            val accent = Color(0xFF4CAF50)
            Canvas(Modifier.fillMaxSize()) {
                val w = 18.dp.toPx()
                val inset = w / 2
                val s = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), s, style = Stroke(w))
                drawArc(accent, -90f, 360f * progress, false, Offset(inset, inset), s,
                    style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%,d".format(today), fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text("of %,d steps".format(GOAL), color = Color.Gray)
            }
        }
        when {
            sensor == null -> Text("No step counter sensor on this device.", color = MaterialTheme.colorScheme.error)
            !granted -> Button(onClick = { launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) {
                Text("Grant activity permission")
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { export(ctx, repo.csv()) }) { Text("Export history as CSV") }
        Spacer(Modifier.height(12.dp))
        Text("Last 30 days", Modifier.align(Alignment.Start), fontWeight = FontWeight.SemiBold)
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(history, key = { it.first.toString() }) { (date, steps) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(date.toString())
                    Text("%,d".format(steps), fontWeight = FontWeight.Medium)
                }
                HorizontalDivider(color = Color(0xFF222222))
            }
        }
    }
}

private fun export(ctx: Context, csv: String) {
    val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "step_history.csv").apply { writeText(csv) }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Export step history"))
}
