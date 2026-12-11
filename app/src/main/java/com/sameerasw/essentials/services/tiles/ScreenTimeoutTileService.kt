package com.sameerasw.essentials.services.tiles

import android.graphics.drawable.Icon
import android.provider.Settings
import android.service.quicksettings.Tile
import com.sameerasw.essentials.R
import com.sameerasw.essentials.ui.lite.PowerLabController
import com.sameerasw.essentials.utils.ShellUtils

class ScreenTimeoutTileService : BaseTileService() {
    private val presets = listOf(30_000, 120_000, 600_000, 1_800_000)

    private fun currentTimeoutMs(): Int =
        runCatching {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        }.getOrDefault(60_000)

    override fun onTileClick() {
        val cur = currentTimeoutMs()
        val next = presets.firstOrNull { it > cur } ?: presets.first()
        PowerLabController.setScreenTimeoutMs(this, next)
        updateTile()
    }

    override fun getTileLabel(): String = "Screen timeout"

    override fun getTileSubtitle(): String {
        val ms = currentTimeoutMs()
        return when {
            ms >= 60_000 -> "${ms / 60_000} min"
            else -> "${ms / 1000} sec"
        }
    }

    override fun hasFeaturePermission(): Boolean =
        Settings.System.canWrite(this) || ShellUtils.hasPermission(this)

    override fun getTileState(): Int =
        if (currentTimeoutMs() >= 600_000) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

    override fun getTileIcon(): Icon =
        Icon.createWithResource(this, R.drawable.rounded_bolt_24)
}
