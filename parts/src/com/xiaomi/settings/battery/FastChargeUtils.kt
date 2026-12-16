/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: The XPerience Project
 * SPDX-License-Identifier: Apache-2.0
 *
 * FastChargeUtils — shared state for the 90W fast-charge toggle.
 *
 * The actual work (stopping mi_thermald, clearing charge_control_limit and
 * raising constant_charge_current) is done by init in response to the
 * vendor.sys.fast_charge_active property, see init.mi_thermald.rc.
 * FastChargeService decides when that property is 1.
 */

package com.xiaomi.settings.battery

import android.content.Context
import android.content.Intent
import android.os.SystemProperties
import android.os.UserHandle
import android.util.Log
import androidx.preference.PreferenceManager

object FastChargeUtils {

    private const val TAG = "FastChargeUtils"

    const val PROP_ACTIVE = "vendor.sys.fast_charge_active"
    const val PREF_ENABLED = "fast_charge_enabled"

    /**
     * Whether the feature is on for a fresh install. It pauses Xiaomi's charge
     * throttling, so it is opt-in; flip this to true to ship it enabled.
     */
    const val DEFAULT_ENABLED = false

    /** Battery temperature (tenths of °C) at which fast charge is switched off. */
    const val CUTOFF_TENTHS_C = 430

    /** Fast charge may resume once the battery cools down to this (tenths of °C). */
    const val RESUME_TENTHS_C = 400

    fun isEnabled(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(PREF_ENABLED, DEFAULT_ENABLED)

    fun setEnabled(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().putBoolean(PREF_ENABLED, enabled).apply()
        notifyService(context)
    }

    fun isActive(): Boolean = SystemProperties.getBoolean(PROP_ACTIVE, false)

    /** Returns true if the property now holds the requested value. */
    fun setActive(active: Boolean): Boolean {
        runCatching { SystemProperties.set(PROP_ACTIVE, if (active) "1" else "0") }
            .onFailure { Log.w(TAG, "Failed to set $PROP_ACTIVE=$active", it) }
        return isActive() == active
    }

    /** Wakes the service so it re-evaluates immediately (preference changed). */
    fun notifyService(context: Context) {
        runCatching {
            context.startServiceAsUser(
                Intent(context, FastChargeService::class.java),
                UserHandle.CURRENT,
            )
        }.onFailure { Log.w(TAG, "Failed to start FastChargeService", it) }
    }
}
