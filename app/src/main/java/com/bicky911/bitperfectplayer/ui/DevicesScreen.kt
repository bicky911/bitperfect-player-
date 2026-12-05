package com.bicky911.bitperfectplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bicky911.bitperfectplayer.R
import com.bicky911.bitperfectplayer.usb.UsbDeviceMonitor
import com.bicky911.bitperfectplayer.usb.UsbDeviceSummary

/**
 * Phase 1 device screen: live USB bus view + permission flow. This is where
 * the user grants the app access to a DAC — the gate every later Route B
 * playback passes through. Honest by design: shows exactly what the bus
 * reports, including "not an audio device" for non-UAC hardware.
 */
@Composable
fun BitPerfectApp(monitor: UsbDeviceMonitor) {
    val devices by monitor.devices

    DisposableEffect(monitor) {
        monitor.start()
        onDispose { monitor.stop() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.devices_header),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.devices_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (devices.isEmpty()) {
            Text(
                text = stringResource(R.string.no_devices),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(devices, key = { it.key }) { summary ->
                    DeviceCard(summary) { monitor.requestPermission(summary) }
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    summary: UsbDeviceSummary,
    onRequestPermission: (UsbDeviceSummary) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = summary.label ?: stringResource(R.string.unknown_device),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = summary.id + " · " + pluralStringResource(
                    R.plurals.interface_count,
                    summary.interfaceCount,
                    summary.interfaceCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = deviceTags(summary),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary.hasPermission) {
                Text(
                    text = stringResource(R.string.access_granted),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Button(onClick = { onRequestPermission(summary) }) {
                    Text(stringResource(R.string.grant_access))
                }
            }
        }
    }
}

@Composable
private fun deviceTags(summary: UsbDeviceSummary): String {
    val tags = listOfNotNull(
        if (summary.hasAudioInterface) stringResource(R.string.tag_usb_audio) else null,
        if (summary.hasHidInterface) stringResource(R.string.tag_hid_volume) else null,
        if (!summary.hasAudioInterface) stringResource(R.string.tag_not_audio) else null,
    )
    return tags.joinToString(" · ")
}
