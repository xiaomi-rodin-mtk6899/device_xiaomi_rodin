/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: The XPerience Project
 * SPDX-License-Identifier: Apache-2.0
 *
 * FastChargeTile — Quick Settings tile for the 90W fast-charge mode.
 *
 * The tile flips the same "enabled" preference as the switch on the Battery
 * status screen. Enabled does not mean always on: FastChargeService only
 * lets the mode run while a charger is connected and the battery is below
 * 45 °C, so the subtitle tells those states apart:
 *   Active   — mi_thermald is paused and the mode is running
 *   Standby  — enabled, waiting for a charger / for the battery to cool down
 *   Off      — disabled
 */

package com.xiaomi.settings.battery

import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.xiaomi.settings.R

class FastChargeTile : TileService() {

    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { updateTile() }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onStopListening() {
        handler.removeCallbacks(refresh)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        FastChargeUtils.setEnabled(this, !FastChargeUtils.isEnabled(this))
        updateTile()
        // FastChargeService reacts asynchronously; refresh once it had time to.
        handler.removeCallbacks(refresh)
        handler.postDelayed(refresh, REFRESH_DELAY_MS)
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val enabled = FastChargeUtils.isEnabled(this)
        val active = FastChargeUtils.isActive()

        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.fast_charge_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_fast_charge)
        tile.subtitle = getString(
            when {
                !enabled -> R.string.fast_charge_tile_off
                active   -> R.string.fast_charge_tile_active
                else     -> R.string.fast_charge_tile_standby
            },
        )
        tile.updateTile()
    }

    companion object {
        private const val REFRESH_DELAY_MS = 1_000L
    }
}
