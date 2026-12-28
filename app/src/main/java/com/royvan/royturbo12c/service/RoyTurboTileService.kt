package com.royvan.royturbo12c.service

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.royvan.royturbo12c.utils.StatsPrefs
import com.royvan.royturbo12c.utils.SystemUtils

@RequiresApi(Build.VERSION_CODES.N)
class RoyTurboTileService : TileService() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        resetTileAppearance()
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_ACTIVE
        tile.label = "Boosting..."
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Membersihkan RAM"
        }
        tile.updateTile()

        val (cleared, freedMb) = SystemUtils.clearAllBackgroundApps(this, excludePackage = null)
        System.gc()
        StatsPrefs.recordBoostSession(this, freedMb)

        tile.label = "RoyTurbo Boost"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "+${freedMb}MB • $cleared apps"
        }
        tile.updateTile()

        Toast.makeText(
            this,
            "RoyTurbo: $cleared apps dibersihkan (+${freedMb}MB RAM)",
            Toast.LENGTH_SHORT
        ).show()

        handler.postDelayed({ resetTileAppearance() }, 3500L)
    }

    private fun resetTileAppearance() {
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = "RoyTurbo Boost"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "1-Ketuk Boost"
        }
        tile.updateTile()
    }
}
