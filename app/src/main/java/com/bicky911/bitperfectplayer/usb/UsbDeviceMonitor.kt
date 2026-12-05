package com.bicky911.bitperfectplayer.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf

/**
 * Observes the USB bus for the device screen: refreshes the device list on
 * attach / detach / permission changes and issues per-device permission
 * requests. Every event funnels into a full re-enumeration — the list is
 * tiny, and this guarantees UI and bus state never drift apart.
 */
class UsbDeviceMonitor(private val context: Context) {

    private val _devices = mutableStateOf<List<UsbDeviceSummary>>(emptyList())
    val devices: State<List<UsbDeviceSummary>> = _devices

    private var receiver: BroadcastReceiver? = null

    /** Registers receivers and performs the first enumeration. Idempotent. */
    fun start() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, event: Intent?) {
                // Attach/detach and the permission-result broadcast all end in
                // a re-enumeration; grant state is re-read from UsbManager, so
                // we never trust intent extras over the system's own view.
                when (event?.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED,
                    UsbManager.ACTION_USB_DEVICE_DETACHED,
                    ACTION_USB_PERMISSION -> refresh()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        // The permission broadcast targets this app only, so the receiver is
        // not exported. Attach/detach are system broadcasts and arrive either way.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(r, filter)
        }
        receiver = r
        refresh()
    }

    fun stop() {
        receiver?.let { context.unregisterReceiver(it) }
        receiver = null
    }

    /** Re-enumerates the bus and publishes a fresh snapshot. */
    fun refresh() {
        _devices.value = enumerateUsbDevices(context)
    }

    /** Opens the system dialog asking the user for access to [summary.device]. */
    fun requestPermission(summary: UsbDeviceSummary) {
        val manager = usbManager(context)
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            // Explicit package: the broadcast cannot be hijacked by another app.
            setPackage(context.packageName)
        }
        // The system writes result extras into the PendingIntent, so it must
        // be mutable on S+; the flag is ignored on older platforms.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            summary.device.deviceId,
            intent,
            flags,
        )
        manager.requestPermission(summary.device, pendingIntent)
    }

    companion object {
        private const val ACTION_USB_PERMISSION =
            "com.bicky911.bitperfectplayer.USB_PERMISSION"
    }
}
