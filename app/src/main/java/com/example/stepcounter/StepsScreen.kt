package com.example.stepcounter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Composable
fun StepsScreen(store: Store, hasPerm: Boolean, requestPerm: () -> Unit, importSteps: () -> Unit) {
    val dark = LocalDark.current
    val track = if (dark) Color(0xFF2E2825) else Color(0xFFE8DDD5)
    val steps = store.todaySteps
    val goal = store.goal.coerceAtLeast(1)
    val frac = (steps / goal.toFloat()).coerceIn(0f, 1f)
    val pct = (steps * 100L / goal).toInt()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .padding(top = 16.dp)
            .padding(bottom = 112.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Steps", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (store.stepsOn) "ON" else "OFF", color = muted, fontSize = 12.sp)
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = store.stepsOn,
                onCheckedChange = { store.applyStepsOn(it); if (it && !hasPerm) requestPerm() },
                colors = SwitchDefaults.colors(checkedTrackColor = Orange, checkedThumbColor = Color.White)
            )
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 12.dp.toPx()
                val s = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w))
                if (frac > 0f) drawArc(Orange, -90f, 360f * frac, false, Offset(w / 2, w / 2), s,
                    style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%,d".format(steps), fontSize = 54.sp, fontWeight = FontWeight.ExtraBold)
                Text("of %,d steps".format(goal), fontSize = 14.sp, color = muted)
                Spacer(Modifier.height(8.dp))
                Text("$pct%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Orange,
                    modifier = Modifier.clip(CircleShape).background(Orange.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 3.dp))
            }
        }
        if (!store.stepsOn) Text("Step tracking is paused", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        else if (!hasPerm) TextButton(onClick = requestPerm) { Text("Allow activity recognition", color = Orange) }

        Spacer(Modifier.height(28.dp))
        WeekStrip(store, track)
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("%.2f km".format(steps * 0.00076), "Distance")
            Stat("%,d kcal".format((steps * 0.04).toInt()), "Burned")
        }
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = importSteps) { Text("Import Steps CSV", color = muted, fontSize = 13.sp) }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeekStrip(store: Store, track: Color) {
    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val initials = listOf("M", "T", "W", "T", "F", "S", "S")
    val maxH = 90.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        for (i in 0..6) {
            val d = monday.plusDays(i.toLong())
            val n = if (d > today) 0 else store.steps.stepsOn(d) ?: 0
            val color = when {
                d == today -> Orange
                n >= store.goal -> Teal
                else -> track
            }
            val h = maxOf(10.dp, maxH * (n / store.goal.toFloat()).coerceIn(0f, 1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(maxH), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.width(12.dp).height(h).clip(RoundedCornerShape(6.dp)).background(color))
                }
                Spacer(Modifier.height(6.dp))
                Text(initials[i], fontSize = 12.sp,
                    color = if (d == today) Orange else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
