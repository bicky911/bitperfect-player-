package com.bicky911.bitperfectplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bicky911.bitperfectplayer.R
import com.bicky911.bitperfectplayer.usb.UsbDeviceMonitor

/**
 * App shell: the USB monitor lives here so its receivers outlive tab
 * switches, and a bottom bar picks between the two Phase 1 surfaces —
 * the device screen where grants are collected, and the library that the
 * PCM playback milestone will consume.
 */
@Composable
fun BitPerfectApp(monitor: UsbDeviceMonitor) {
    var tab by rememberSaveable { mutableStateOf(PlayerTab.LIBRARY) }

    DisposableEffect(monitor) {
        monitor.start()
        onDispose { monitor.stop() }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == PlayerTab.DEVICES,
                    onClick = { tab = PlayerTab.DEVICES },
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_devices)) },
                )
                NavigationBarItem(
                    selected = tab == PlayerTab.LIBRARY,
                    onClick = { tab = PlayerTab.LIBRARY },
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_library)) },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (tab) {
                PlayerTab.DEVICES -> DevicesScreen(monitor)
                PlayerTab.LIBRARY -> LibraryScreen()
            }
        }
    }
}

private enum class PlayerTab { DEVICES, LIBRARY }
