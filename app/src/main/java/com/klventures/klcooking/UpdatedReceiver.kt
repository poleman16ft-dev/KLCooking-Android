package com.klventures.klcooking

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Runs right after the app has updated itself. Tries to reopen the app where you were; phones often block an app
 * from opening itself in the background, so it also leaves a notification you can tap to jump straight back.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!SessionStore.wasUpdating(ctx)) return
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try { ctx.startActivity(open) } catch (_: Exception) { /* blocked while in the background */ }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("kl_updated") == null) {
            nm.createNotificationChannel(NotificationChannel("kl_updated", "App updates", NotificationManager.IMPORTANCE_HIGH))
        }
        val tap = PendingIntent.getActivity(ctx, 7, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(7001, NotificationCompat.Builder(ctx, "kl_updated")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("KL Cooking updated")
            .setContentText("Tap to go back to where you were. Your timers are still running.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60 * 1000L)
            .setContentIntent(tap)
            .build())
    }
}
