package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.SessionSwitcherApp
import com.example.data.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Foreground service keeping user-opened isolated WebView sessions alive while switching apps,
 * displaying a transparent ongoing notification with Open and Stop controls.
 */
class SessionKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _isRunning.value = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                val fromUserStop = intent.getBooleanExtra(EXTRA_PERSIST_OFF, true)
                if (fromUserStop) {
                    val prefs = (application as? SessionSwitcherApp)?.preferences ?: AppPreferences(applicationContext)
                    serviceScope.launch {
                        runCatching { prefs.setKeepAliveEnabled(false) }
                            .onFailure { Log.w(TAG, "Gagal menyimpan keepAliveEnabled=false", it) }
                        stopSelf(startId)
                    }
                } else {
                    stopSelf(startId)
                }
                return START_NOT_STICKY
            }

            else -> {
                val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 0) ?: 0
                val notification = buildNotification(activeCount)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    _isRunning.value = true
                } catch (err: Exception) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        err is ForegroundServiceStartNotAllowedException
                    ) {
                        Log.w(TAG, "Sistem menolak startForeground saat ini", err)
                    } else {
                        Log.w(TAG, "Gagal memulai foreground service", err)
                    }
                    _isRunning.value = false
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.fgs_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(activeCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, SessionKeepAliveService::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_PERSIST_OFF, true)
        }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_session_switcher)
            .setContentTitle(getString(R.string.fgs_notification_title))
            .setContentText(getString(R.string.fgs_notification_body, activeCount))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.fgs_action_open), openPending)
            .addAction(0, getString(R.string.fgs_action_stop), stopPending)
            .build()
    }

    companion object {
        private const val TAG = "SessionKeepAliveSvc"
        private const val CHANNEL_ID = "session_keep_alive_channel"
        private const val NOTIFICATION_ID = 2001

        const val ACTION_START_OR_UPDATE = "com.example.action.FGS_UPDATE"
        const val ACTION_STOP = "com.example.action.FGS_STOP"
        const val EXTRA_ACTIVE_COUNT = "extra_active_count"
        const val EXTRA_PERSIST_OFF = "extra_persist_off"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        /**
         * Returns true if startForegroundService was accepted by the OS, false if denied
         * (including ForegroundServiceStartNotAllowedException on Android 12+).
         */
        fun startOrUpdate(context: Context, activeCount: Int): Boolean {
            val intent = Intent(context, SessionKeepAliveService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_ACTIVE_COUNT, activeCount)
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (err: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    err is ForegroundServiceStartNotAllowedException
                ) {
                    Log.w(TAG, "ForegroundServiceStartNotAllowedException", err)
                } else {
                    Log.w(TAG, "Tidak dapat memanggil startForegroundService", err)
                }
                _isRunning.value = false
                false
            }
        }

        fun stop(context: Context) {
            _isRunning.value = false
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, SessionKeepAliveService::class.java)
            runCatching {
                appCtx.stopService(intent)
            }
            runCatching {
                appCtx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            }
        }
    }
}
