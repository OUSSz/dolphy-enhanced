package com.droid.dolphy.bluetooth.audio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.droid.dolphy.AccentButton
import com.droid.dolphy.MaterialBackground
import com.droid.dolphy.MaterialCard
import com.droid.dolphy.R
import com.droid.dolphy.SectionTopBar
import kotlinx.coroutines.delay

@Composable
fun LiveListenScreen(navController: NavController) {
    val context = LocalContext.current
    val engine = remember { LiveListenEngine(context) }

    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    } else {
        arrayOf(Manifest.permission.RECORD_AUDIO)
    }

    fun hasPermissions(): Boolean {
        return permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasPermission by remember { mutableStateOf(hasPermissions()) }
    var isListening by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(0.8f) }
    var gain by remember { mutableFloatStateOf(1.0f) }
    var level by remember { mutableFloatStateOf(0f) }
    var deviceName by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermission = result.values.all { it }
        if (hasPermission) {
            deviceName = engine.getA2dpDeviceName()
        }
    }

    LaunchedEffect(Unit) {
        engine.onLevel = { level = it }
        engine.onError = { errorMessage = it }
    }

    LaunchedEffect(Unit) {
        while (true) {
            deviceName = engine.getA2dpDeviceName()
            delay(2000)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine.release()
        }
    }

    fun startListening() {
        if (!hasPermission) {
            permissionLauncher.launch(permissions)
            return
        }
        deviceName = engine.getA2dpDeviceName()
        if (deviceName == null) return
        errorMessage = null
        engine.micGain = gain
        engine.outputVolume = volume
        if (engine.start()) {
            isListening = true
        }
    }

    fun stopListening() {
        engine.stop()
        isListening = false
        level = 0f
    }

    val accentColor = MaterialTheme.colorScheme.primary

    MaterialBackground(accentColor = accentColor) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                SectionTopBar(
                    title = stringResource(R.string.live_listen_title),
                    onBack = { navController.popBackStack() },
                    transparent = true
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                MaterialCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Headphones,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.live_listen_device),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = deviceName
                                    ?: stringResource(R.string.live_listen_no_device),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (deviceName == null) Color.Red
                                else MaterialTheme.colorScheme.onSurface
                            )
                            if (isListening) {
                                Text(
                                    text = stringResource(R.string.live_listen_listening),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.live_listen_level),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    LinearProgressIndicator(
                        progress = { level },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = accentColor,
                        trackColor = accentColor.copy(alpha = 0.1f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.live_listen_volume),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = volume,
                        onValueChange = {
                            volume = it
                            engine.outputVolume = it
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.live_listen_gain),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = gain,
                        onValueChange = {
                            gain = it
                            engine.micGain = it
                        },
                        valueRange = 0.5f..4.0f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = stringResource(R.string.live_listen_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Red
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (!hasPermission) {
                    AccentButton(
                        onClick = { permissionLauncher.launch(permissions) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(R.string.live_listen_grant))
                    }
                } else {
                    AccentButton(
                        onClick = {
                            if (isListening) stopListening() else startListening()
                        },
                        enabled = isListening || deviceName != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isListening) {
                                stringResource(R.string.live_listen_stop)
                            } else {
                                stringResource(R.string.live_listen_start)
                            }
                        )
                    }
                }

                if (!hasPermission) {
                    Text(
                        text = stringResource(R.string.live_listen_need_permission),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
