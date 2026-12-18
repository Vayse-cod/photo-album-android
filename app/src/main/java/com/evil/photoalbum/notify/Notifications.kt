package com.evil.photoalbum.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.evil.photoalbum.MainActivity
import com.evil.photoalbum.R
import com.evil.photoalbum.data.MediaItem
import com.evil.photoalbum.service.MediaWatchService

object Notifications {
    const val CHANNEL_WATCH = "watch_channel"
    const val CHANNEL_NEW_PHOTOS = "new_photos_channel"
    const val ONGOING_NOTIFICATION_ID = 1001
    const val NEW_PHOTOS_NOTIFICATION_ID = 1002
    const val ACTION_STOP_WATCH = "com.evil.photoalbum.action.STOP_WATCH"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val watch = NotificationChannel(
            CHANNEL_WATCH,
            context.getString(R.string.channel_watch_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_watch_desc)
            setShowBadge(false)
        }
        val newPhotos = NotificationChannel(
            CHANNEL_NEW_PHOTOS,
            context.getString(R.string.channel_new_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_new_desc)
        }
        nm.createNotificationChannel(watch)
        nm.createNotificationChannel(newPhotos)
    }

    private fun openQueuePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_QUEUE, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildOngoingNotification(context: Context): Notification {
        val stopIntent = Intent(context, MediaWatchService::class.java).apply {
            action = ACTION_STOP_WATCH
        }
        val stopPending = PendingIntent.getService(
            context,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_WATCH)
            .setSmallIcon(R.drawable.ic_stat_photo)
            .setColor(0xFF00CCFF.toInt())
            .setContentTitle("ФотоАльбом следит за новыми фото")
            .setContentText("Новый снимок появится здесь с предложением разобрать его")
            .setContentIntent(openQueuePendingIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Остановить", stopPending)
            .build()
    }

    fun notifyNewPhotos(context: Context, items: List<MediaItem>) {
        if (items.isEmpty()) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val title = if (items.size == 1) {
            "Новое фото — разобрать"
        } else {
            "Новых фото: ${items.size} — разобрать"
        }
        val text = if (items.size == 1) {
            "${items[0].source}: ${items[0].displayName}"
        } else {
            items.take(3).joinToString(" · ") { "${it.source}: ${it.displayName}" } +
                if (items.size > 3) " …" else ""
        }
        val pending = openQueuePendingIntent(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_NEW_PHOTOS)
            .setSmallIcon(R.drawable.ic_stat_photo)
            .setColor(0xFF00CCFF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, "Разобрать", pending)
            .build()
        try {
            manager.notify(NEW_PHOTOS_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Разрешение POST_NOTIFICATIONS не выдано — молча пропускаем.
        }
    }
}
