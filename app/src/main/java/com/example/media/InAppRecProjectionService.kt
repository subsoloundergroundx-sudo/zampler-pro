package com.example.media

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
import androidx.core.app.NotificationCompat
import com.example.MainActivity

/**
 * Foreground service hosting Android 14+ `mediaProjection` type so zero-copy
 * GPU VirtualDisplay recording captures every app window & plugin pop-up safely.
 */
class InAppRecProjectionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_FROM_NOTIF -> {
                onStopRequested?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val notification = buildNotification()
                val fgOk = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.isSuccess
                if (!fgOk) {
                    isRunning = false
                    onServiceReady = null
                    stopSelf()
                    return START_NOT_STICKY
                }
                isRunning = true
                val readyCb = onServiceReady
                onServiceReady = null
                readyCb?.invoke()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Gravação de Tela",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Indica gravação de tela e áudio Master em andamento"
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, InAppRecProjectionService::class.java).apply {
            action = ACTION_STOP_FROM_NOTIF
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Gravando tela + áudio Master")
            .setContentText("Toque em Parar para finalizar o MP4")
            .setContentIntent(openPi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_pause, "Parar", stopPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "zampler_rec_projection"
        private const val NOTIFICATION_ID = 4407
        const val ACTION_START = "com.example.media.ACTION_REC_START"
        const val ACTION_STOP_SERVICE = "com.example.media.ACTION_REC_STOP_SERVICE"
        const val ACTION_STOP_FROM_NOTIF = "com.example.media.ACTION_REC_STOP_NOTIF"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var onServiceReady: (() -> Unit)? = null

        @Volatile
        var onStopRequested: (() -> Unit)? = null

        fun start(context: Context, onReady: () -> Unit, onStop: () -> Unit) {
            onServiceReady = onReady
            onStopRequested = onStop
            val intent = Intent(context, InAppRecProjectionService::class.java).apply {
                action = ACTION_START
            }
            val started = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.isSuccess
            if (!started) {
                onServiceReady = null
                onStopRequested = null
            }
        }

        fun stop(context: Context) {
            onServiceReady = null
            onStopRequested = null
            runCatching {
                context.stopService(Intent(context, InAppRecProjectionService::class.java))
            }
            isRunning = false
        }
    }
}
