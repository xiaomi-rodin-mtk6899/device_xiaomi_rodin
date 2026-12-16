/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: The XPerience Project
 * SPDX-License-Identifier: Apache-2.0
 *
 * FastChargeService — supervises the 90W fast-charge mode.
 *
 * While the cable is plugged in, the feature is enabled and the battery is
 * cool enough, it sets vendor.sys.fast_charge_active=1 (init then stops
 * mi_thermald and lifts the charge limit). It clears the property again when:
 *   • the cable is removed,
 *   • the user turns the feature off, or
 *   • the battery reaches CUTOFF_TENTHS_C (43.0 °C).
 * After a temperature cutoff it stays off until the battery is back at or
 * below RESUME_TENTHS_C so mi_thermald is not started and stopped repeatedly.
 *
 * Unlike ThermalService this keeps running with the screen off: with
 * mi_thermald stopped nothing else would watch the temperature, so a short
 * partial wake lock (renewed every poll) keeps the loop alive while active.
 * If the battery temperature cannot be read it is treated as too hot.
 */

package com.xiaomi.settings.battery

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.util.Log

class FastChargeService : Service() {

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var wakeLock: PowerManager.WakeLock

    /** Set after a temperature cutoff; cleared on unplug or once the battery cools down. */
    private var tripped = false

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post { evaluate() }
        }
    }

    private val poll = Runnable { evaluate() }

    @Suppress("UnspecifiedRegisterReceiverFlag")
    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("FastCharge").also { it.start() }
        handler = Handler(thread.looper)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XiaomiParts:FastCharge")
            .also { it.setReferenceCounted(false) }

        registerReceiver(
            powerReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            },
        )
        handler.post { evaluate() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.post { evaluate() }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        // Never leave mi_thermald stopped behind our back.
        FastChargeUtils.setActive(false)
        if (wakeLock.isHeld) wakeLock.release()
        runCatching { unregisterReceiver(powerReceiver) }
        thread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun evaluate() {
        val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val tempTenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, TEMP_UNKNOWN)
            ?: TEMP_UNKNOWN
        val tempKnown = tempTenths != TEMP_UNKNOWN
        val tooHot = !tempKnown || tempTenths >= FastChargeUtils.CUTOFF_TENTHS_C

        val enabled = FastChargeUtils.isEnabled(this)
        val active = FastChargeUtils.isActive()

        if (!plugged) {
            tripped = false
        } else if (tripped && tempKnown && tempTenths <= FastChargeUtils.RESUME_TENTHS_C) {
            tripped = false
        }

        val shouldRun = plugged && enabled && !tooHot && !tripped

        if (active && !shouldRun) {
            if (plugged && enabled && tooHot) {
                tripped = true
                Log.i(TAG, "Battery at ${tempTenths / 10.0} °C, leaving fast charge")
            }
            if (!FastChargeUtils.setActive(false)) {
                Log.e(TAG, "Could not clear ${FastChargeUtils.PROP_ACTIVE}")
            }
        } else if (!active && shouldRun) {
            if (FastChargeUtils.setActive(true)) {
                Log.i(TAG, "Fast charge on (battery ${tempTenths / 10.0} °C)")
            } else {
                Log.e(TAG, "Could not set ${FastChargeUtils.PROP_ACTIVE}")
            }
        }

        handler.removeCallbacks(poll)
        val nowActive = FastChargeUtils.isActive()
        if (nowActive) {
            // Renewed on every poll, so it expires on its own if we die.
            wakeLock.acquire(WAKE_LOCK_MS)
        } else if (wakeLock.isHeld) {
            wakeLock.release()
        }
        // Keep polling while active, and while waiting to cool down after a cutoff.
        if (nowActive || (tripped && plugged)) {
            handler.postDelayed(poll, POLL_INTERVAL_MS)
        }
    }

    companion object {
        private const val TAG = "FastChargeService"
        private const val TEMP_UNKNOWN = Int.MIN_VALUE
        private const val POLL_INTERVAL_MS = 5_000L
        private const val WAKE_LOCK_MS = 15_000L
    }
}
