package io.github.mrlongnight.gainboy.systemboost

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.mrlongnight.gainboy.R
import kotlin.math.roundToInt

/** Holds the experimental global session-0 enhancer while the user-controlled service is active. */
class SystemBoostService : Service() {
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private var enabled = false
    private var gainDb = SystemBoostPreferences.DEFAULT_GAIN_DB
    private var gainBoyPlaying = false
    private var foreground = false
    private var deviceCallbackRegistered = false
    private var deviceCallbackAvailable = false
    private var globalEnhancer: LoudnessEnhancer? = null
    private var currentStatus = STATUS_OFF

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshEffect()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshEffect()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                enabled = true
                gainDb = intent.getFloatExtra(EXTRA_GAIN_DB, SystemBoostPreferences.DEFAULT_GAIN_DB)
                    .coerceIn(0f, 12f)
                gainBoyPlaying = intent.getBooleanExtra(EXTRA_GAINBOY_PLAYING, false)
                if (!startAsForeground()) {
                    enabled = false
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                registerAudioDeviceCallback()
                refreshEffect()
            }

            ACTION_UPDATE -> {
                if (!enabled) {
                    broadcastStatus(STATUS_OFF)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                gainDb = intent.getFloatExtra(EXTRA_GAIN_DB, gainDb).coerceIn(0f, 12f)
                gainBoyPlaying = intent.getBooleanExtra(EXTRA_GAINBOY_PLAYING, gainBoyPlaying)
                refreshEffect()
            }

            ACTION_STOP -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (deviceCallbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
            deviceCallbackRegistered = false
        }
        deviceCallbackAvailable = false
        releaseGlobalEnhancer()
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        enabled = false
        currentStatus = STATUS_OFF
        isServiceActive = false
        currentStatusSnapshot = STATUS_OFF
        broadcastStatus(currentStatus)
        super.onDestroy()
    }

    private fun startAsForeground(): Boolean {
        return try {
            ensureNotificationChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foreground = true
            isServiceActive = true
            true
        } catch (_: RuntimeException) {
            currentStatus = STATUS_NOT_ACTIVE
            broadcastStatus(currentStatus)
            false
        }
    }

    private fun registerAudioDeviceCallback() {
        if (deviceCallbackRegistered) return
        try {
            audioManager.registerAudioDeviceCallback(
                audioDeviceCallback,
                Handler(Looper.getMainLooper())
            )
            deviceCallbackRegistered = true
            deviceCallbackAvailable = true
        } catch (_: RuntimeException) {
            deviceCallbackAvailable = false
            currentStatus = STATUS_UNSUPPORTED
        }
    }

    private fun headphonesConnected(): Boolean = try {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_LINE_ANALOG,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> true
                else -> false
            }
        }
    } catch (_: RuntimeException) {
        false
    }

    private fun refreshEffect() {
        val hasHeadphones = headphonesConnected()
        if (!deviceCallbackAvailable) {
            releaseGlobalEnhancer()
            currentStatus = STATUS_UNSUPPORTED
        } else if (!SystemBoostPolicy.shouldBoost(enabled, hasHeadphones, gainBoyPlaying)) {
            releaseGlobalEnhancer()
            currentStatus = when {
                !enabled -> STATUS_OFF
                !hasHeadphones -> STATUS_NO_HEADPHONES
                gainBoyPlaying -> STATUS_GAINBOY_PLAYING
                else -> STATUS_OFF
            }
        } else {
            val enhancer = globalEnhancer ?: createGlobalEnhancer()
            if (enhancer == null) {
                currentStatus = STATUS_UNSUPPORTED
            } else {
                try {
                    enhancer.setTargetGain((gainDb * 100f).roundToInt())
                    enhancer.enabled = true
                    currentStatus = STATUS_ACTIVE
                } catch (_: UnsupportedOperationException) {
                    releaseGlobalEnhancer()
                    currentStatus = STATUS_UNSUPPORTED
                } catch (_: RuntimeException) {
                    releaseGlobalEnhancer()
                    currentStatus = STATUS_UNSUPPORTED
                }
            }
        }
        broadcastStatus(currentStatus)
        updateNotification()
    }

    private fun createGlobalEnhancer(): LoudnessEnhancer? {
        var candidate: LoudnessEnhancer? = null
        return try {
            candidate = LoudnessEnhancer(0)
            if (!candidate.hasControl()) {
                releaseEffect(candidate)
                null
            } else {
                globalEnhancer = candidate
                candidate
            }
        } catch (_: UnsupportedOperationException) {
            candidate?.let(::releaseEffect)
            null
        } catch (_: RuntimeException) {
            candidate?.let(::releaseEffect)
            null
        }
    }

    private fun releaseGlobalEnhancer() {
        val enhancer = globalEnhancer ?: return
        globalEnhancer = null
        releaseEffect(enhancer)
    }

    private fun releaseEffect(enhancer: LoudnessEnhancer) {
        try {
            enhancer.enabled = false
        } catch (_: RuntimeException) {
            // Release is still required if disabling the effect fails.
        }
        try {
            enhancer.release()
        } catch (_: RuntimeException) {
            // The service must still finish its shutdown path.
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "System-Boost",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("System-Boost aktiv")
        .setContentText(currentStatus)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build()

    private fun updateNotification() {
        if (foreground) {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun broadcastStatus(status: String) {
        currentStatusSnapshot = status
        sendBroadcast(
            Intent(ACTION_STATUS)
                .setPackage(packageName)
                .putExtra(EXTRA_STATUS, status)
        )
    }

    companion object {
        const val ACTION_START = "io.github.mrlongnight.gainboy.systemboost.START"
        const val ACTION_UPDATE = "io.github.mrlongnight.gainboy.systemboost.UPDATE"
        const val ACTION_STOP = "io.github.mrlongnight.gainboy.systemboost.STOP"
        const val ACTION_STATUS = "io.github.mrlongnight.gainboy.systemboost.STATUS"
        const val EXTRA_GAIN_DB = "system_boost_gain_db"
        const val EXTRA_GAINBOY_PLAYING = "system_boost_gainboy_playing"
        const val EXTRA_STATUS = "system_boost_status"

        const val STATUS_OFF = "Aus"
        const val STATUS_NOT_ACTIVE = "Nicht aktiv"
        const val STATUS_ACTIVE = "Aktiv: global"
        const val STATUS_UNSUPPORTED = "Global nicht unterstützt"
        const val STATUS_NO_HEADPHONES = "Pausiert: kein Kopfhörer"
        const val STATUS_GAINBOY_PLAYING = "Pausiert: GainBoy spielt"

        @Volatile
        var isServiceActive = false
            private set

        @Volatile
        var currentStatusSnapshot = STATUS_OFF
            private set

        private const val NOTIFICATION_CHANNEL_ID = "system-boost"
        private const val NOTIFICATION_ID = 2_105
    }
}

internal object SystemBoostServiceCommands {
    fun start(context: Context, gainDb: Float, gainBoyPlaying: Boolean): Boolean {
        val intent = serviceIntent(context, SystemBoostService.ACTION_START, gainDb, gainBoyPlaying)
        return try {
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun update(context: Context, gainDb: Float, gainBoyPlaying: Boolean): Boolean {
        val intent = serviceIntent(context, SystemBoostService.ACTION_UPDATE, gainDb, gainBoyPlaying)
        return try {
            context.startService(intent) != null
        } catch (_: RuntimeException) {
            false
        }
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, SystemBoostService::class.java))
    }

    private fun serviceIntent(
        context: Context,
        action: String,
        gainDb: Float,
        gainBoyPlaying: Boolean
    ) = Intent(context, SystemBoostService::class.java).apply {
        this.action = action
        putExtra(SystemBoostService.EXTRA_GAIN_DB, gainDb)
        putExtra(SystemBoostService.EXTRA_GAINBOY_PLAYING, gainBoyPlaying)
    }
}
