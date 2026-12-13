package com.sonora.eq.service

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import com.sonora.eq.engine.Engine
import com.sonora.eq.model.Store

/**
 * Acesso a notificações: usado (como no Wavelet) para saber quais apps estão tocando mídia agora
 * e reagir na hora; também mantém o processo vivo.
 */
class MediaListenerService : NotificationListenerService(), MediaSessionManager.OnActiveSessionsChangedListener {

    private var msm: MediaSessionManager? = null
    private val callbacks = HashMap<MediaController, MediaController.Callback>()

    override fun onListenerConnected() {
        Store.runtime { it.copy(listenerOn = true) }
        msm = getSystemService(MediaSessionManager::class.java)
        val cn = ComponentName(this, MediaListenerService::class.java)
        runCatching {
            msm?.addOnActiveSessionsChangedListener(this, cn)
            onActiveSessionsChanged(msm?.getActiveSessions(cn))
        }
    }

    override fun onListenerDisconnected() {
        Store.runtime { it.copy(listenerOn = false) }
        runCatching { msm?.removeOnActiveSessionsChangedListener(this) }
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
    }

    override fun onActiveSessionsChanged(controllers: MutableList<MediaController>?) {
        callbacks.forEach { (c, cb) -> runCatching { c.unregisterCallback(cb) } }
        callbacks.clear()
        controllers?.forEach { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = update(controllers)
            }
            c.registerCallback(cb); callbacks[c] = cb
        }
        update(controllers)
    }

    private fun update(controllers: List<MediaController>?) {
        val playing = controllers?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers?.firstOrNull()
        val pkg = playing?.packageName
        if (pkg != Store.now.nowPkg) Store.runtime { it.copy(nowPkg = pkg) }
        Engine.scanSoon()
    }
}
