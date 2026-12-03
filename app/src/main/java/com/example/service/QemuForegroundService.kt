package com.example.service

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Keeps active QEMU virtual machine processes alive in the background with a
 * PARTIAL_WAKE_LOCK and a persistent foreground notification offering Pause/Resume and Stop actions.
 */
class QemuForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_OR_UPDATE -> {
                val vmName = intent.getStringExtra(EXTRA_VM_NAME) ?: "QEMU Virtual Machine"
                val pid = intent.getIntExtra(EXTRA_PID, -1)
                val isPaused = intent.getBooleanExtra(EXTRA_IS_PAUSED, false)
                acquireWakeLockIfNeeded()
                val notification = buildNotification(vmName, pid, isPaused)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
            ACTION_PAUSE_RESUME -> {
                onPauseResumeCallback?.invoke()
            }
            ACTION_STOP_VM -> {
                onStopVmCallback?.invoke()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_SHUTDOWN_SERVICE -> {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun acquireWakeLockIfNeeded() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SnapVMStudio::QemuHypervisorWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun buildNotification(vmName: String, pid: Int, isPaused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = Intent(this, QemuForegroundService::class.java).apply {
            action = ACTION_PAUSE_RESUME
        }
        val pauseResumePending = PendingIntent.getService(
            this,
            1,
            pauseResumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, QemuForegroundService::class.java).apply {
            action = ACTION_STOP_VM
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = if (isPaused) {
            "PAUSED (PID ${if (pid > 0) pid else "?"}) • Tap to return"
        } else {
            "RUNNING in background (PID ${if (pid > 0) pid else "?"}) • Tap to return"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SnapVM: $vmName")
            .setContentText(statusText)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPending)
            .addAction(
                0,
                if (isPaused) "Resume" else "Pause",
                pauseResumePending
            )
            .addAction(
                0,
                "Stop VM",
                stopPending
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "QEMU Virtual Machine Execution",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps active QEMU virtual machines running in the background with a WakeLock"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf(startId)
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "snapvm_qemu_fgs_channel"
        const val NOTIFICATION_ID = 4901

        const val ACTION_START_OR_UPDATE = "com.example.service.action.START_OR_UPDATE"
        const val ACTION_PAUSE_RESUME = "com.example.service.action.PAUSE_RESUME"
        const val ACTION_STOP_VM = "com.example.service.action.STOP_VM"
        const val ACTION_SHUTDOWN_SERVICE = "com.example.service.action.SHUTDOWN_SERVICE"

        const val EXTRA_VM_NAME = "extra_vm_name"
        const val EXTRA_PID = "extra_pid"
        const val EXTRA_IS_PAUSED = "extra_is_paused"

        @Volatile
        var onPauseResumeCallback: (() -> Unit)? = null

        @Volatile
        var onStopVmCallback: (() -> Unit)? = null

        fun startOrUpdate(context: Context, vmName: String, pid: Int?, isPaused: Boolean) {
            try {
                val intent = Intent(context, QemuForegroundService::class.java).apply {
                    action = ACTION_START_OR_UPDATE
                    putExtra(EXTRA_VM_NAME, vmName)
                    putExtra(EXTRA_PID, pid ?: -1)
                    putExtra(EXTRA_IS_PAUSED, isPaused)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun stopService(context: Context) {
            try {
                val intent = Intent(context, QemuForegroundService::class.java).apply {
                    action = ACTION_SHUTDOWN_SERVICE
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
