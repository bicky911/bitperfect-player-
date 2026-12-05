package com.bicky911.bitperfectplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bicky911.bitperfectplayer.ui.BitPerfectApp
import com.bicky911.bitperfectplayer.usb.UsbDeviceMonitor

/**
 * Phase 1: USB device screen (enumeration + permission flow).
 * Playback wiring is the next milestone; every Route B playback session
 * will start from the grants this screen collects.
 */
class MainActivity : ComponentActivity() {

    private lateinit var usbMonitor: UsbDeviceMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbMonitor = UsbDeviceMonitor(applicationContext)
        enableEdgeToEdge()
        setContent {
            BitPerfectApp(usbMonitor)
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
}
