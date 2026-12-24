package com.droid.dolphy.network

/**
 * Pure Wi-Fi scan helpers for the native Wi-Fi scanner screen.
 *
 * Mirrors the derivation logic of the `wifi_scanner_md3e` plugin example
 * (plugin-examples/wifi_scanner_md3e.dolphyplugin) so the native screen shows
 * the same security, band, channel and channel-width detail. These functions
 * only take primitives, so they are unit-tested without Android dependencies.
 */

enum class WifiSecurity {
    OPEN,
    WEP,
    WPA,
    WPA2,
    WPA3,
    ENHANCED_OPEN,
}

enum class WifiBand {
    BAND_2_4_GHZ,
    BAND_5_GHZ,
    BAND_6_GHZ,
    UNKNOWN,
}

enum class WifiChannelWidth {
    WIDTH_20_MHZ,
    WIDTH_40_MHZ,
    WIDTH_80_MHZ,
    WIDTH_160_MHZ,
    WIDTH_80_PLUS_80_MHZ,
    WIDTH_320_MHZ,
    UNKNOWN,
}

enum class WifiNetworkFilter {
    ALL,
    SECURE,
    OPEN,
}

data class WifiNetwork(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val capabilities: String,
    val channelWidth: Int,
    val isConnected: Boolean = false,
) {
    val security: WifiSecurity get() = wifiSecurity(capabilities)
    val band: WifiBand get() = wifiBand(frequencyMhz)
    val channel: Int get() = wifiChannel(frequencyMhz)
    val width: WifiChannelWidth get() = wifiChannelWidth(channelWidth)
    val signalPercent: Int get() = wifiSignalPercent(rssi)
}

/** Derives the security type from a scan result's capabilities string. */
fun wifiSecurity(capabilities: String): WifiSecurity {
    val value = capabilities.uppercase()
    return when {
        "SAE" in value -> WifiSecurity.WPA3
        "OWE" in value -> WifiSecurity.ENHANCED_OPEN
        "WPA2" in value || "RSN" in value -> WifiSecurity.WPA2
        "WPA" in value -> WifiSecurity.WPA
        "WEP" in value -> WifiSecurity.WEP
        else -> WifiSecurity.OPEN
    }
}

/** Derives the band from the centre frequency in MHz. */
fun wifiBand(frequencyMhz: Int): WifiBand {
    return when (frequencyMhz) {
        in 5925..7125 -> WifiBand.BAND_6_GHZ
        in 4900..5900 -> WifiBand.BAND_5_GHZ
        in 2400..2500 -> WifiBand.BAND_2_4_GHZ
        else -> WifiBand.UNKNOWN
    }
}

/**
 * Derives the Wi-Fi channel number from the centre frequency in MHz.
 * Returns 0 when the frequency does not map to a known channel.
 */
fun wifiChannel(frequencyMhz: Int): Int {
    return when {
        frequencyMhz == 2484 -> 14
        frequencyMhz in 2412..2472 -> (frequencyMhz - 2407) / 5
        frequencyMhz in 5000..5900 -> (frequencyMhz - 5000) / 5
        frequencyMhz in 5955..7115 -> (frequencyMhz - 5950) / 5
        else -> 0
    }
}

/**
 * Maps the [android.net.wifi.ScanResult.channelWidth] constant to a width.
 * Unknown or negative values map to [WifiChannelWidth.UNKNOWN].
 */
fun wifiChannelWidth(channelWidth: Int): WifiChannelWidth {
    return when (channelWidth) {
        0 -> WifiChannelWidth.WIDTH_20_MHZ
        1 -> WifiChannelWidth.WIDTH_40_MHZ
        2 -> WifiChannelWidth.WIDTH_80_MHZ
        3 -> WifiChannelWidth.WIDTH_160_MHZ
        4 -> WifiChannelWidth.WIDTH_80_PLUS_80_MHZ
        5 -> WifiChannelWidth.WIDTH_320_MHZ
        else -> WifiChannelWidth.UNKNOWN
    }
}

/** Maps an RSSI in dBm to a 0-100 signal percentage. */
fun wifiSignalPercent(rssi: Int): Int {
    return ((rssi + 100) * 100.0 / 55.0).toInt().coerceIn(0, 100)
}

/** Applies an [WifiNetworkFilter] to a list of scanned networks. */
fun filterWifiNetworks(networks: List<WifiNetwork>, filter: WifiNetworkFilter): List<WifiNetwork> {
    return when (filter) {
        WifiNetworkFilter.ALL -> networks
        WifiNetworkFilter.OPEN -> networks.filter { it.security == WifiSecurity.OPEN }
        WifiNetworkFilter.SECURE -> networks.filter { it.security != WifiSecurity.OPEN }
    }
}

/**
 * Sorts networks the way the scanner lists them: the connected network first,
 * then strongest signal, then SSID alphabetically.
 */
fun sortWifiNetworks(networks: List<WifiNetwork>): List<WifiNetwork> {
    return networks.sortedWith(
        compareByDescending<WifiNetwork> { it.isConnected }
            .thenByDescending { it.rssi }
            .thenBy { it.ssid.lowercase() },
    )
}
