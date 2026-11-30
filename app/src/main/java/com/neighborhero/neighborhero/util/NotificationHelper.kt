package com.neighborhero.neighborhero.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.neighborhero.neighborhero.MainActivity
import com.neighborhero.neighborhero.R

object NotificationHelper {
    const val CHANNEL_SOS_EMERGENCY = "sos_emergency_channel"
    private const val NOTIFICATION_ID_BASE = 9000
    private const val TAG = "NotificationHelper"

    fun createNotificationChannels(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val name = "SOS Emergency Alerts"
                val descriptionText = "Urgent emergency notifications from nearby community members"
                val importance = NotificationManager.IMPORTANCE_HIGH
                val channel = NotificationChannel(CHANNEL_SOS_EMERGENCY, name, importance).apply {
                    description = descriptionText
                    enableLights(true)
                    lightColor = Color.RED
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
                    setBypassDnd(true)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    @Suppress("DEPRECATION")
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                        .build()
                    setSound(alarmSound, audioAttributes)
                }

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.createNotificationChannel(channel)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to create notification channels safely: ${t.message}")
        }
    }

    fun showSosEmergencyNotification(
        context: Context,
        emergencyId: String,
        title: String = "SOS Emergency Nearby!",
        body: String = "Someone nearby urgently needs assistance. Open NeighborHero to view the alert.",
        type: String = "SOS_EMERGENCY"
    ) {
        createNotificationChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_SOS_DETAIL
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_EMERGENCY_ID, emergencyId)
            putExtra("sos_id", emergencyId)
            putExtra("emergency_id", emergencyId)
            putExtra("type", type)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            emergencyId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_SOS_EMERGENCY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 500, 200, 500, 200, 500))
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        try {
            val manager = NotificationManagerCompat.from(context)
            val notifId = NOTIFICATION_ID_BASE + Math.abs(emergencyId.hashCode() % 1000)
            manager.notify(notifId, notification)
            Log.i(TAG, "Posted SOS heads-up notification for emergency: $emergencyId")
        } catch (e: SecurityException) {
            Log.e(TAG, "POST_NOTIFICATIONS permission not granted: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show SOS notification: ${e.message}")
        }
    }
}
