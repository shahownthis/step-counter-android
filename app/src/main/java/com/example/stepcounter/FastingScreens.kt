package com.example.stepcounter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerDialog(initial: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    val z = zone()
    val ldt = Instant.ofEpochMilli(initial).atZone(z)
    var step by remember { mutableIntStateOf(0) }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = ldt.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    val timeState = rememberTimePickerState(ldt.hour, ldt.minute, false)
    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = { step = 1 }) { Text("NEXT") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } }
        ) { DatePicker(state = dateState) }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = {
                    val d = Instant.ofEpochMilli(dateState.selectedDateMillis ?: initial)
                        .atZone(ZoneOffset.UTC).toLocalDate()
                    onConfirm(d.atTime(timeState.hour, timeState.minute).atZone(z).toInstant().toEpochMilli())
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
            text = { TimePicker(state = timeState) }
        )
    }
}

@Composable
fun EditableStamp(label: String, ms: Long, editable: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.then(if (editable) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(fmtStamp(ms), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = if (editable) Orange else MaterialTheme.colorScheme.onBackground)
            if (editable) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.Edit, null, tint = Orange, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun FastingScreen(store: Store, openPlans: () -> Unit, onEnd: (Draft) -> Unit) {
    val resumed = rememberResumed()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // UI-only 1 s ticker: runs solely while the app is on screen.
    LaunchedEffect(resumed) { while (resumed) { now = System.currentTimeMillis(); delay(1000) } }

    val a = store.active
    var pendingStart by remember { mutableStateOf<Long?>(null) }
    var picker by remember { mutableStateOf(false) }
    val goalMin = a?.goalMin ?: store.planMin
    val total = goalMin * 60_000L
    val start = a?.start ?: pendingStart ?: now
    val elapsed = if (a != null) (now - start).coerceAtLeast(0) else 0L
    val frac = (elapsed / total.toFloat()).coerceIn(0f, 1f)
    val pct = (frac * 100).toInt()
    val remaining = (total - elapsed).coerceAtLeast(0)
    val dark = LocalDark.current
    val track = if (dark) Color(0xFF3B3330) else Color(0xFFE8DDD5)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .padding(top = 20.dp)
            .padding(bottom = 112.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (a != null) "You're fasting" else "Ready to fast", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = openPlans, border = BorderStroke(1.5.dp, Orange), shape = CircleShape) {
            Text((a?.plan ?: store.planName).uppercase(), color = Orange, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Filled.Edit, null, tint = Orange, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 24.dp.toPx()
                val s = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w))
                if (frac > 0f) drawArc(Orange, -90f, 360f * frac, false, Offset(w / 2, w / 2), s,
                    style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Remaining (${100 - pct}%)", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(fmtHMS(remaining), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Elapsed time ($pct%)", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(fmtElapsed(elapsed), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EditableStamp("Started fasting", start, true, { picker = true }, Modifier.weight(1f))
            EditableStamp("Fast ending", start + total, false, {}, Modifier.weight(1f))
        }
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = {
                if (a == null) { store.startFast(pendingStart ?: System.currentTimeMillis()); pendingStart = null }
                else onEnd(Draft(null, a.start, System.currentTimeMillis(), a.goalMin, a.plan, true))
            },
            colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White),
            shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text(if (a == null) "START FAST" else "END FAST", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }
    if (picker) DateTimePickerDialog(start, { picker = false }) {
        picker = false
        if (a != null) store.updateActiveStart(it) else pendingStart = it
    }
}

@Composable
fun PlansScreen(store: Store, onDone: () -> Unit) {
    var hours by remember { mutableStateOf((store.customMin / 60.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else "%.1f".format(it) }) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PLANS.forEach { p ->
            val sel = store.planId == p.id
            Card(
                Modifier.fillMaxWidth().clickable { store.selectPlan(p.id); onDone() },
                shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = p.color),
                border = if (sel) BorderStroke(3.dp, Color.White) else null
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(p.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text(p.desc, fontSize = 14.sp, color = Color.White.copy(alpha = 0.92f))
                }
            }
        }
        Card(
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = CUSTOM_COLOR),
            border = if (store.planId == "custom") BorderStroke(3.dp, Color.White) else null
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("Custom Fast", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text("Enter any fasting duration in hours.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.92f))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hours, onValueChange = { hours = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                        label = { Text("Hours") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(0.6f),
                            focusedLabelColor = Color.White, unfocusedLabelColor = Color.White.copy(0.8f),
                            cursorColor = Color.White)
                    )
                    Spacer(Modifier.width(12.dp))
                    val h = hours.toDoubleOrNull()
                    Button(
                        onClick = { store.selectPlan("custom", (h!! * 60).toInt()); onDone() },
                        enabled = h != null && h in 0.5..72.0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = CUSTOM_COLOR)
                    ) { Text("SELECT", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun SummaryScreen(store: Store, draft: Draft, onClose: () -> Unit) {
    var start by remember { mutableLongStateOf(draft.start) }
    var end by remember { mutableLongStateOf(draft.end) }
    var pick by remember { mutableIntStateOf(0) }   // 1 = start, 2 = end
    val durMin = ((end - start) / 60000).toInt()
    val valid = durMin > 0
    val reached = durMin >= draft.goalMin
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Text(if (reached) "Goal reached!" else "You've tried", fontSize = 30.sp, fontWeight = FontWeight.Bold,
            color = if (reached) Orange else MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        Text(draft.plan, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (valid) fmtDur(durMin) else "—", fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text("fasted · goal ${fmtDur(draft.goalMin)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EditableStamp("Started fasting", start, true, { pick = 1 }, Modifier.weight(1f))
            EditableStamp("Fast ended", end, true, { pick = 2 }, Modifier.weight(1f))
        }
        if (!valid) Text("End must be after start", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(40.dp))
        OutlinedButton(
            onClick = {
                if (draft.fromActive) store.clearActive() else draft.orig?.let { store.deleteFast(it) }
                onClose()
            },
            border = BorderStroke(1.5.dp, Orange), shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("DELETE FAST", color = Orange, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                store.saveFast(Fast(start, end, draft.goalMin, draft.plan), draft.orig)
                if (draft.fromActive) store.clearActive()
                onClose()
            },
            enabled = valid,
            colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White),
            shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("SAVE FAST", fontWeight = FontWeight.Bold) }
    }
    if (pick != 0) DateTimePickerDialog(if (pick == 1) start else end, { pick = 0 }) {
        if (pick == 1) start = it else end = it
        pick = 0
    }
}
