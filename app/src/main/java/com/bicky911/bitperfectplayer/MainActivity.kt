package com.bicky911.bitperfectplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bicky911.bitperfectplayer.player.DacPlaybackEngine
import com.bicky911.bitperfectplayer.ui.BitPerfectApp
import com.bicky911.bitperfectplayer.usb.UsbDeviceMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Phase 1: USB devices (grants), the library scan, and PCM playback over
 * the usbdac direct path. The engine's flows collect on the activity scope;
 * the engine owns its io executor and writer thread, and releases the DAC
 * in onDestroy — Android gets the device back exactly as it found it.
 */
class MainActivity : ComponentActivity() {

    private lateinit var usbMonitor: UsbDeviceMonitor
    private lateinit var engine: DacPlaybackEngine
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbMonitor = UsbDeviceMonitor(applicationContext)
        engine = DacPlaybackEngine(applicationContext, scope)
        enableEdgeToEdge()
        setContent {
            BitPerfectApp(usbMonitor, engine)
        }
    }

    override fun onResume() {
        super.onResume()
        // Covers permission changes made outside the app (revocation in system
        // settings) and attach events that raced the broadcast receiver.
        if (::usbMonitor.isInitialized) {
            usbMonitor.refresh()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        if (::engine.isInitialized) {
            engine.close()
        }
        super.onDestroy()
    }
}
