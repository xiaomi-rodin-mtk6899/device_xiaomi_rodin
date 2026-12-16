/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: The XPerience Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.battery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiaomi.settings.R
import kotlinx.coroutines.delay

/** Switch for the 90W fast-charge mode, with a thermal warning and live "active" state. */
@Composable
fun FastChargeCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(FastChargeUtils.isEnabled(context)) }
    var active by remember { mutableStateOf(FastChargeUtils.isActive()) }

    LaunchedEffect(Unit) {
        while (true) {
            active = FastChargeUtils.isActive()
            delay(2_000)
        }
    }

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text  = stringResource(R.string.fast_charge_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text  = stringResource(
                            if (active) R.string.fast_charge_active
                            else R.string.fast_charge_summary,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked         = enabled,
                    onCheckedChange = { value ->
                        enabled = value
                        FastChargeUtils.setEnabled(context, value)
                    },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text  = stringResource(R.string.fast_charge_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
