package com.droid.dolphy

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object UsbIrManager {
    private const val TAG = "UsbIrManager"
    private const val ACTION_USB_PERMISSION = "com.droid.dolphy.USB_PERMISSION"
    private const val PREFS_NAME = "dolphy_prefs"
    private const val PREF_DONT_SHOW_POPUP = "dont_show_usb_ir_popup"

    private data class DongleProfile(val name: String, val encoderType: String)

    private val SUPPORTED_DONGLES = mapOf(
        (0x10C4 to 0x8468) to DongleProfile("ZaZa Remote / Tiqiaa / Tview", "legacy_bulk_st"),
        (0x045E to 0x8468) to DongleProfile("ZaZa Remote / Tiqiaa / Tview", "legacy_bulk_st"),
        (0x045C to 0x0130) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0131) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0132) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0133) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0134) to DongleProfile("Ocrustar / ElkSmart", "elksmart_bulk"),
        (0x045C to 0x014A) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0184) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0189) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x018F) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0195) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x02AA) to DongleProfile("ElkSmart Old Model", "elksmart_bulk")
    )

    private var appContext: Context? = null
    private var usbManager: UsbManager? = null
    private var prefs: SharedPreferences? = null

    private var activeDevice: UsbDevice? = null
    private var activeConnection: UsbDeviceConnection? = null
    private var activeInterface: UsbInterface? = null
    private var outEndpoint: UsbEndpoint? = null
    private var inEndpoint: UsbEndpoint? = null
    private var activeProfile: DongleProfile? = null

    private val legacyEncoder = LegacyBulkStEncoder()
    private val elkSmartEncoder = ElkSmartBulkEncoder()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName

    private val _showPopup = MutableStateFlow(false)
    val showPopup: StateFlow<Boolean> = _showPopup

    private var isInitialized = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    if (device != null) {
                        if (isSupported(device)) {
                            checkDevice(device)
                        } else {
                            Log.i(
                                TAG,
                                "USB device attached but not a supported IR adapter: vid=0x${Integer.toHexString(device.vendorId)} pid=0x${Integer.toHexString(device.productId)}"
                            )
                        }
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    if (device != null && device.deviceName == activeDevice?.deviceName) {
                        releaseUsb()
                    }
                }
                ACTION_USB_PERMISSION -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (device != null && granted) {
                        openDevice(device)
                    } else if (device != null) {
                        Log.w(
                            TAG,
                            "USB permission denied for vid=0x${Integer.toHexString(device.vendorId)} pid=0x${Integer.toHexString(device.productId)}"
                        )
                    }
                }
            }
        }
    }

    fun init(context: Context) {
        if (isInitialized) return
        val app = context.applicationContext
        appContext = app
        usbManager = app.getSystemService(Context.USB_SERVICE) as? UsbManager
        prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(usbReceiver, filter)
        }

        isInitialized = true
        scanDevices()
    }

    fun scanDevices() {
        val manager = usbManager ?: return
        val deviceList = manager.deviceList ?: return
        for (device in deviceList.values) {
            if (isSupported(device)) {
                checkDevice(device)
                return
            }
        }
    }

    internal fun isSupportedId(vendorId: Int, productId: Int): Boolean {
        return SUPPORTED_DONGLES.containsKey(vendorId to productId)
    }

    fun isSupported(device: UsbDevice): Boolean {
        return isSupportedId(device.vendorId, device.productId)
    }

    fun dismissPopup(dontShowAgain: Boolean = false) {
        if (dontShowAgain) {
            prefs?.edit()?.putBoolean(PREF_DONT_SHOW_POPUP, true)?.apply()
        }
        _showPopup.value = false
    }

    private fun checkDevice(device: UsbDevice) {
        val manager = usbManager ?: return
        if (manager.hasPermission(device)) {
            openDevice(device)
        } else {
            requestPermission(device)
        }
    }

    private fun requestPermission(device: UsbDevice) {
        val context = appContext ?: return
        val manager = usbManager ?: return
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(context.packageName)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, 0, intent, flags)
        manager.requestPermission(device, pi)
    }

    @Synchronized
    private fun openDevice(device: UsbDevice) {
        val manager = usbManager ?: return
        val profile = SUPPORTED_DONGLES[device.vendorId to device.productId] ?: return

        // Release any previous session before claiming a new device.
        if (activeDevice != null) {
            releaseUsb()
        }

        var chosenInterface: UsbInterface? = null
        var chosenOut: UsbEndpoint? = null
        var chosenIn: UsbEndpoint? = null

        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            val pair = findEndpointPair(intf)
            if (pair != null) {
                chosenInterface = intf
                chosenOut = pair.first
                chosenIn = pair.second
                break
            }
        }

        if (chosenInterface == null || chosenOut == null || chosenIn == null) {
            Log.e(TAG, "Supported dongle has no paired endpoints: ${device.deviceName}")
            return
        }

        val conn = manager.openDevice(device) ?: return
        if (!conn.claimInterface(chosenInterface, true)) {
            conn.close()
            return
        }

        val handshakeOk = if (profile.encoderType == "elksmart_bulk") {
            elkSmartEncoder.openHandshake(conn, chosenIn, chosenOut)
        } else {
            legacyEncoder.openHandshake(conn, chosenIn, chosenOut)
        }

        if (!handshakeOk && profile.encoderType == "elksmart_bulk") {
            try { conn.releaseInterface(chosenInterface) } catch (_: Exception) {}
            conn.close()
            return
        }

        activeDevice = device
        activeConnection = conn
        activeInterface = chosenInterface
        outEndpoint = chosenOut
        inEndpoint = chosenIn
        activeProfile = profile

        _isConnected.value = true
        _connectedDeviceName.value = profile.name

        val dontShow = prefs?.getBoolean(PREF_DONT_SHOW_POPUP, false) ?: false
        if (!dontShow) {
            _showPopup.value = true
        }
        Log.i(TAG, "USB IR module connected: ${profile.name}")
    }

    @Synchronized
    private fun releaseUsb() {
        try {
            activeInterface?.let { activeConnection?.releaseInterface(it) }
            activeConnection?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing USB", e)
        } finally {
            activeDevice = null
            activeConnection = null
            activeInterface = null
            outEndpoint = null
            inEndpoint = null
            activeProfile = null
            _isConnected.value = false
            _connectedDeviceName.value = null
            _showPopup.value = false
        }
    }

    private fun findEndpointPair(intf: UsbInterface): Pair<UsbEndpoint, UsbEndpoint>? {
        val outEps = mutableMapOf<Int, UsbEndpoint>()
        val inEps = mutableMapOf<Int, UsbEndpoint>()
        for (i in 0 until intf.endpointCount) {
            val ep = intf.getEndpoint(i)
            val num = ep.address and 0x0F
            if (ep.direction == UsbConstants.USB_DIR_OUT) {
                outEps[num] = ep
            } else if (ep.direction == UsbConstants.USB_DIR_IN) {
                inEps[num] = ep
            }
        }
        val pair = chooseEndpointPairNumbers(outEps.keys.toList(), inEps.keys.toList()) ?: return null
        val out = outEps[pair.first] ?: return null
        val input = inEps[pair.second] ?: return null
        return Pair(out, input)
    }

    @Synchronized
    fun transmit(frequency: Int, pattern: IntArray): Boolean {
        if (!_isConnected.value || activeConnection == null || outEndpoint == null) return false
        val profile = activeProfile ?: return false
        val conn = activeConnection ?: return false
        val outEp = outEndpoint ?: return false

        val frames = if (profile.encoderType == "elksmart_bulk") {
            elkSmartEncoder.encode(frequency, pattern)
        } else {
            legacyEncoder.encode(frequency, pattern)
        } ?: return false

        try {
            for (frame in frames) {
                val sent = conn.bulkTransfer(outEp, frame, frame.size, 400)
                if (sent <= 0) return false
            }
            val delayMs = if (profile.encoderType == "elksmart_bulk") {
                elkSmartEncoder.postTransmitDelayMs(pattern)
            } else {
                legacyEncoder.postTransmitDelayMs(pattern)
            }
            if (delayMs > 0) {
                Thread.sleep(delayMs.toLong())
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error transmitting over USB", e)
            releaseUsb()
            return false
        }
    }
}
