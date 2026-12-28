package com.hydralauncher.android.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.hydralauncher.android.MainActivity
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.HydraLocale

class DownloadForegroundService : Service() {
    companion object {
        const val CHANNEL_ACTIVE = "hydra_downloads_active"
        const val CHANNEL_COMPLETE = "hydra_downloads_complete"
        const val NOTIFICATION_ID = 1001
        const val ACTION_UPDATE = "com.hydralauncher.android.UPDATE"
        const val ACTION_STOP = "com.hydralauncher.android.STOP"
        const val ACTION_PAUSE = "com.hydralauncher.android.PAUSE"
        const val ACTION_CANCEL = "com.hydralauncher.android.CANCEL"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_PROGRESS = "progress"
        const val EXTRA_SHOP = "shop"
        const val EXTRA_OBJECT_ID = "objectId"
        const val EXTRA_OPEN_TAB = "open_tab"
        const val EXTRA_NOTIFY_ACTION = "notify_action"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var lastShop: String = "steam"

        @Volatile
        private var lastObjectId: String = ""

        fun start(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int,
            shop: String = "steam",
            objectId: String = "",
        ) {
            lastShop = shop
            lastObjectId = objectId
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_PROGRESS, progressPercent.coerceIn(0, 100))
                putExtra(EXTRA_SHOP, shop)
                putExtra(EXTRA_OBJECT_ID, objectId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.startForegroundService(intent) }
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun updateProgress(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int,
            shop: String = "steam",
            objectId: String = "",
        ) {
            lastShop = shop
            lastObjectId = objectId
            val clamped = progressPercent.coerceIn(0, 100)
            if (isRunning) {
                ensureChannels(context)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null) {
                    val notification = buildNotificationStatic(context, title, text, clamped, shop, objectId)
                    runCatching { nm.notify(NOTIFICATION_ID, notification) }
                    return
                }
            }
            start(context, title, text, clamped, shop, objectId)
        }

        fun stop(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java)
            runCatching { context.stopService(intent) }
        }

        fun notifyComplete(
            context: Context,
            title: String,
            shop: String = "steam",
            objectId: String = "",
            installerPath: String? = null,
            executablePath: String? = null,
        ) {
            ensureChannels(context)
            val s = HydraLocale.strings()
            val isEs = s.lang == AppLang.ES
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openAppIntent = PendingIntent.getActivity(
                context,
                2001,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_OPEN_TAB, "downloads")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val builder = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(if (isEs) "Descarga completada" else "Download complete")
                .setContentText(title)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent)

            when {
                objectId.isNotBlank() && !installerPath.isNullOrBlank() -> {
                    val installPending = PendingIntent.getActivity(
                        context,
                        2003 + (objectId.hashCode() and 0xFF),
                        Intent(context, MainActivity::class.java).apply {
                            putExtra(EXTRA_NOTIFY_ACTION, "install")
                            putExtra(EXTRA_SHOP, shop)
                            putExtra(EXTRA_OBJECT_ID, objectId)
                            putExtra(EXTRA_TITLE, title)
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    builder.addAction(0, if (isEs) "Instalar" else "Install", installPending)
                }
                objectId.isNotBlank() && !executablePath.isNullOrBlank() -> {
                    val playPending = PendingIntent.getActivity(
                        context,
                        2004 + (objectId.hashCode() and 0xFF),
                        Intent(context, MainActivity::class.java).apply {
                            putExtra(EXTRA_NOTIFY_ACTION, "play")
                            putExtra(EXTRA_SHOP, shop)
                            putExtra(EXTRA_OBJECT_ID, objectId)
                            putExtra(EXTRA_TITLE, title)
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    builder.addAction(0, if (isEs) "Jugar" else "Play", playPending)
                }
                else -> {
                    val pkg = StorageHelper.activeDroidDeckPackage(context)
                    val dd = context.packageManager.getLaunchIntentForPackage(pkg)
                        ?: context.packageManager.getLeanbackLaunchIntentForPackage(pkg)
                    dd?.let {
                        val ddPending = PendingIntent.getActivity(
                            context,
                            2002,
                            it,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                        builder.addAction(0, s.launchInDroidDeck, ddPending)
                    }
                }
            }
            runCatching { nm.notify(2000 + (title.hashCode() and 0xFF), builder.build()) }
        }

        private fun buildNotificationStatic(
            context: Context,
            title: String,
            text: String,
            progress: Int,
            shop: String,
            objectId: String,
        ): Notification {
            val openPending = PendingIntent.getActivity(
                context,
                100,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_OPEN_TAB, "downloads")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val pauseIntent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_SHOP, shop)
                putExtra(EXTRA_OBJECT_ID, objectId)
            }
            val pausePending = PendingIntent.getService(
                context,
                101,
                pauseIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val cancelIntent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_SHOP, shop)
                putExtra(EXTRA_OBJECT_ID, objectId)
            }
            val cancelPending = PendingIntent.getService(
                context,
                102,
                cancelIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val s = HydraLocale.strings()
            return NotificationCompat.Builder(context, CHANNEL_ACTIVE)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progress, progress == 0)
                .setContentIntent(openPending)
                .addAction(0, s.pause, pausePending)
                .addAction(0, s.cancel, cancelPending)
                .build()
        }

        private fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val isEs = HydraLocale.current == AppLang.ES
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ACTIVE,
                        if (isEs) "Descargas activas" else "Active Downloads",
                        NotificationManager.IMPORTANCE_LOW,
                    ),
                )
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_COMPLETE,
                        if (isEs) "Descargas completadas" else "Completed Downloads",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            }
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var currentShop: String = "steam"
    private var currentObjectId: String = ""

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Hydra::DownloadWakeLock")?.apply {
            setReferenceCounted(false)
        }
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wm?.createWifiLock(mode, "Hydra::DownloadWifiLock")?.apply {
            setReferenceCounted(false)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            shutdownSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                shutdownSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                val shop = intent.getStringExtra(EXTRA_SHOP)?.ifEmpty { null }
                    ?: currentShop.ifEmpty { lastShop }
                val oid = intent.getStringExtra(EXTRA_OBJECT_ID)?.ifEmpty { null }
                    ?: currentObjectId.ifEmpty { lastObjectId }
                if (oid.isNotEmpty()) {
                    HydraRepository.instance.pauseDownloadAsync(shop, oid)
                }
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                val shop = intent.getStringExtra(EXTRA_SHOP)?.ifEmpty { null }
                    ?: currentShop.ifEmpty { lastShop }
                val oid = intent.getStringExtra(EXTRA_OBJECT_ID)?.ifEmpty { null }
                    ?: currentObjectId.ifEmpty { lastObjectId }
                if (oid.isNotEmpty()) {
                    HydraRepository.instance.cancelDownloadAsync(shop, oid)
                }
                return START_NOT_STICKY
            }
            else -> {
                val s = HydraLocale.strings()
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Hydra"
                val text = intent.getStringExtra(EXTRA_TEXT) ?: "${s.activeDownloading}..."
                val progress = intent.getIntExtra(EXTRA_PROGRESS, 0).coerceIn(0, 100)
                currentShop = intent.getStringExtra(EXTRA_SHOP) ?: lastShop
                currentObjectId = intent.getStringExtra(EXTRA_OBJECT_ID) ?: lastObjectId
                lastShop = currentShop
                lastObjectId = currentObjectId
                acquireLocks()
                val notification = buildNotificationStatic(this, title, text, progress, currentShop, currentObjectId)
                val started = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.isSuccess
                if (started) {
                    isRunning = true
                } else {
                    shutdownSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        shutdownSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val state = HydraRepository.instance.downloads.value
        val hasExtracting = (state.active?.extracting == true) || state.completed.any { it.extracting }
        if (state.active == null && !hasExtracting) {
            shutdownSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun shutdownSelf() {
        isRunning = false
        releaseLocks()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun acquireLocks() {
        runCatching { if (wakeLock?.isHeld == false) wakeLock?.acquire(6 * 60 * 60 * 1000L) }
        runCatching { if (wifiLock?.isHeld == false) wifiLock?.acquire() }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
    }

    override fun onDestroy() {
        isRunning = false
        releaseLocks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
