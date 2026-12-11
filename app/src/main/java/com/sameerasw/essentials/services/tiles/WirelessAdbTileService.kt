package com.sameerasw.essentials.services.tiles

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import com.sameerasw.essentials.R
import com.sameerasw.essentials.utils.PermissionUtils
import com.sameerasw.essentials.utils.ShellUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WirelessAdbTileService : BaseTileService() {
    private var state: WirelessAdbController.State? = null
    private var isSwitching = false

    override val isSensitiveTile = true

    override fun onStartListening() {
        super.onStartListening()
        serviceScope.launch {
            state = withContext(Dispatchers.IO) { WirelessAdbController.read(this@WirelessAdbTileService) }
            updateTile()
        }
    }

    override fun onTileClick() {
        if (isSwitching) return
        isSwitching = true
        updateTile()
        serviceScope.launch {
            try {
                state = withContext(Dispatchers.IO) { WirelessAdbController.toggle(this@WirelessAdbTileService) }
            } finally {
                isSwitching = false
                updateTile()
            }
        }
    }

    override fun getTileLabel(): String = getString(R.string.tile_wireless_adb)

    override fun getTileSubtitle(): String {
        if (isSwitching) return getString(R.string.tile_mobile_data_5g_switching)
        val current = state ?: return getString(R.string.off)
        if (!current.enabled) return getString(R.string.off)
        return current.endpoint ?: getString(R.string.on)
    }

    override fun hasFeaturePermission(): Boolean =
        PermissionUtils.canWriteSecureSettings(this) || ShellUtils.hasPermission(this)

    override fun getTileState(): Int {
        if (!hasFeaturePermission()) return Tile.STATE_UNAVAILABLE
        return if (state?.enabled == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    }

    override fun getTileIcon(): Icon =
        Icon.createWithResource(this, R.drawable.rounded_adb_24)
}
