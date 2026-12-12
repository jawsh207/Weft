package app.weft.keyboard.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import app.weft.keyboard.R

/**
 * Short-lived foreground service held only while voice dictation is active.
 *
 * On Android 14+ and GrapheneOS, an InputMethodService is a bound background
 * service rather than a foreground Activity. Holding a microphone foreground
 * service while SpeechRecognizer runs keeps Weft's UID in the foreground
 * service process state so AppOps allows "while in use" RECORD_AUDIO across
 * the RecognitionService binder call.
 */
class VoiceMicService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.voice_service_notification))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } catch (_: SecurityException) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.voice_service_channel),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "voice_typing"
        private const val NOTIFICATION_ID = 4101

        /** Starts the microphone foreground service while dictation is active. */
        fun start(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, VoiceMicService::class.java))
            }
        }

        /** Stops the microphone foreground service once dictation ends. */
        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, VoiceMicService::class.java))
            }
        }
    }
}
