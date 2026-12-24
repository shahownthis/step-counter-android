package com.example.stepcounter

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class Fast(val start: Long, val end: Long, val goalMin: Int, val plan: String) {
    val durationMin: Int get() = ((end - start) / 60000).toInt()
    val reached: Boolean get() = durationMin >= goalMin
}

data class ActiveFast(val start: Long, val goalMin: Int, val plan: String)

/** Working copy shown on the "Your fast" screen. [orig] is the start of an existing saved fast being edited. */
data class Draft(
    val orig: Long?, val start: Long, val end: Long,
    val goalMin: Int, val plan: String, val fromActive: Boolean
)

data class Plan(val id: String, val title: String, val desc: String, val hours: Int, val color: Color)

val PLANS = listOf(
    Plan("14", "14:10 Intermittent", "A 14-hour fast with a 10-hour eating window.", 14, Color(0xFF3BA88E)),
    Plan("16", "16:8 Intermittent", "A 16-hour fast with an 8-hour eating window.", 16, Color(0xFF7CB358)),
    Plan("18", "18:6 Intermittent", "An 18-hour fast with a 6-hour eating window.", 18, Color(0xFFF4B41A)),
    Plan("20", "20:4 Intermittent", "A 20-hour fast with a 4-hour eating window.", 20, Color(0xFFF58A29)),
)
val CUSTOM_COLOR = Color(0xFFF04B4B)

fun zone(): ZoneId = ZoneId.systemDefault()
fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate()

fun fmtHMS(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

fun fmtElapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

fun fmtDur(min: Int): String =
    if (min >= 60) (if (min % 60 == 0) "${min / 60}h" else "${min / 60}h ${min % 60}m") else "${min}m"

fun fmtStamp(ms: Long): String {
    val d = Instant.ofEpochMilli(ms).atZone(zone())
    val today = LocalDate.now()
    val day = when (d.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> d.format(DateTimeFormatter.ofPattern("d MMM"))
    }
    return "$day, " + d.format(DateTimeFormatter.ofPattern("h:mm a")).lowercase()
}
