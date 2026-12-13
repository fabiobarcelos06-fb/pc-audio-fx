package com.sonora.eq.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sonora.eq.model.Store

/** Botão nos Ajustes rápidos para ligar/desligar. */
class PowerTileService : TileService() {
    override fun onStartListening() = render()

    override fun onClick() {
        val on = !Store.now.master
        Store.setMaster(on)
        if (on) AudioService.start(this) else AudioService.stop(this)
        render()
    }

    private fun render() {
        qsTile?.apply {
            state = if (Store.now.master) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
}
