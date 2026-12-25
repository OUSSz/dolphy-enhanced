package com.droid.dolphy.network

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.droid.dolphy.DolphyIconButton
import com.droid.dolphy.MaterialBackground
import com.droid.dolphy.MaterialCard
import com.droid.dolphy.R
import com.droid.dolphy.SectionTopBar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Native Wi-Fi scanner screen, promoted from the `wifi_scanner_md3e` plugin
 * example (plugin-examples/wifi_scanner_md3e.dolphyplugin). The scan and
 * discovery logic is the platform WifiManager path the plugin bridge already
 * used; only the presentation is native Jetpack Compose now.
 *
 * Shows the current connection, a network list with SSID, signal strength,
 * security type and band, filter chips, pull-to-refresh / rescan, and a
 * details dialog per network with band, channel and channel width.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiScannerScreen(navController: NavController) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val wifiManager = remember {
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    }
    val locationManager = remember {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    fun requiredWifiPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.NEARBY_WIFI_DEVICES,
                Manifest.permission.CHANGE_WIFI_STATE,
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.CHANGE_WIFI_STATE,
            )
        }
    }

    fun hasWifiPermissions(): Boolean {
        return requiredWifiPermissions().all { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isLocationServicesEnabled(): Boolean {
        val lm = locationManager ?: return false
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    var wifiPermissionsGranted by remember { mutableStateOf(hasWifiPermissions()) }
    var locationServicesEnabled by remember { mutableStateOf(isLocationServicesEnabled()) }
    val wifiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        wifiPermissionsGranted = hasWifiPermissions()
        locationServicesEnabled = isLocationServicesEnabled()
    }

    val networks = remember { mutableStateListOf<WifiNetwork>() }
    var isScanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(WifiNetworkFilter.ALL) }
    var selectedNetwork by remember { mutableStateOf<WifiNetwork?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    val statusScanning = stringResource(R.string.wifi_scanner_status_scanning)
    val statusCached = stringResource(R.string.wifi_scanner_status_cached)
    val statusWifiDisabled = stringResource(R.string.wifi_scanner_wifi_disabled)
    val hiddenNetworkLabel = stringResource(R.string.wifi_scanner_hidden_network)
    val notConnectedLabel = stringResource(R.string.wifi_scanner_not_connected)

    fun connectionSsid(): String? {
        @Suppress("DEPRECATION")
        val raw = runCatching { wifiManager?.connectionInfo?.ssid }.getOrNull() ?: return null
        val normalized = raw.trim().trim('"')
        return normalized.takeIf { it.isNotBlank() && !it.equals("unknown ssid", ignoreCase = true) }
    }

    fun readResults() {
        val activeSsid = connectionSsid()
        val refreshed = runCatching { wifiManager?.scanResults.orEmpty() }
            .getOrElse { emptyList() }
            .map { scan ->
                @Suppress("DEPRECATION")
                WifiNetwork(
                    ssid = scan.SSID?.trim().orEmpty(),
                    bssid = scan.BSSID.orEmpty(),
                    rssi = scan.level,
                    frequencyMhz = scan.frequency,
                    capabilities = scan.capabilities.orEmpty(),
                    channelWidth = if (Build.VERSION.SDK_INT >= 23) scan.channelWidth else -1,
                    isConnected = activeSsid != null && scan.SSID?.trim() == activeSsid,
                )
            }
            .distinctBy { it.bssid.ifBlank { it.ssid } }
        val sorted = sortWifiNetworks(refreshed)
        networks.clear()
        networks.addAll(sorted)
    }

    fun startScan() {
        if (isScanning) return
        if (wifiManager == null) return
        if (!wifiPermissionsGranted || !locationServicesEnabled) return
        if (!wifiManager.isWifiEnabled) {
            status = statusWifiDisabled
            networks.clear()
            return
        }
        isScanning = true
        scanJob?.cancel()
        scanJob = scope.launch {
            val started = runCatching { wifiManager.startScan() }.getOrDefault(false)
            status = if (started) statusScanning else statusCached
            readResults()
            // Scan results arrive asynchronously; re-read once they settle,
            // mirroring the plugin example's delayed finish_scan.
            delay(2500)
            readResults()
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        if (!hasWifiPermissions()) {
            wifiPermissionLauncher.launch(requiredWifiPermissions())
        } else {
            startScan()
        }
    }

    LaunchedEffect(wifiPermissionsGranted) {
        if (wifiPermissionsGranted) startScan()
    }

    val visibleNetworks = filterWifiNetworks(networks, filter)
    val pullState = rememberPullToRefreshState()

    Box(modifier = Modifier.fillMaxSize()) {
        MaterialBackground(accentColor = accent) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SectionTopBar(
                    transparent = true,
                    title = stringResource(R.string.wifi_scanner_title),
                    onBack = { navController.popBackStack() },
                )

                if (!wifiPermissionsGranted) {
                    MaterialCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = accent,
                        cornerRadius = 16.dp,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.wifi_scanner_permission_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(
                                onClick = { wifiPermissionLauncher.launch(requiredWifiPermissions()) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = stringResource(R.string.wifi_scanner_grant_permissions))
                            }
                        }
                    }
                } else {
                    WifiConnectionCard(
                        wifiManager = wifiManager,
                        accent = accent,
                        isScanning = isScanning,
                        status = status,
                        notConnectedLabel = notConnectedLabel,
                        onScan = { startScan() },
                    )

                    if (!locationServicesEnabled) {
                        MaterialCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = accent,
                            cornerRadius = 16.dp,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.wifi_scanner_location_required),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(text = stringResource(R.string.wifi_scanner_enable_location))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WifiFilterChip(
                            label = stringResource(R.string.wifi_scanner_filter_all),
                            selected = filter == WifiNetworkFilter.ALL,
                            onClick = { filter = WifiNetworkFilter.ALL },
                        )
                        WifiFilterChip(
                            label = stringResource(R.string.wifi_scanner_filter_secure),
                            selected = filter == WifiNetworkFilter.SECURE,
                            onClick = { filter = WifiNetworkFilter.SECURE },
                        )
                        WifiFilterChip(
                            label = stringResource(R.string.wifi_scanner_filter_open),
                            selected = filter == WifiNetworkFilter.OPEN,
                            onClick = { filter = WifiNetworkFilter.OPEN },
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        DolphyIconButton(onClick = { startScan() }) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.wifi_scanner_scan),
                                tint = accent,
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.wifi_scanner_found_networks, visibleNetworks.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                    )

                    PullToRefreshBox(
                        isRefreshing = isScanning,
                        onRefresh = { startScan() },
                        state = pullState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (visibleNetworks.isEmpty() && !isScanning) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.WifiOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(42.dp),
                                )
                                Text(
                                    text = stringResource(R.string.wifi_scanner_no_networks),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(R.string.wifi_scanner_no_networks_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 100.dp),
                            ) {
                                items(visibleNetworks, key = { it.bssid.ifBlank { it.ssid } }) { network ->
                                    WifiNetworkRow(
                                        network = network,
                                        accent = accent,
                                        hiddenNetworkLabel = hiddenNetworkLabel,
                                        onClick = { selectedNetwork = network },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedNetwork?.let { network ->
        WifiNetworkDetailsDialog(
            network = network,
            hiddenNetworkLabel = hiddenNetworkLabel,
            onDismiss = { selectedNetwork = null },
        )
    }
}

@Composable
private fun WifiFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

@Composable
private fun WifiConnectionCard(
    wifiManager: WifiManager?,
    accent: androidx.compose.ui.graphics.Color,
    isScanning: Boolean,
    status: String,
    notConnectedLabel: String,
    onScan: () -> Unit,
) {
    @Suppress("DEPRECATION")
    val info = runCatching { wifiManager?.connectionInfo }.getOrNull()
    @Suppress("DEPRECATION")
    val dhcp = runCatching { wifiManager?.dhcpInfo }.getOrNull()
    val ssid = info?.ssid?.trim()?.trim('"')
        .takeIf { !it.isNullOrBlank() && !it.equals("unknown ssid", ignoreCase = true) }
        ?: notConnectedLabel
    val ip = dhcp?.ipAddress?.let { wifiIntToIp(it) }.orEmpty()
    val linkSpeed = info?.linkSpeed ?: 0
    val rssi = info?.rssi ?: 0
    val frequency = if (Build.VERSION.SDK_INT >= 21) info?.frequency ?: 0 else 0
    val bandLabel = wifiBandLabel(wifiBand(frequency))
    val is5GhzSupported = runCatching {
        if (Build.VERSION.SDK_INT >= 21) wifiManager?.is5GHzBandSupported == true else false
    }.getOrDefault(false)

    MaterialCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = accent,
        cornerRadius = 16.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = ssid,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (ip.isNotBlank()) {
                                "$ip · " + stringResource(R.string.wifi_scanner_link_speed, linkSpeed)
                            } else {
                                stringResource(R.string.wifi_scanner_link_speed, linkSpeed)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp,
                        color = accent,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WifiInfoChip(bandLabel)
                WifiInfoChip(stringResource(R.string.wifi_scanner_rssi_dbm, rssi))
                WifiInfoChip(
                    if (is5GhzSupported) {
                        stringResource(R.string.wifi_scanner_5ghz_ready)
                    } else {
                        stringResource(R.string.wifi_scanner_2_4ghz_only)
                    },
                )
            }

            Button(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.wifi_scanner_scan))
            }

            if (status.isNotBlank()) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WifiInfoChip(label: String) {
    Card(
        shape = MaterialTheme.shapes.small,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun WifiNetworkRow(
    network: WifiNetwork,
    accent: androidx.compose.ui.graphics.Color,
    hiddenNetworkLabel: String,
    onClick: () -> Unit,
) {
    MaterialCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        accentColor = if (network.isConnected) accent else accent.copy(alpha = 0.4f),
        cornerRadius = 16.dp,
        contentPadding = 12.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Default.Wifi,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = network.ssid.ifBlank { hiddenNetworkLabel },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    if (network.isConnected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Card(
                            shape = MaterialTheme.shapes.extraSmall,
                            colors = androidx.compose.material3.CardDefaults.cardColors(
                                containerColor = accent.copy(alpha = 0.15f),
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.wifi_scanner_connected),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Text(
                    text = wifiSecurityLabel(network.security) + " · " +
                        wifiBandLabel(network.band) + " · " +
                        stringResource(R.string.wifi_scanner_rssi_dbm, network.rssi),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (network.bssid.isNotBlank()) {
                    Text(
                        text = network.bssid,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearProgressIndicator(
                    progress = { network.signalPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .height(4.dp),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.12f),
                )
            }
            Text(
                text = stringResource(R.string.wifi_scanner_signal_percent, network.signalPercent),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
            )
        }
    }
}

@Composable
private fun WifiNetworkDetailsDialog(
    network: WifiNetwork,
    hiddenNetworkLabel: String,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        MaterialCard(cornerRadius = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = network.ssid.ifBlank { hiddenNetworkLabel },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = network.bssid.ifBlank { stringResource(R.string.wifi_scanner_unknown) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { network.signalPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                )
                Text(
                    text = stringResource(R.string.wifi_scanner_rssi_dbm, network.rssi) + " · " +
                        stringResource(R.string.wifi_scanner_signal_percent, network.signalPercent),
                    style = MaterialTheme.typography.titleMedium,
                )

                WifiDetailRow(
                    label = stringResource(R.string.wifi_scanner_security),
                    value = wifiSecurityLabel(network.security),
                )
                WifiDetailRow(
                    label = stringResource(R.string.wifi_scanner_band),
                    value = wifiBandLabel(network.band),
                )
                WifiDetailRow(
                    label = stringResource(R.string.wifi_scanner_channel),
                    value = if (network.channel == 0) {
                        stringResource(R.string.wifi_scanner_unknown)
                    } else {
                        network.channel.toString()
                    },
                )
                WifiDetailRow(
                    label = stringResource(R.string.wifi_scanner_frequency),
                    value = stringResource(R.string.wifi_scanner_frequency_mhz, network.frequencyMhz),
                )
                WifiDetailRow(
                    label = stringResource(R.string.wifi_scanner_channel_width),
                    value = wifiChannelWidthLabel(network.width),
                )
                WifiDetailRow(
                    label = stringResource(R.string.wifi_scanner_signal),
                    value = stringResource(R.string.wifi_scanner_rssi_dbm, network.rssi),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.wifi_scanner_raw_capabilities),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = network.capabilities.ifBlank {
                            stringResource(R.string.wifi_scanner_no_capabilities)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.wifi_scanner_close))
                }
            }
        }
    }
}

@Composable
private fun WifiDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun wifiSecurityLabel(security: WifiSecurity): String {
    return when (security) {
        WifiSecurity.WPA3 -> stringResource(R.string.wifi_scanner_security_wpa3)
        WifiSecurity.WPA2 -> stringResource(R.string.wifi_scanner_security_wpa2)
        WifiSecurity.WPA -> stringResource(R.string.wifi_scanner_security_wpa)
        WifiSecurity.WEP -> stringResource(R.string.wifi_scanner_security_wep)
        WifiSecurity.ENHANCED_OPEN -> stringResource(R.string.wifi_scanner_security_enhanced_open)
        WifiSecurity.OPEN -> stringResource(R.string.wifi_scanner_security_open)
    }
}

@Composable
private fun wifiBandLabel(band: WifiBand): String {
    return when (band) {
        WifiBand.BAND_2_4_GHZ -> stringResource(R.string.wifi_scanner_band_2_4)
        WifiBand.BAND_5_GHZ -> stringResource(R.string.wifi_scanner_band_5)
        WifiBand.BAND_6_GHZ -> stringResource(R.string.wifi_scanner_band_6)
        WifiBand.UNKNOWN -> stringResource(R.string.wifi_scanner_unknown_band)
    }
}

@Composable
private fun wifiChannelWidthLabel(width: WifiChannelWidth): String {
    return when (width) {
        WifiChannelWidth.WIDTH_20_MHZ -> stringResource(R.string.wifi_scanner_width_20)
        WifiChannelWidth.WIDTH_40_MHZ -> stringResource(R.string.wifi_scanner_width_40)
        WifiChannelWidth.WIDTH_80_MHZ -> stringResource(R.string.wifi_scanner_width_80)
        WifiChannelWidth.WIDTH_160_MHZ -> stringResource(R.string.wifi_scanner_width_160)
        WifiChannelWidth.WIDTH_80_PLUS_80_MHZ -> stringResource(R.string.wifi_scanner_width_80_80)
        WifiChannelWidth.WIDTH_320_MHZ -> stringResource(R.string.wifi_scanner_width_320)
        WifiChannelWidth.UNKNOWN -> stringResource(R.string.wifi_scanner_unknown_width)
    }
}

private fun wifiIntToIp(value: Int): String {
    if (value == 0) return ""
    return "${value and 0xff}.${value shr 8 and 0xff}.${value shr 16 and 0xff}.${value shr 24 and 0xff}"
}
