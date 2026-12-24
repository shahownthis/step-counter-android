package com.example.stepcounter

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notifier {
    const val ID = 1
    private const val CH_PERSIST = "persistent"
    private const val CH_ALERTS = "alerts"

    fun hasAR(ctx: Context) =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    private fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_PERSIST, "Steps & fasting (persistent)", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) })
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERTS, "Goals & reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /**
     * The fasting timer uses the system chronometer so Android draws the ticking clock itself:
     * no app wake-ups, no polling loop. Text is only rewritten when steps change.
     */
    fun build(ctx: Context): android.app.Notification {
        channels(ctx)
        val s = Store.get(ctx)
        val a = s.active
        val stepsText = if (s.stepsOn) "%,d steps today".format(s.todaySteps) else "Step tracking off"
        val b = NotificationCompat.Builder(ctx, CH_PERSIST)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentText(stepsText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(ctx))
            .setDeleteIntent(PendingIntent.getBroadcast(
                ctx, 9, Intent(ctx, DismissReceiver::class.java).setAction("DISMISSED"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        if (a != null) {
            val target = a.start + a.goalMin * 60_000L
            b.setContentTitle("Fasting · ${a.plan}")
            if (System.currentTimeMillis() < target) {
                b.setWhen(target).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                    .setSubText("Time remaining")
            } else {
                b.setWhen(a.start).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(false)
                    .setSubText("Goal reached · elapsed")
            }
        } else {
            b.setContentTitle("FastStep").setShowWhen(false)
        }
        return b.build()
    }

    fun refresh(ctx: Context) {
        if (!Store.get(ctx).persist) return
        try { NotificationManagerCompat.from(ctx).notify(ID, build(ctx)) } catch (_: SecurityException) {}
    }

    fun syncService(ctx: Context) {
        val s = Store.get(ctx)
        val i = Intent(ctx, StepService::class.java)
        if (s.persist) {
            // Android 14 health foreground services require the activity-recognition permission.
            if (Build.VERSION.SDK_INT >= 34 && !hasAR(ctx)) { refresh(ctx); return }
            try { ContextCompat.startForegroundService(ctx, i) } catch (_: Exception) { refresh(ctx) }
        } else {
            ctx.stopService(i)
            NotificationManagerCompat.from(ctx).cancel(ID)
        }
    }

    private fun alert(ctx: Context, id: Int, title: String, text: String) {
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setContentIntent(openApp(ctx)).build()
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }

    fun stepGoal(ctx: Context, steps: Int) = alert(ctx, 2, "Step goal reached 🎉", "%,d steps today. Nice work!".format(steps))
    fun fastGoal(ctx: Context) = alert(ctx, 3, "Fasting goal reached", "You've completed your fasting goal.")
    fun timeToFast(ctx: Context, before: Int) = alert(
        ctx, 4, "Time to fast",
        if (before == 0) "Your usual fasting time is now." else "Your usual fasting time starts in $before min."
    )
}

/** Foreground service that owns the persistent notification and batches step-sensor events. */
class StepService : Service() {
    private lateinit var sm: SensorManager
    private var listener: SensorEventListener? = null

    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            listener?.let { sm.flush(it) }
            Notifier.refresh(c)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sm = getSystemService(SENSOR_SERVICE) as SensorManager
        ContextCompat.registerReceiver(
            this, screenOn, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = Store.get(this)
        if (!store.persist) { stopSelf(); return START_NOT_STICKY }
        val n = Notifier.build(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(Notifier.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
            else startForeground(Notifier.ID, n)
        } catch (e: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        register(store)
        return START_STICKY
    }

    private fun register(store: Store) {
        listener?.let { sm.unregisterListener(it) }
        listener = null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (store.stepsOn && sensor != null && Notifier.hasAR(this)) {
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    store.steps.onSensor(e.values[0].toLong())
                    Notifier.refresh(applicationContext)
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            // 60 s report latency: the hardware FIFO batches steps so the CPU is not woken per step.
            sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL, 60_000_000)
            listener = l
        }
    }

    override fun onDestroy() {
        listener?.let { sm.unregisterListener(it) }
        runCatching { unregisterReceiver(screenOn) }
        super.onDestroy()
    }
}

object Alarms {
    private fun pi(ctx: Context, code: Int, action: String) = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val s = Store.get(ctx)
        val now = System.currentTimeMillis()
        am.cancel(pi(ctx, 1, "GOAL"))
        am.cancel(pi(ctx, 2, "TOFAST"))
        s.active?.let {
            val t = it.start + it.goalMin * 60_000L
            if (t > now) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(ctx, 1, "GOAL"))
        }
        val last = s.fasts.firstOrNull()
        if (s.active == null && s.notifFast && last != null) {
            val before = s.notifyBefore * 60_000L
            var t = last.start + 86_400_000L
            while (t - before <= now) t += 86_400_000L
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t - before, pi(ctx, 2, "TOFAST"))
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val s = Store.get(ctx)
        when (intent.action) {
            "GOAL" -> {
                if (s.active != null && s.notifGoal) Notifier.fastGoal(ctx)
                Notifier.refresh(ctx)   // switches chronometer from countdown to elapsed
            }
            "TOFAST" -> {
                if (s.active == null && s.notifFast) Notifier.timeToFast(ctx, s.notifyBefore)
                Alarms.schedule(ctx)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Alarms.schedule(ctx)
        Notifier.syncService(ctx)
        MidnightWorker.schedule(ctx)
    }
}

/** Re-posts the persistent notification if the user swipes it away (only while the setting is enabled). */
class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Store.get(ctx).persist) Notifier.refresh(ctx)
    }
}
