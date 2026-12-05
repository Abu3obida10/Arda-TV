package com.uobidah.madridtv.radio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Keeps the stream alive when the launcher is not the app in front: a media foreground service with one quiet,
 * ongoing notification that names the station. It owns no playback state, it only reads [RadioSession] and stops
 * itself when the session goes idle or fails, so it can never outlive the sound.
 */
class RadioPlaybackService : Service() {

    private var listener: (() -> Unit)? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        channel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val c = RadioSession.peek() ?: run { stopSelf(); return START_NOT_STICKY }
        foreground(this, NOTIFICATION_ID, notification(this, c))
        if (listener == null) {
            val l: () -> Unit = {
                when (c.status) {
                    RadioStatus.IDLE, RadioStatus.ERROR -> stopSelf()
                    else -> notify(this, c)
                }
            }
            listener = l
            c.addListener(l)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        listener?.let { RadioSession.peek()?.removeListener(it) }
        listener = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "arda_radio"
        const val NOTIFICATION_ID = 4211

        /** Starts the service if the session is playing. Never throws into the caller: the radio plays without it. */
        fun start(context: Context) {
            val i = Intent(context.applicationContext, RadioPlaybackService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.applicationContext.startForegroundService(i)
                else context.applicationContext.startService(i)
            }
        }

        fun stop(context: Context) {
            runCatching { context.applicationContext.stopService(Intent(context.applicationContext, RadioPlaybackService::class.java)) }
        }

        private fun channel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "الراديو", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    setSound(null, null)
                }
            )
        }

        private fun notification(context: Context, c: RadioController): Notification {
            channel(context)
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val content = if (open != null) {
                PendingIntent.getActivity(
                    context, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else null
            val text = RadioLayout.statusText(c)
            val b = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(c.nowPlaying?.name ?: "الراديو")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
            if (content != null) b.setContentIntent(content)
            return b.build()
        }

        private fun notify(context: Context, c: RadioController) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            runCatching { nm.notify(NOTIFICATION_ID, notification(context, c)) }
        }

        private fun foreground(service: Service, id: Int, n: Notification) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                service.startForeground(id, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                service.startForeground(id, n)
            }
        }
    }

}
