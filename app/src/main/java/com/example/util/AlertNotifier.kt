package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.DetectionHistoryEntity
import java.util.Locale

object AlertNotifier {
    private const val CHANNEL_ID = "isabelle_pulse_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alertes Scanner Crypto",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications de détections techniques (pré-impulsion, setup, breakout)."
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyDetections(context: Context, detections: List<DetectionHistoryEntity>) {
        if (detections.isEmpty() || !hasNotificationPermission(context)) return
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        detections.take(3).forEachIndexed { idx, det ->
            val title = "${det.baseAsset} • ${det.phase} (${String.format(Locale.US, "%.0f", det.scoreTotal)}/100)"
            val body = "Règle : ${det.matchedRuleName} • ${det.reasonsSummary}"
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(1000 + idx + (det.baseAsset.hashCode() and 0xFF), notif)
            } catch (_: SecurityException) {
                // Permission revoked mid-flight
            }
        }
    }
}
