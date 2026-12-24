package com.example.stepcounter

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Singleton holding settings, fasts and today's steps (Compose-observable, persisted in SharedPreferences). */
class Store private constructor(ctx: Context) {
    private val app = ctx.applicationContext
    private val p = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val steps = StepRepository(app, this)

    var theme by mutableIntStateOf(p.getInt("theme", 1)); private set          // 0 light, 1 dark, 2 system
    var goal by mutableIntStateOf(p.getInt("goal", 10_000)); private set
    var persist by mutableStateOf(p.getBoolean("persist", true)); private set
    var notifGoal by mutableStateOf(p.getBoolean("notifGoal", true)); private set
    var notifFast by mutableStateOf(p.getBoolean("notifFast", true)); private set
    var notifyBefore by mutableIntStateOf(p.getInt("before", 0)); private set
    var stepsOn by mutableStateOf(p.getBoolean("stepsOn", true)); private set
    var planId by mutableStateOf(p.getString("plan", "16") ?: "16"); private set
    var customMin by mutableIntStateOf(p.getInt("customMin", 16 * 60)); private set
    var active by mutableStateOf(loadActive()); private set
    var fasts by mutableStateOf(loadFasts()); private set
    var todaySteps by mutableIntStateOf(steps.today())

    val planMin: Int
        get() = if (planId == "custom") customMin else (PLANS.firstOrNull { it.id == planId } ?: PLANS[1]).hours * 60
    val planName: String
        get() = if (planId == "custom") "Custom Fast" else (PLANS.firstOrNull { it.id == planId } ?: PLANS[1]).title

    private fun sync() {
        Alarms.schedule(app)
        Notifier.refresh(app)
    }

    fun applyTheme(v: Int) { theme = v; p.edit().putInt("theme", v).apply() }
    fun applyGoal(v: Int) { goal = v; p.edit().putInt("goal", v).apply() }
    fun applyNotifGoal(v: Boolean) { notifGoal = v; p.edit().putBoolean("notifGoal", v).apply() }
    fun applyNotifFast(v: Boolean) { notifFast = v; p.edit().putBoolean("notifFast", v).apply(); sync() }
    fun setBefore(v: Int) { notifyBefore = v; p.edit().putInt("before", v).apply(); sync() }
    fun applyPersist(v: Boolean) { persist = v; p.edit().putBoolean("persist", v).apply(); Notifier.syncService(app) }
    fun applyStepsOn(v: Boolean) { stepsOn = v; p.edit().putBoolean("stepsOn", v).apply(); Notifier.syncService(app); Notifier.refresh(app) }

    fun selectPlan(id: String, customMinutes: Int = customMin) {
        planId = id; customMin = customMinutes
        p.edit().putString("plan", id).putInt("customMin", customMinutes).apply()
        active = active?.copy(goalMin = planMin, plan = planName)?.also { saveActive(it) }
        sync()
    }

    fun startFast(start: Long) {
        val a = ActiveFast(start, planMin, planName)
        active = a; saveActive(a); sync()
    }

    fun updateActiveStart(start: Long) {
        active = active?.copy(start = start)?.also { saveActive(it) }; sync()
    }

    fun clearActive() { active = null; saveActive(null); sync() }

    fun saveFast(f: Fast, replaceStart: Long?) {
        replaceFasts(fasts.filter { it.start != replaceStart && it.start != f.start } + f)
    }

    fun deleteFast(start: Long) { replaceFasts(fasts.filter { it.start != start }) }

    fun importFasts(list: List<Fast>): Int {
        val known = fasts.map { it.start }.toSet()
        val fresh = list.filter { it.start !in known }
        replaceFasts(fasts + fresh)
        return fresh.size
    }

    /** Retention: keep 180 days of fasting history. */
    fun pruneFasts() { replaceFasts(fasts) }

    private fun replaceFasts(list: List<Fast>) {
        val cutoff = System.currentTimeMillis() - 180L * 86_400_000L
        fasts = list.filter { it.end >= cutoff }.distinctBy { it.start }.sortedByDescending { it.start }
        val arr = JSONArray()
        fasts.forEach {
            arr.put(JSONObject().put("s", it.start).put("e", it.end).put("g", it.goalMin).put("p", it.plan))
        }
        p.edit().putString("fasts", arr.toString()).apply()
        sync()
    }

    private fun loadFasts(): List<Fast> = try {
        val arr = JSONArray(p.getString("fasts", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Fast(o.getLong("s"), o.getLong("e"), o.getInt("g"), o.getString("p"))
        }
    } catch (e: Exception) { emptyList() }

    private fun loadActive(): ActiveFast? =
        if (p.contains("a_start"))
            ActiveFast(p.getLong("a_start", 0), p.getInt("a_goal", 960), p.getString("a_plan", "Custom Fast") ?: "")
        else null

    private fun saveActive(a: ActiveFast?) {
        val e = p.edit()
        if (a == null) e.remove("a_start").remove("a_goal").remove("a_plan")
        else e.putLong("a_start", a.start).putInt("a_goal", a.goalMin).putString("a_plan", a.plan)
        e.apply()
    }

    companion object {
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) {
            inst ?: Store(ctx.applicationContext).also { inst = it }
        }
    }
}
