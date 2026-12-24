package com.example.stepcounter

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object Csv {
    private val dateFormats = listOf(
        "yyyy-MM-dd", "yyyy/MM/dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd-MM-yyyy",
        "dd.MM.yyyy", "d MMM yyyy", "yyyyMMdd"
    ).map { DateTimeFormatter.ofPattern(it) }

    fun parseDate(raw: String): LocalDate? {
        val t = raw.trim().trim('"')
        for (c in listOf(t, t.substringBefore('T'), t.substringBefore(' '))) {
            for (f in dateFormats) runCatching { return LocalDate.parse(c, f) }
        }
        return null
    }

    fun parseDateTime(raw: String): Long? {
        val t = raw.trim().trim('"')
        if (t.isEmpty()) return null
        if (t.length in 12..14 && t.all { it.isDigit() }) return t.toLong()
        runCatching { return Instant.parse(t).toEpochMilli() }
        runCatching {
            return LocalDateTime.parse(t.replace(' ', 'T')).atZone(zone()).toInstant().toEpochMilli()
        }
        for (pat in listOf("dd/MM/yyyy HH:mm", "MM/dd/yyyy HH:mm", "dd/MM/yyyy H:mm")) {
            runCatching {
                return LocalDateTime.parse(t, DateTimeFormatter.ofPattern(pat))
                    .atZone(zone()).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun split(line: String) = line.split(',', ';', '\t').map { it.trim().trim('"') }

    fun export(store: Store): String = buildString {
        append("# steps\ndate,steps\n")
        store.steps.allDays().forEach { (d, s) -> append("$d,$s\n") }
        append("# fasts\nstart,end,plan,goal_minutes\n")
        store.fasts.forEach {
            val s = LocalDateTime.ofInstant(Instant.ofEpochMilli(it.start), zone())
            val e = LocalDateTime.ofInstant(Instant.ofEpochMilli(it.end), zone())
            append("$s,$e,${it.plan},${it.goalMin}\n")
        }
    }

    /** Returns (days imported, days skipped). */
    fun importSteps(store: Store, text: String): Pair<Int, Int> {
        val lines = text.removePrefix("\uFEFF").lines()
        val markers = lines.any { it.trim().lowercase().let { l -> l.startsWith("# steps") || l.startsWith("# fasts") } }
        var section = ""
        var ok = 0
        var skipped = 0
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) { section = line.removePrefix("#").trim().lowercase(); continue }
            if (markers && section != "steps") continue
            val tok = split(line)
            val d = parseDate(tok[0]) ?: continue
            val n = tok.drop(1).firstNotNullOfOrNull { it.replace(" ", "").toDoubleOrNull()?.toLong() } ?: continue
            if (store.steps.mergeSteps(d, n.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())) ok++ else skipped++
        }
        return ok to skipped
    }

    fun importFasts(store: Store, text: String): Int {
        val lines = text.removePrefix("\uFEFF").lines()
        val markers = lines.any { it.trim().lowercase().let { l -> l.startsWith("# steps") || l.startsWith("# fasts") } }
        var section = ""
        val out = mutableListOf<Fast>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) { section = line.removePrefix("#").trim().lowercase(); continue }
            if (markers && section != "fasts") continue
            val tok = split(line)
            val dts = tok.mapNotNull { parseDateTime(it) }
            if (dts.size >= 2 && dts[1] > dts[0]) {
                val goal = tok.drop(2).firstNotNullOfOrNull { it.toIntOrNull()?.takeIf { g -> g in 30..4320 } } ?: 960
                val plan = tok.getOrNull(2)?.takeIf { it.isNotBlank() && it.toDoubleOrNull() == null } ?: "Custom Fast"
                out += Fast(dts[0], dts[1], goal, plan)
            } else {
                val d = parseDate(tok[0]) ?: continue
                val h = tok.getOrNull(1)?.toDoubleOrNull()?.takeIf { it in 0.5..72.0 } ?: continue
                val s = d.atStartOfDay(zone()).toInstant().toEpochMilli()
                out += Fast(s, s + (h * 3_600_000).toLong(), (h * 60).toInt(), "Custom Fast")
            }
        }
        return store.importFasts(out)
    }

    fun share(ctx: Context, csv: String) {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "faststep_export.csv").apply { writeText(csv) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Export FastStep data").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
