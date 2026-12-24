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
 * Step history is kept for 30 days and older entries are pruned.
 */
class StepRepository(private val context: Context, private val store: Store) {
    private val prefs = context.applicationContext
        .getSharedPreferences("steps", Context.MODE_PRIVATE)

    fun storedDate(): LocalDate? = prefs.getString("date", null)?.let { LocalDate.parse(it) }

    @Synchronized
    fun onSensor(raw: Long, date: LocalDate = LocalDate.now()): Int {
        if (storedDate() != date) {
            prefs.edit()
                .putString("date", date.toString())
                .putLong("carried", 0).putLong("baseline", -1).apply()
        }
        var baseline = prefs.getLong("baseline", -1)
        var carried = prefs.getLong("carried", 0)
        val lastRaw = prefs.getLong("lastRaw", -1)

        if (baseline < 0) {
            baseline = raw
        } else if (lastRaw >= 0 && raw < lastRaw) {
            // Reboot: sensor restarted from ~0. Bank what we had, count from 0 again.
            carried += maxOf(0L, lastRaw - baseline)
            baseline = 0
        }
        val total = (carried + maxOf(0L, raw - baseline)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        prefs.edit()
            .putLong("baseline", baseline).putLong("carried", carried)
            .putLong("lastRaw", raw)
            .putInt("d_$date", total).apply()
        if (date == LocalDate.now()) {
            store.todaySteps = total
            if (total >= store.goal && store.notifGoal && !prefs.getBoolean("n_$date", false)) {
                prefs.edit().putBoolean("n_$date", true).apply()
                Notifier.stepGoal(context, total)
            }
        }
        return total
    }

    /** Called by the midnight worker with a fresh sensor reading (may be null). */
    @Synchronized
    fun midnightRollover(raw: Long?) {
        val today = LocalDate.now()
        val old = storedDate()
        if (raw != null) {
            if (old != null && old != today) onSensor(raw, old)
            onSensor(raw, today)
        } else if (old != today) {
            prefs.edit().putString("date", today.toString())
                .putLong("carried", 0).putLong("baseline", -1).apply()
        }
        store.todaySteps = today()
    }

    fun today(): Int =
        if (storedDate() == LocalDate.now()) prefs.getInt("d_${LocalDate.now()}", 0) else 0

    /** Steps for a given day, or null when nothing was recorded. */
    fun stepsOn(date: LocalDate): Int? = when {
        date == LocalDate.now() -> store.todaySteps
        prefs.contains("d_$date") -> prefs.getInt("d_$date", 0)
        else -> null
    }

    /** Last [days] days, newest first (days with no data show 0). */
    fun history(days: Int = 30): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (0 until days).map { i -> now.minusDays(i.toLong()).let { d -> d to (stepsOn(d) ?: 0) } }
    }

    fun allDays(): List<Pair<LocalDate, Int>> =
        prefs.all.keys.filter { it.startsWith("d_") }
            .mapNotNull { k -> runCatching { LocalDate.parse(k.removePrefix("d_")) }.getOrNull() }
            .sorted().map { it to (stepsOn(it) ?: 0) }

    /** Imports one day from a CSV; never touches today and never lowers existing data. */
    fun mergeSteps(date: LocalDate, steps: Int): Boolean {
        val today = LocalDate.now()
        if (date >= today || date < today.minusDays(29) || steps < 0) return false
        val k = "d_$date"
        if (steps > prefs.getInt(k, 0)) prefs.edit().putInt(k, steps).apply()
        return true
    }

    /** Retention: keep 30 days of step history. */
    fun prune() {
        val cutoff = LocalDate.now().minusDays(29)
        val e = prefs.edit()
        prefs.all.keys.forEach { k ->
            if (k.startsWith("d_") || k.startsWith("n_")) {
                val d = runCatching { LocalDate.parse(k.substring(2)) }.getOrNull()
                if (d != null && d < cutoff) e.remove(k)
            }
        }
        e.apply()
    }
}
