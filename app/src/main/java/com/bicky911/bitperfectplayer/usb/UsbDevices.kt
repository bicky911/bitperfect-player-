package com.bicky911.bitperfectplayer.usb

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager

/** USB AV class (audio+video composite) - 0x10; absent from UsbConstants
 * at this SDK level, so declared here for the interface-class scan. */
private const val USB_CLASS_AUDIO_VIDEO = 0x10

/**
 * Snapshot of one attached USB device as shown on the device screen.
 *
 * [id] ("3654:5678"-style vid:pid) is the key the quirk database will use,
 * so the UI shows it exactly as it will appear in COMPATIBILITY.md rows.
 */
data class UsbDeviceSummary(
    val device: UsbDevice,
    val label: String?,
    val vendorId: Int,
    val productId: Int,
    val interfaceCount: Int,
    val audioInterfaces: Int,
    val hidInterfaces: Int,
    val hasPermission: Boolean,
) {
    val hasAudioInterface: Boolean get() = audioInterfaces > 0
    val hasHidInterface: Boolean get() = hidInterfaces > 0

    /** lsusb-style lowercase-hex vid:pid — the future quirk-DB key. */
    val id: String get() = String.format("%04x:%04x", vendorId, productId)

    /** Stable Compose list key (vid:pid + kernel device id). */
    val key: String get() = "$id#${device.deviceId}"
}

fun usbManager(context: Context): UsbManager =
    context.getSystemService(Context.USB_SERVICE) as UsbManager

/** Enumerates all attached USB devices, audio devices first. */
fun enumerateUsbDevices(context: Context): List<UsbDeviceSummary> {
    val manager = usbManager(context)
    return manager.deviceList.values
        .map { device -> manager.summarize(device) }
        .sortedWith(
            compareByDescending<UsbDeviceSummary> { it.hasAudioInterface }
                .thenBy { it.id },
        )
}

private fun UsbManager.summarize(device: UsbDevice): UsbDeviceSummary {
    var audio = 0
    var hid = 0
    for (index in 0 until device.interfaceCount) {
        when (device.getInterface(index).interfaceClass) {
            // UAC1/UAC2/UAC3 use class 0x01; newer AV-class devices use 0x10.
            UsbConstants.USB_CLASS_AUDIO,
            USB_CLASS_AUDIO_VIDEO -> audio++
            // HID interfaces carry volume/playback controls on many dongles.
            UsbConstants.USB_CLASS_HID -> hid++
        }
    }
    return UsbDeviceSummary(
        device = device,
        label = device.productName ?: device.manufacturerName,
        vendorId = device.vendorId,
        productId = device.productId,
        interfaceCount = device.interfaceCount,
        audioInterfaces = audio,
        hidInterfaces = hid,
        hasPermission = hasPermission(device),
    )
}
