package com.example.stepcounter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HistoryScreen(store: Store, onEdit: (Draft) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("Statistics", "Fasts", "Calendar")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth()) {
            titles.forEachIndexed { i, t ->
                Column(
                    Modifier.weight(1f).clickable { tab = i }.padding(top = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(t, fontWeight = FontWeight.SemiBold,
                        color = if (tab == i) Orange else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (tab == i) Orange else Color.Transparent))
                }
            }
        }
        when (tab) {
            0 -> StatsTab(store)
            1 -> FastsTab(store, onEdit)
            else -> CalendarTab(store)
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StatsTab(store: Store) {
    val f = store.fasts
    val reached = f.filter { it.reached }
    val days = reached.map { dateOf(it.end) }.toSortedSet()
    var longestStreak = 0
    var run = 0
    var prev: LocalDate? = null
    for (d in days) {
        run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
        longestStreak = maxOf(longestStreak, run); prev = d
    }
    val today = LocalDate.now()
    var cur = 0
    var d: LocalDate? = if (today in days) today else if (today.minusDays(1) in days) today.minusDays(1) else null
    while (d != null && d in days) { cur++; d = d.minusDays(1) }

    val hist = store.steps.history(30)
    val avg7 = hist.take(7).sumOf { it.second } / 7
    val total30 = hist.sumOf { it.second }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp)) {
                Text("Fasting", Modifier.padding(start = 8.dp, top = 4.dp), fontWeight = FontWeight.SemiBold, color = Orange)
                Row { StatCell("${f.size}", "Total fasts", Modifier.weight(1f))
                    StatCell("${reached.size}", "Fasts goal reached", Modifier.weight(1f))
                    StatCell(if (f.isEmpty()) "—" else fmtDur(f.maxOf { it.durationMin }), "Longest fast", Modifier.weight(1f)) }
                Row { StatCell(if (f.isEmpty()) "—" else fmtDur(f.sumOf { it.durationMin } / f.size), "Average fast", Modifier.weight(1f))
                    StatCell("$longestStreak", "Longest streak", Modifier.weight(1f))
                    StatCell("$cur", "Current streak", Modifier.weight(1f)) }
            }
        }
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp)) {
                Text("Steps", Modifier.padding(start = 8.dp, top = 4.dp), fontWeight = FontWeight.SemiBold, color = Orange)
                Row { StatCell("%,d".format(store.todaySteps), "Today's steps", Modifier.weight(1f))
                    StatCell("%,d".format(avg7), "7-day avg", Modifier.weight(1f))
                    StatCell("%,d".format(total30), "30-day total", Modifier.weight(1f)) }
            }
        }
        Text("Fasting history is kept for 6 months, step history for 1 month.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FastsTab(store: Store, onEdit: (Draft) -> Unit) {
    if (store.fasts.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No fasts yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val groups = store.fasts.groupBy { YearMonth.from(dateOf(it.end)) }.toSortedMap(compareByDescending { it })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 24.dp)) {
        groups.forEach { (ym, list) ->
            Text(ym.format(DateTimeFormatter.ofPattern("MMMM yyyy")), fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 10.dp))
            list.forEach { f ->
                Card(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable {
                        onEdit(Draft(f.start, f.start, f.end, f.goalMin, f.plan, false))
                    },
                    shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = CUSTOM_COLOR)
                ) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.plan, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(fmtDur(f.durationMin) + if (f.reached) " · goal reached" else "",
                                color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                        }
                        Text(dateOf(f.end).format(DateTimeFormatter.ofPattern("d MMM")), color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarTab(store: Store) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    val today = LocalDate.now()
    val fastDays = store.fasts.flatMap { listOf(dateOf(it.start), dateOf(it.end)) }.toSet()
    val offset = month.atDay(1).dayOfWeek.value - 1

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("<", fontSize = 22.sp, color = Orange) }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f), textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            TextButton(onClick = { month = month.plusMonths(1) }) { Text(">", fontSize = 22.sp, color = Orange) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        val cells = offset + month.lengthOfMonth()
        for (row in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                for (col in 0..6) {
                    val dayNum = row * 7 + col - offset + 1
                    Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                        if (dayNum in 1..month.lengthOfMonth()) {
                            val d = month.atDay(dayNum)
                            val has = d in fastDays
                            val shape = if (has) RoundedCornerShape(10.dp) else CircleShape
                            Box(
                                Modifier.size(40.dp).clip(shape)
                                    .background(if (has) DarkRed else Color.Transparent)
                                    .then(when {
                                        d == selected -> Modifier.border(2.dp, Orange, shape)
                                        d == today -> Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                                        else -> Modifier
                                    })
                                    .clickable { selected = d },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$dayNum", fontSize = 14.sp,
                                    color = if (has) Color.White else MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp)) {
                Text(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                val day = store.fasts.filter { dateOf(it.start) == selected || dateOf(it.end) == selected }
                if (day.isEmpty()) Text("No fasts", color = MaterialTheme.colorScheme.onSurfaceVariant)
                day.forEach { Text("${it.plan} · ${fmtDur(it.durationMin)}", color = CUSTOM_COLOR, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(6.dp))
                val s = store.steps.stepsOn(selected)
                Text(if (s == null) "Steps: no data" else "Steps: %,d".format(s),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
