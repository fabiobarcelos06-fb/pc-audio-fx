package com.sonora.eq.service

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
import com.sonora.eq.R
import com.sonora.eq.engine.Engine
import com.sonora.eq.model.Store
import com.sonora.eq.ui.MainActivity

/** Serviço em primeiro plano que mantém o motor vivo (como o WaveletService). */
class AudioService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Store.setMaster(false)
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        Engine.start()
        val session = intent?.getIntExtra(EXTRA_SESSION, -1) ?: -1
        if (session >= 0) {
            val pkg = intent?.getStringExtra(EXTRA_PKG)
            if (intent?.getBooleanExtra(EXTRA_CLOSE, false) == true) Engine.closeSession(session)
            else Engine.openSession(session, pkg)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        Engine.stop()
        super.onDestroy()
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Processamento de áudio", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, AudioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Sonora ativo")
            .setContentText("Equalizador, compressor e limiter aplicados ao áudio")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Desligar", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
    }

    companion object {
        private const val CHANNEL = "engine"
        private const val ID = 7
        const val ACTION_STOP = "com.sonora.eq.STOP"
        const val EXTRA_SESSION = "session"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_CLOSE = "close"

        fun start(ctx: Context, intent: Intent? = null) {
            val i = intent ?: Intent(ctx, AudioService::class.java)
            i.setClass(ctx, AudioService::class.java)
            try { ctx.startForegroundService(i) } catch (t: Throwable) { Log.w("Sonora", "não foi possível iniciar: ${t.message}") }
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, AudioService::class.java)) }
    }
}
