package com.sonora.eq.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import com.sonora.eq.engine.Engine
import com.sonora.eq.model.Store

/** Players que avisam quando abrem/fecham uma sessão de áudio (Spotify e outros) — modo normal do Wavelet. */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        if (session < 0) return
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
        val close = intent.action == AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        if (Engine.running) {
            if (close) Engine.closeSession(session) else Engine.openSession(session, pkg)
        } else if (!close && Store.now.master) {
            AudioService.start(ctx, Intent()
                .putExtra(AudioService.EXTRA_SESSION, session)
                .putExtra(AudioService.EXTRA_PKG, pkg))
        }
    }
}
