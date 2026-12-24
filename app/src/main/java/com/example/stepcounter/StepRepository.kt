package com.example.stepcounter

import android.content.Context
import java.time.LocalDate

/**
 * Persists step data in SharedPreferences.
 *
 * TYPE_STEP_COUNTER reports cumulative steps since last reboot. Today's total is:
 *     carried + max(0, raw - baseline)
 * - baseline: sensor value at the start of the day (captured at the first reading after midnight).
 * - carried:  steps banked before a reboot reset the sensor (raw < lastRaw), so the day's
 *             count never goes negative or back to zero mid-day.
 */
class StepRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("steps", Context.MODE_PRIVATE)

    private val goalKey = "goal"

    fun storedDate(): LocalDate? = prefs.getString("date", null)?.let { LocalDate.parse(it) }

    @Synchronized
    fun onSensor(raw: Long, date: LocalDate = LocalDate.now()): Int {
        if (storedDate() != date) {
            // New day: previous day's total was already saved on every update.
            prefs.edit()
                .putString("date", date.toString())
                .putLong("carried", 0).putLong("baseline", -1).apply()
        }
        var baseline = prefs.getLong("baseline", -1)
        var carried = prefs.getLong("carried", 0)
        val lastRaw = prefs.getLong("lastRaw", -1)

        if (baseline < 0) {
            baseline = raw
        } else if (lastRaw in 0..Long.MAX_VALUE && raw < lastRaw) {
            // Reboot: sensor restarted from ~0. Bank what we had, count from 0 again.
            carried += maxOf(0, lastRaw - baseline)
            baseline = 0
        }
        val total = (carried + maxOf(0, raw - baseline)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        prefs.edit()
            .putLong("baseline", baseline).putLong("carried", carried)
            .putLong("lastRaw", raw)
            .putInt("d_$date", total).apply()
        return total
    }

    /** Called by the midnight worker with a fresh sensor reading (may be null). */
    @Synchronized
    fun midnightRollover(raw: Long?) {
        val today = LocalDate.now()
        val old = storedDate()
        if (raw != null) {
            // Credit steps up to now to the old day, then start today's baseline.
            if (old != null && old != today) onSensor(raw, old)
            onSensor(raw, today)
        } else if (old != today) {
            prefs.edit().putString("date", today.toString())
                .putLong("carried", 0).putLong("baseline", -1).apply()
        }
    }

    fun today(): Int = prefs.getInt("d_${LocalDate.now()}", 0).takeIf { storedDate() == LocalDate.now() } ?: 0

    /** Last 30 days, newest first (days with no data show 0). */
    fun history(days: Int = 30): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (0 until days).map { now.minusDays(it.toLong()).let { d -> d to prefs.getInt("d_$d", 0) } }
    }

    fun csv(): String = buildString {
        append("date,steps\n")
        history().forEach { (d, s) -> append("$d,$s\n") }
    }
}
