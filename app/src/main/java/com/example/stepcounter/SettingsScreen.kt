package com.example.stepcounter

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Importers(val steps: () -> Unit, val fasts: () -> Unit)

@Composable
fun rememberImporters(store: Store): Importers {
    val ctx = LocalContext.current
    fun read(uri: android.net.Uri) =
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
    val stepsL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { read(uri) }.getOrNull()
            if (text == null) Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
            else {
                val (ok, skipped) = Csv.importSteps(store, text)
                Toast.makeText(ctx, "Imported $ok day(s)" + if (skipped > 0) ", skipped $skipped (outside 30 days or today)" else "",
                    Toast.LENGTH_LONG).show()
            }
        }
    }
    val fastsL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { read(uri) }.getOrNull()
            if (text == null) Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
            else Toast.makeText(ctx, "Imported ${Csv.importFasts(store, text)} fast(s)", Toast.LENGTH_LONG).show()
        }
    }
    // "*/*" so .csv, .cvs and plain-text files are all selectable.
    return remember { Importers({ stepsL.launch(arrayOf("*/*")) }, { fastsL.launch(arrayOf("*/*")) }) }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)).padding(3.dp)
    ) {
        options.forEachIndexed { i, t ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (i == selected) Orange else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = if (i == selected) Color.White else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = Orange, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 16.sp)
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Orange, checkedThumbColor = Color.White))
    }
}

@Composable
fun SettingsScreen(store: Store, importers: Importers) {
    val ctx = LocalContext.current
    var goalText by remember { mutableStateOf(store.goal.toString()) }
    val befores = listOf(0, 15, 30, 60)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Section("Appearance") {
            Segmented(listOf("Light", "Dark", "System"), store.theme) { store.applyTheme(it) }
        }
        Section("Step Goal") {
            OutlinedTextField(
                value = goalText,
                onValueChange = { v ->
                    goalText = v.filter { it.isDigit() }.take(6)
                    goalText.toIntOrNull()?.takeIf { it >= 100 }?.let { store.applyGoal(it) }
                },
                label = { Text("Daily steps (min 100)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
        Section("Persistent Notification Bar") {
            SwitchRow("Show steps & fasting timer", store.persist) { store.applyPersist(it) }
            Text("Ongoing notification; the fasting clock is drawn by Android, so it uses no extra battery.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Section("Notifications") {
            SwitchRow("Goal reached", store.notifGoal) { store.applyNotifGoal(it) }
            SwitchRow("Time to fast", store.notifFast) { store.applyNotifFast(it) }
            Text("Notify me before", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Segmented(befores.map { "$it min" }, befores.indexOf(store.notifyBefore).coerceAtLeast(0)) { store.setBefore(befores[it]) }
        }
        Section("Data Migration & Backup") {
            OutlinedButton(onClick = importers.steps, Modifier.fillMaxWidth()) { Text("Import Steps CSV", color = Orange) }
            OutlinedButton(onClick = importers.fasts, Modifier.fillMaxWidth()) { Text("Import Fasts CSV", color = Orange) }
            Button(
                onClick = { Csv.share(ctx, Csv.export(store)) }, Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White)
            ) { Text("Export All Data as CSV") }
        }
        Text("FastStep · no ads, no accounts, all data stays on your device.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}
