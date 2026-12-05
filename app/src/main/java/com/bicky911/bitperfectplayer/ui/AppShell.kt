package com.bicky911.bitperfectplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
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
import com.bicky911.bitperfectplayer.player.DacPlaybackEngine
import com.bicky911.bitperfectplayer.usb.UsbDeviceMonitor

/**
 * App shell: the USB monitor lives here so its receivers outlive tab
 * switches, and the bottom bar picks between the three Phase 1 surfaces —
 * devices (where grants are collected), the library (scan + track picker)
 * and the player that sends WAV files straight over the DAC's own USB
 * audio interface.
 */
@Composable
fun BitPerfectApp(monitor: UsbDeviceMonitor, engine: DacPlaybackEngine) {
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
                    icon = { Icon(Icons.Filled.Build, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_devices)) },
                )
                NavigationBarItem(
                    selected = tab == PlayerTab.LIBRARY,
                    onClick = { tab = PlayerTab.LIBRARY },
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_library)) },
                )
                NavigationBarItem(
                    selected = tab == PlayerTab.PLAYER,
                    onClick = { tab = PlayerTab.PLAYER },
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_player)) },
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
                PlayerTab.LIBRARY -> LibraryScreen(
                    onPlayTrack = { track ->
                        engine.play(track)
                        tab = PlayerTab.PLAYER
                    },
                )
                PlayerTab.PLAYER -> PlayerScreen(engine)
            }
        }
    }
}

private enum class PlayerTab { DEVICES, LIBRARY, PLAYER }
