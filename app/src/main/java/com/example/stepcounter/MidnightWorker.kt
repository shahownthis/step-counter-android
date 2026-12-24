package com.example.stepcounter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.work.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs shortly after midnight: grabs the sensor baseline for the new day, then reschedules itself. */
class MidnightWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        var raw: Long? = null
        val sm = applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor != null && Store.get(applicationContext).stepsOn) {
            val latch = CountDownLatch(1)
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { raw = e.values[0].toLong(); latch.countDown() }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            try {
                sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                latch.await(10, TimeUnit.SECONDS)
            } catch (_: SecurityException) { /* permission not granted */ }
            finally { sm.unregisterListener(l) }
        }
        val st = Store.get(applicationContext)
        st.steps.midnightRollover(raw)
        st.steps.prune()
        st.pruneFasts()
        Notifier.refresh(applicationContext)
        schedule(applicationContext, replace = true)
        return Result.success()
    }

    companion object {
        private const val NAME = "midnight_rollover"
        fun schedule(ctx: Context, replace: Boolean = false) {
            val now = ZonedDateTime.now()
            val next = LocalDate.now().plusDays(1).atTime(LocalTime.of(0, 0, 10)).atZone(ZoneId.systemDefault())
            val delay = java.time.Duration.between(now, next).toMillis().coerceAtLeast(1000)
            val req = OneTimeWorkRequestBuilder<MidnightWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                NAME, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req)
        }
    }
}
