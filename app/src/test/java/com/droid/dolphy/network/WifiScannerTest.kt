package com.droid.dolphy.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiScannerTest {

    @Test
    fun `SAE capabilities map to WPA3`() {
        assertEquals(WifiSecurity.WPA3, wifiSecurity("[WPA2-PSK-CCMP][RSN-PSK-CCMP][SAE]"))
    }

    @Test
    fun `OWE capabilities map to Enhanced Open`() {
        assertEquals(WifiSecurity.ENHANCED_OPEN, wifiSecurity("[OWE]"))
    }

    @Test
    fun `RSN capabilities map to WPA2`() {
        assertEquals(WifiSecurity.WPA2, wifiSecurity("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]"))
    }

    @Test
    fun `WPA without WPA2 maps to WPA`() {
        assertEquals(WifiSecurity.WPA, wifiSecurity("[WPA-PSK-TKIP][ESS]"))
    }

    @Test
    fun `WEP capabilities map to WEP`() {
        assertEquals(WifiSecurity.WEP, wifiSecurity("[WEP][ESS]"))
    }

    @Test
    fun `empty capabilities map to Open`() {
        assertEquals(WifiSecurity.OPEN, wifiSecurity("[ESS]"))
        assertEquals(WifiSecurity.OPEN, wifiSecurity(""))
    }

    @Test
    fun `security check is case-insensitive`() {
        assertEquals(WifiSecurity.WPA3, wifiSecurity("[sae]"))
    }

    @Test
    fun `2_4 GHz band from 2412 MHz`() {
        assertEquals(WifiBand.BAND_2_4_GHZ, wifiBand(2412))
        assertEquals(WifiBand.BAND_2_4_GHZ, wifiBand(2484))
    }

    @Test
    fun `5 GHz band from 5180 MHz`() {
        assertEquals(WifiBand.BAND_5_GHZ, wifiBand(5180))
    }

    @Test
    fun `6 GHz band from 5955 MHz`() {
        assertEquals(WifiBand.BAND_6_GHZ, wifiBand(5955))
    }

    @Test
    fun `unknown frequency maps to unknown band`() {
        assertEquals(WifiBand.UNKNOWN, wifiBand(0))
        assertEquals(WifiBand.UNKNOWN, wifiBand(900))
    }

    @Test
    fun `channel derived from 2_4 GHz frequencies`() {
        assertEquals(1, wifiChannel(2412))
        assertEquals(6, wifiChannel(2437))
        assertEquals(11, wifiChannel(2462))
        assertEquals(14, wifiChannel(2484))
    }

    @Test
    fun `channel derived from 5 GHz frequencies`() {
        assertEquals(36, wifiChannel(5180))
        assertEquals(44, wifiChannel(5220))
        assertEquals(149, wifiChannel(5745))
    }

    @Test
    fun `channel derived from 6 GHz frequencies`() {
        assertEquals(1, wifiChannel(5955))
        assertEquals(5, wifiChannel(5975))
    }

    @Test
    fun `unknown frequency maps to channel 0`() {
        assertEquals(0, wifiChannel(0))
        assertEquals(0, wifiChannel(900))
    }

    @Test
    fun `channel width constants map to widths`() {
        assertEquals(WifiChannelWidth.WIDTH_20_MHZ, wifiChannelWidth(0))
        assertEquals(WifiChannelWidth.WIDTH_40_MHZ, wifiChannelWidth(1))
        assertEquals(WifiChannelWidth.WIDTH_80_MHZ, wifiChannelWidth(2))
        assertEquals(WifiChannelWidth.WIDTH_160_MHZ, wifiChannelWidth(3))
        assertEquals(WifiChannelWidth.WIDTH_80_PLUS_80_MHZ, wifiChannelWidth(4))
        assertEquals(WifiChannelWidth.WIDTH_320_MHZ, wifiChannelWidth(5))
    }

    @Test
    fun `unknown channel width maps to unknown`() {
        assertEquals(WifiChannelWidth.UNKNOWN, wifiChannelWidth(-1))
        assertEquals(WifiChannelWidth.UNKNOWN, wifiChannelWidth(99))
    }

    @Test
    fun `signal percent clamps to 0-100`() {
        assertEquals(100, wifiSignalPercent(-30))
        assertEquals(100, wifiSignalPercent(-45))
        assertEquals(0, wifiSignalPercent(-100))
        assertEquals(0, wifiSignalPercent(-127))
        assertEquals(81, wifiSignalPercent(-55))
    }

    @Test
    fun `open filter keeps only open networks`() {
        val networks = listOf(
            WifiNetwork("Home", "aa:bb:cc:dd:ee:01", -50, 2412, "[WPA2-PSK-CCMP]", 0),
            WifiNetwork("Cafe", "aa:bb:cc:dd:ee:02", -70, 5180, "[ESS]", 1),
        )
        val open = filterWifiNetworks(networks, WifiNetworkFilter.OPEN)
        assertEquals(listOf("Cafe"), open.map { it.ssid })
        val secure = filterWifiNetworks(networks, WifiNetworkFilter.SECURE)
        assertEquals(listOf("Home"), secure.map { it.ssid })
        assertEquals(2, filterWifiNetworks(networks, WifiNetworkFilter.ALL).size)
    }

    @Test
    fun `sorting puts connected first then strongest signal`() {
        val networks = listOf(
            WifiNetwork("Weak", "aa:bb:cc:dd:ee:01", -80, 2412, "[ESS]", 0),
            WifiNetwork("Strong", "aa:bb:cc:dd:ee:02", -40, 5180, "[WPA2-PSK-CCMP]", 1),
            WifiNetwork("Connected", "aa:bb:cc:dd:ee:03", -70, 2412, "[WPA2-PSK-CCMP]", 0, isConnected = true),
        )
        val sorted = sortWifiNetworks(networks)
        assertEquals(listOf("Connected", "Strong", "Weak"), sorted.map { it.ssid })
    }

    @Test
    fun `network derives security band channel width and signal`() {
        val network = WifiNetwork("Home", "aa:bb:cc:dd:ee:01", -55, 5180, "[WPA2-PSK-CCMP][RSN-PSK-CCMP]", 2)
        assertEquals(WifiSecurity.WPA2, network.security)
        assertEquals(WifiBand.BAND_5_GHZ, network.band)
        assertEquals(36, network.channel)
        assertEquals(WifiChannelWidth.WIDTH_80_MHZ, network.width)
        assertEquals(81, network.signalPercent)
        assertTrue(network.ssid.isNotBlank())
    }
}
