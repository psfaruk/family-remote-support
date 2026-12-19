package com.family.remote.support

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.family.remote.support.ui.LangPrefBus
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Current local ringing state displayed by the in-app emergency alert overlay.
 */
data class ActiveRingState(
    val alertId: String,
    val relId: String?,
    val senderName: String,
    val expiresAtMillis: Long,
)

/**
 * Transparent, user-stoppable Foreground Service for the remote "Find My Device"
 * emergency ring/sound trigger.
 *
 * Plays the device alarm tone (with fallback to ringtone/notification) over
 * [AudioManager.STREAM_ALARM] alongside a clear vibration pattern, posts an
 * ongoing high-priority notification with a 1-tap Stop button, temporarily
 * raises alarm volume (restored on stop), and enforces a hard auto-stop timer
 * capped at [RING_MAX_DURATION_MILLIS].
 */
class FindMyDeviceService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var savedAlarmVolume: Int? = null
    private var currentAlertId: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                val notifyServer = intent.getBooleanExtra(EXTRA_NOTIFY_SERVER, false)
                val alertId = currentAlertId ?: intent.getStringExtra(EXTRA_ALERT_ID)
                stopPlaybackAndNotify(alertId = alertId, notifyServer = notifyServer)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val alertId = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                val relId = intent.getStringExtra(EXTRA_REL_ID)
                val rawSender = intent.getStringExtra(EXTRA_SENDER_NAME).orEmpty()
                val expiresAt = intent.getLongExtra(EXTRA_EXPIRES_AT, 0L)
                if (alertId.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val now = ServerClock.now()
                val effectiveExpires = when {
                    expiresAt > now -> minOf(expiresAt, now + RING_MAX_DURATION_MILLIS)
                    else -> now + RING_MAX_DURATION_MILLIS
                }
                val remaining = (effectiveExpires - now).coerceIn(1_000L, RING_MAX_DURATION_MILLIS)

                val lc = LangPrefBus.wrap(this)
                val senderLabel = Nicknames.displayName(
                    this,
                    relId,
                    rawSender,
                    lc.getString(R.string.shell_member),
                )

                // Always satisfy Android 14+ FGS contract immediately.
                ensureChannel(this)
                val notification = buildNotification(this, alertId, senderLabel)
                try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIF_ID,
                        notification,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        } else {
                            0
                        },
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "startForeground failed: ${e.message}")
                    // Fall back to regular notification so sound/stop still stays transparent.
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (isNotifGranted(this)) nm.notify(NOTIF_ID, notification)
                }

                // Dedupe if already ringing for the same alert.
                if (currentAlertId == alertId && mediaPlayer?.isPlaying == true) {
                    return START_NOT_STICKY
                }
                stopMediaAndVibration()
                currentAlertId = alertId
                _activeRing.value = ActiveRingState(
                    alertId = alertId,
                    relId = relId,
                    senderName = senderLabel,
                    expiresAtMillis = effectiveExpires,
                )
                startAlarmAudio()
                startVibration()
                scheduleAutoStop(alertId, remaining)
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopMediaAndVibration()
        clearActiveIfMatching(currentAlertId)
        super.onDestroy()
    }

    private fun startAlarmAudio() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am
        if (am != null && savedAlarmVolume == null) {
            try {
                val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                if (max > 0 && cur < max) {
                    savedAlarmVolume = cur
                    am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot adjust alarm volume (DND policy): ${e.message}")
            } catch (e: Exception) {
                Log.w(TAG, "Volume raise skipped: ${e.message}")
            }
        }

        val candidates: List<Uri?> = listOf(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidates) {
            if (uri == null) continue
            try {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(this@FindMyDeviceService, uri)
                    isLooping = true
                    setVolume(1f, 1f)
                    prepare()
                    start()
                }
                mediaPlayer = mp
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed alarm candidate $uri: ${e.message}")
            }
        }
    }

    private fun startVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!vib.hasVibrator()) return
        vibrator = vib
        try {
            val pattern = longArrayOf(0L, 600L, 350L, 600L, 350L, 900L, 500L)
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }
    }

    private fun scheduleAutoStop(alertId: String, delayMillis: Long) {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (currentAlertId == alertId) {
                stopPlaybackAndNotify(alertId = alertId, notifyServer = true, markExpired = true)
                stopSelf()
            }
        }
        autoStopRunnable = r
        mainHandler.postDelayed(r, delayMillis)
    }

    private fun stopPlaybackAndNotify(
        alertId: String?,
        notifyServer: Boolean,
        markExpired: Boolean = false,
    ) {
        stopMediaAndVibration()
        clearActiveIfMatching(alertId)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
        currentAlertId = null

        if (notifyServer && !alertId.isNullOrBlank()) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid
            if (!uid.isNullOrBlank()) {
                bgScope.launch {
                    if (markExpired) {
                        expireRingAlert(alertId, uid)
                    } else {
                        stopRingAlert(alertId, uid)
                    }
                }
            }
        }
    }

    private fun stopMediaAndVibration() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        } finally {
            vibrator = null
        }
        savedAlarmVolume?.let { prev ->
            try {
                audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
            } catch (_: Exception) {
            }
        }
        savedAlarmVolume = null
    }

    private fun clearActiveIfMatching(alertId: String?) {
        if (alertId == null || _activeRing.value?.alertId == alertId) {
            _activeRing.value = null
        }
    }

    companion object {
        private const val TAG = "FindMyDeviceService"
        const val CHANNEL_ID = "find_my_device_ring"
        private const val NOTIF_ID = 49_211

        const val ACTION_START = "com.family.remote.support.action.FMD_START"
        const val ACTION_STOP = "com.family.remote.support.action.FMD_STOP"
        const val EXTRA_ALERT_ID = "fmd_alert_id"
        const val EXTRA_REL_ID = "fmd_rel_id"
        const val EXTRA_SENDER_NAME = "fmd_sender_name"
        const val EXTRA_EXPIRES_AT = "fmd_expires_at"
        const val EXTRA_NOTIFY_SERVER = "fmd_notify_server"

        private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _activeRing = MutableStateFlow<ActiveRingState?>(null)
        val activeRing: StateFlow<ActiveRingState?> = _activeRing.asStateFlow()

        fun ensureChannel(context: Context) {
            val lc = LangPrefBus.wrap(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                lc.getString(R.string.fmd_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = lc.getString(R.string.fmd_channel_desc)
                // Audio is played continuously via MediaPlayer on USAGE_ALARM.
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }

        private fun buildNotification(
            context: Context,
            alertId: String,
            senderLabel: String,
        ): android.app.Notification {
            val lc = LangPrefBus.wrap(context)
            val openIntent = PendingIntent.getActivity(
                context,
                NOTIF_ID,
                Intent(context, MainActivity::class.java)
                    .putExtra(DeepLinks.EXTRA_ROUTE, "home")
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stopIntent = PendingIntent.getBroadcast(
                context,
                NOTIF_ID + 1,
                Intent(context, FindMyDeviceActionReceiver::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(EXTRA_ALERT_ID, alertId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(lc, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(lc.getString(R.string.fmd_notif_title))
                .setContentText(lc.getString(R.string.fmd_notif_body, senderLabel))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(openIntent)
                .addAction(0, lc.getString(R.string.fmd_stop_btn), stopIntent)
                .build()
        }

        /** Starts emergency ringing on this device (transparent FGS + in-app overlay). */
        fun startRinging(
            context: Context,
            alertId: String,
            relId: String?,
            senderName: String,
            expiresAtMillis: Long,
        ) {
            val intent = Intent(context, FindMyDeviceService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ALERT_ID, alertId)
                .putExtra(EXTRA_REL_ID, relId)
                .putExtra(EXTRA_SENDER_NAME, senderName)
                .putExtra(EXTRA_EXPIRES_AT, expiresAtMillis)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "startForegroundService failed (background restriction?): ${e.message}")
                // Still show the visible high-priority notification with Stop button
                // and surface the in-app overlay if the app opens.
                ensureChannel(context)
                val lc = LangPrefBus.wrap(context)
                val label = Nicknames.displayName(
                    context,
                    relId,
                    senderName,
                    lc.getString(R.string.shell_member),
                )
                val now = ServerClock.now()
                val eff = if (expiresAtMillis > now) minOf(expiresAtMillis, now + RING_MAX_DURATION_MILLIS)
                else now + RING_MAX_DURATION_MILLIS
                _activeRing.value = ActiveRingState(alertId, relId, label, eff)
                if (isNotifGranted(context)) {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(context, alertId, label))
                }
            }
        }

        /** Stops emergency ringing on this device; optionally writes STOPPED back to Firestore. */
        fun stopRinging(
            context: Context,
            alertId: String? = null,
            notifyServer: Boolean = false,
        ) {
            val targetId = alertId ?: _activeRing.value?.alertId
            val intent = Intent(context, FindMyDeviceService::class.java)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_ALERT_ID, targetId)
                .putExtra(EXTRA_NOTIFY_SERVER, notifyServer)
            try {
                context.startService(intent)
            } catch (_: Exception) {
                // Service may not be running (e.g., started via fallback path).
                _activeRing.value = null
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIF_ID)
                if (notifyServer && !targetId.isNullOrBlank()) {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (!uid.isNullOrBlank()) {
                        bgScope.launch { stopRingAlert(targetId, uid) }
                    }
                }
            }
        }
    }
}

/**
 * Handles the "Stop ringing" action button directly from the notification shade
 * even if the UI isn't open.
 */
class FindMyDeviceActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FindMyDeviceService.ACTION_STOP) return
        val alertId = intent.getStringExtra(FindMyDeviceService.EXTRA_ALERT_ID)
        FindMyDeviceService.stopRinging(context, alertId = alertId, notifyServer = true)
    }
}
