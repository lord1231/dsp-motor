package com.ornek.dsp

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** Hızlı ayarlar kutucuğu: ekolayzırı aç/kapat. */
class DspTile : TileService() {
    override fun onStartListening() = show(DspService.active)

    override fun onClick() {
        val service = Intent(this, DspService::class.java)
        if (DspService.active) {
            stopService(service)
            show(false)
        } else {
            try {
                startForegroundService(service)
                show(true)
            } catch (e: RuntimeException) {
                Toast.makeText(this, "Uygulamayı açıp başlatın", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun show(on: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
