package com.klventures.klcooking

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class KTimer(
    val id: String,
    val label: String,
    val totalMs: Long,
    val endAt: Long,          // wall clock, valid while running
    val remainingMs: Long,    // valid while paused/finished
    val running: Boolean,
    val finished: Boolean,
) {
    fun remaining(now: Long): Long = if (running) (endAt - now).coerceAtLeast(0) else remainingMs
}

/**
 * Cooking timers. Several can run at once. Each one also sets a system alarm so you get a
 * notification and sound even if the screen is off or the app is in the background.
 */
object Timers {
    const val CHANNEL = "kl_timers2"
    const val ACTION_STOP = "com.klventures.klcooking.TIMER_STOP"
    /** true while the app is on screen; then the app itself rings, otherwise the alarm notification does */
    @Volatile var appVisible = false
    val list = MutableStateFlow<List<KTimer>>(emptyList())

    private var ringtone: Ringtone? = null
    private var ticker: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun get(id: String) = list.value.find { it.id == id }

    /**
     * Bring back the saved timers when the app process starts (after an update, or if the phone closed the app).
     * Alarms are set again; timers that ran out while the app was gone ring now.
     */
    fun restore(app: Context) {
        val now = System.currentTimeMillis()
        val saved = SessionStore.loadTimers(app).filter { !(it.finished && now - it.endAt > 60 * 60 * 1000L) }
        if (saved.isEmpty()) return
        var expired = false
        val out = saved.map {
            when {
                it.running && it.endAt <= now -> {
                    expired = true
                    it.copy(running = false, finished = true, remainingMs = 0)
                }
                else -> it
            }
        }
        list.value = out
        out.filter { it.running }.forEach { t -> safely { schedule(app, t) } }
        out.filter { it.finished && saved.find { s -> s.id == it.id }?.running == true }
            .forEach { t -> safely { postDone(app, t.id, t.label) } }
        if (out.any { it.running }) ensureTicker(app)
        if (expired && appVisible) ring(app)
    }

    fun postDone(ctx: Context, id: String, label: String) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) {
            if (!appVisible) ring(ctx.applicationContext)
            return
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getBroadcast(
            ctx, id.hashCode() + 1,
            Intent(ctx, TimerReceiver::class.java).setAction(ACTION_STOP).putExtra("id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Timer done")
            .setContentText(label.ifBlank { "Your timer has finished" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setSilent(appVisible) // the open app already rings itself
            .setTimeoutAfter(120_000)
            .setContentIntent(open)
            .setDeleteIntent(stop)
            .addAction(0, "Stop", stop)
            .build()
        // keep sounding until the user stops it (or 2 minutes pass)
        n.flags = n.flags or android.app.Notification.FLAG_INSISTENT
        nm.notify(id.hashCode(), n)
    }

    private fun update(id: String, f: (KTimer) -> KTimer?) {
        list.value = list.value.mapNotNull { if (it.id == id) f(it) else it }
    }

    fun start(ctx: Context, id: String, label: String, seconds: Int) {
        val now = System.currentTimeMillis()
        val ms = seconds * 1000L
        val t = KTimer(id, label, ms, now + ms, ms, running = true, finished = false)
        list.value = list.value.filter { it.id != id } + t
        safely { schedule(ctx, t) }
        ensureTicker(ctx.applicationContext)
    }

    /** Alarm, notification and sound calls can be refused by the phone. The on-screen timer must keep working anyway. */
    private inline fun safely(block: () -> Unit) {
        try { block() } catch (e: Exception) { CrashLog.note("timer: " + e) }
    }

    fun pause(ctx: Context, id: String) {
        val now = System.currentTimeMillis()
        update(id) { if (it.running) it.copy(running = false, remainingMs = it.remaining(now)) else it }
        safely { cancelAlarm(ctx, id) }
    }

    fun resume(ctx: Context, id: String) {
        val t = get(id) ?: return
        if (t.running || t.finished) return
        val now = System.currentTimeMillis()
        val r = t.copy(running = true, endAt = now + t.remainingMs)
        update(id) { r }
        safely { schedule(ctx, r) }
        ensureTicker(ctx.applicationContext)
    }

    /** Remove the timer entirely (also silences it). */
    fun dismiss(ctx: Context, id: String) {
        safely { cancelAlarm(ctx, id) }
        safely { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(id.hashCode()) }
        list.value = list.value.filter { it.id != id }
        if (list.value.none { it.finished }) stopRinging()
    }

    private fun pending(ctx: Context, id: String, label: String): PendingIntent {
        val i = Intent(ctx, TimerReceiver::class.java).putExtra("id", id).putExtra("label", label)
        return PendingIntent.getBroadcast(
            ctx, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun schedule(ctx: Context, t: KTimer) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        // setAlarmClock fires on time even in Doze and needs no special permission.
        am.setAlarmClock(AlarmManager.AlarmClockInfo(t.endAt, show), pending(ctx, t.id, t.label))
    }

    private fun cancelAlarm(ctx: Context, id: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx, id, ""))
    }

    private fun ensureTicker(app: Context) {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (list.value.any { it.running }) {
                val now = System.currentTimeMillis()
                var rang = false
                list.value = list.value.map {
                    if (it.running && it.endAt <= now) {
                        rang = true
                        it.copy(running = false, finished = true, remainingMs = 0)
                    } else it
                }
                if (rang && appVisible) ring(app)
                delay(250)
            }
        }
    }

    private fun ring(ctx: Context) {
        try {
            if (ringtone == null) {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ringtone = RingtoneManager.getRingtone(ctx, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    if (Build.VERSION.SDK_INT >= 28) isLooping = true
                }
            }
            ringtone?.play()
            val vib = if (Build.VERSION.SDK_INT >= 31)
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500, 300, 500), -1))
        } catch (_: Exception) { /* sound is best effort */ }
        // auto-silence after a minute so it never rings forever
        scope.launch { delay(60_000); stopRinging() }
    }

    /** Called by the alarm when it fires, so the on-screen list agrees even if the app was in the background. */
    fun markFinished(id: String) {
        list.value = list.value.map {
            if (it.id == id && !it.finished) it.copy(running = false, finished = true, remainingMs = 0) else it
        }
    }

    /** Used when notifications are blocked: still make noise. */
    fun ringNow(ctx: Context) = ring(ctx.applicationContext)

    fun stopRinging() {
        try { ringtone?.stop() } catch (_: Exception) {}
        ringtone = null
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try { nm.deleteNotificationChannel("kl_timers") } catch (_: Exception) {}
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "Cooking timers", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rings when a cooking timer finishes"
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
        }
        nm.createNotificationChannel(ch)
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (intent.action == Timers.ACTION_STOP) {
            nm.cancel(id.hashCode())
            Timers.dismiss(ctx, id)
            return
        }
        val label = intent.getStringExtra("label").orEmpty()
        Timers.markFinished(id)
        Timers.postDone(ctx, id, label)
    }
}
