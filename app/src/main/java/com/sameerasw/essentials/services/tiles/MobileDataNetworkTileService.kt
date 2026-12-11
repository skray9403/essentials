package com.sameerasw.essentials.services.tiles

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import com.sameerasw.essentials.R
import com.sameerasw.essentials.utils.ShellUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MobileDataNetworkTileService : BaseTileService() {
    private var state: MobileDataNetworkController.State? = null
    private var isSwitching = false

    private val binderListener = Shizuku.OnBinderReceivedListener {
        if (!ShellUtils.isRootEnabled(this)) serviceScope.launch { refresh() }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        if (!ShellUtils.isRootEnabled(this)) serviceScope.launch { updateTile() }
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        if (!ShellUtils.isRootEnabled(this)) serviceScope.launch { refresh() }
    }

    override val isSensitiveTile = true

    override fun onCreate() {
        super.onCreate()
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    override fun onStartListening() {
        super.onStartListening()
        serviceScope.launch { refresh() }
    }

    private suspend fun refresh() {
        if (isSwitching) return
        if (!hasFeaturePermission()) {
            state = null
            updateTile()
            return
        }
        state = withContext(Dispatchers.IO) {
            MobileDataNetworkController.read(this@MobileDataNetworkTileService)
        }
        updateTile()
    }

    override fun onTileClick() {
        if (isSwitching) return
        isSwitching = true
        updateTile()
        serviceScope.launch {
            try {
                state = withContext(Dispatchers.IO) {
                    MobileDataNetworkController.toggleMobileData(this@MobileDataNetworkTileService)
                }
            } finally {
                isSwitching = false
                updateTile()
            }
        }
    }

    override fun getTileLabel(): String = getString(R.string.tile_mobile_data_5g)

    override fun getTileSubtitle(): String {
        if (isSwitching) return getString(R.string.tile_mobile_data_5g_switching)
        val current = state ?: return getString(R.string.off)
        val mode = if (current.is5gEnabled) "5G" else "4G"
        return if (current.dataEnabled) mode else "${getString(R.string.off)} · $mode"
    }

    override fun hasFeaturePermission(): Boolean = ShellUtils.hasPermission(this)

    override fun getTileState(): Int {
        if (!hasFeaturePermission()) return Tile.STATE_UNAVAILABLE
        val current = state ?: return Tile.STATE_INACTIVE
        return if (current.dataEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    }

    override fun getTileIcon(): Icon =
        Icon.createWithResource(this, R.drawable.rounded_mobiledata_arrows_24)
}
