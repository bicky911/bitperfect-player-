package com.bicky911.bitperfectplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Phase 1 shell: proves the Gradle / Compose / usbdac toolchain builds and runs.
 * No audio code yet — the UAC driver screen lands in the next Phase 1 commits
 * (USB device enumeration + permission flow, then playback).
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            App()
        }
    }
}

@Composable
private fun App() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "BitPerfect Player",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = "Phase 1 shell — engine not wired yet",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
