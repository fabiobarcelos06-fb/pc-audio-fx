package com.sonora.eq.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sonora.eq.model.Store

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Store.now.master) AudioService.start(ctx)
    }
}
