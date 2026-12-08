package id.yonbox.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.yonbox.app.shell.AdbState
import id.yonbox.app.shell.BackendPreference
import id.yonbox.app.shell.ShizukuState
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.theme.YonboxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectionScreen(vm: YonboxViewModel) {
    val context = LocalContext.current
    val preference by vm.backendPreference.collectAsState()
    val shizukuState by vm.shizuku.state.collectAsState()
    val shizukuUid by vm.shizuku.uid.collectAsState()
    val adbState by vm.wirelessAdb.state.collectAsState()
    val adbError by vm.wirelessAdb.lastError.collectAsState()
    val discoveredPair by vm.wirelessAdb.discoveredPairing.collectAsState()
    val discoveredConnect by vm.wirelessAdb.discoveredConnect.collectAsState()
    val logs by vm.logs.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val caps = vm.capabilities

    var pairHost by remember { mutableStateOf("127.0.0.1") }
    var pairPort by remember { mutableStateOf("") }
    var pairCode by remember { mutableStateOf("") }

    var manualHost by remember { mutableStateOf("127.0.0.1") }
    var manualPort by remember { mutableStateOf(if (caps.supportsWirelessPairing) "" else "5555") }

    LaunchedEffect(discoveredPair) {
        discoveredPair?.let {
            if (pairPort.isBlank()) pairPort = it.port.toString()
            pairHost = it.host
        }
    }

    LaunchedEffect(discoveredConnect) {
        discoveredConnect?.let {
            if (manualPort.isBlank()) manualPort = it.port.toString()
            manualHost = it.host
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Hybrid Mode Selector
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Mode Koneksi Hybrid", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Auto memakai Shizuku bila aktif, atau langsung fallback ke Wireless ADB mandiri.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BackendPreference.AUTO to "Auto (Hybrid)",
                            BackendPreference.SHIZUKU to "Shizuku",
                            BackendPreference.WIRELESS_ADB to "Wireless ADB"
                        ).forEach { (pref, label) ->
                            FilterChip(
                                selected = preference == pref,
                                onClick = { vm.setBackendPreference(pref) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // 2. Shizuku Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Security,
                            contentDescription = null,
                            tint = if (shizukuState == ShizukuState.READY) YonboxColors.Emerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shizuku", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (shizukuState == ShizukuState.READY) {
                                    "Aktif · UID $shizukuUid"
                                } else {
                                    shizukuState.label
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (shizukuState == ShizukuState.READY) YonboxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (shizukuState == ShizukuState.READY) {
                            MinimalBadge(text = "Terhubung", isSuccess = true)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.requestShizuku() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                when (shizukuState) {
                                    ShizukuState.NEEDS_PERMISSION -> "Minta Izin Shizuku"
                                    ShizukuState.READY -> "Hubungkan Ulang"
                                    else -> "Cek / Bind Shizuku"
                                }
                            )
                        }
                        if (vm.shizuku.isShizukuInstalled()) {
                            OutlinedButton(
                                onClick = {
                                    val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                    if (launch != null) context.startActivity(launch)
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Buka App")
                            }
                        }
                    }
                }
            }
        }

        // 3. Built-in Standalone Wireless ADB Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Wifi,
                            contentDescription = null,
                            tint = if (adbState == AdbState.CONNECTED) YonboxColors.Emerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wireless ADB Mandiri (Tanpa Shizuku)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = adbState.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (adbState == AdbState.CONNECTED) YonboxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (adbState == AdbState.CONNECTED) {
                            MinimalBadge(text = "Terhubung", isSuccess = true)
                        }
                    }

                    adbError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.DeveloperMode, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buka Opsi Pengembang / Wireless Debugging")
                    }

                    if (caps.supportsWirelessPairing) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "1. Pairing 1× (buka Split-Screen / Floating lalu masukkan port & 6 digit kode)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        discoveredPair?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            MinimalBadge(text = "Terdeteksi pairing port: ${it.host}:${it.port}", highlighted = true)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pairPort,
                                onValueChange = { pairPort = it.filter(Char::isDigit) },
                                label = { Text("Port") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = pairCode,
                                onValueChange = { pairCode = it.filter(Char::isDigit).take(6) },
                                label = { Text("Kode 6 Digit") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = {
                                val p = pairPort.toIntOrNull()
                                if (p != null && pairCode.length == 6) {
                                    vm.pairWirelessAdb(pairHost, p, pairCode)
                                }
                            },
                            enabled = !isBusy && pairPort.toIntOrNull() != null && pairCode.length == 6,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Pair Wireless Debugging")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (caps.supportsWirelessPairing) {
                            "2. Hubungkan (Auto mDNS atau port manual)"
                        } else {
                            "Android 7–10: Jalankan 'adb tcpip 5555' lalu hubungkan ke port 5555"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    discoveredConnect?.let {
                        Spacer(modifier = Modifier.height(4.dp))
                        MinimalBadge(text = "Terdeteksi connect port: ${it.host}:${it.port}", highlighted = true)
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.autoConnectWirelessAdb() },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Auto-Connect")
                        }
                        if (adbState == AdbState.CONNECTED) {
                            OutlinedButton(
                                onClick = { vm.disconnectWirelessAdb() },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Outlined.LinkOff, contentDescription = "Putus", modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualHost,
                            onValueChange = { manualHost = it },
                            label = { Text("Host") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = { manualPort = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.9f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        FilledTonalButton(
                            onClick = {
                                manualPort.toIntOrNull()?.let { vm.connectManualWirelessAdb(manualHost, it) }
                            },
                            enabled = !isBusy && manualPort.toIntOrNull() != null,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Konek")
                        }
                    }
                }
            }
        }

        // 4. Device Capabilities Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Kompatibilitas Perangkat", style = MaterialTheme.typography.titleSmall)
                    Text("${caps.deviceLabel} · ${caps.oem.displayName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Android ${caps.androidRelease} (API ${caps.sdkInt}) · Layar: ${caps.supportedRefreshRates.joinToString("/") { "${it}Hz" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MinimalBadge("Per-App Scale & FPS", isSuccess = caps.supportsPerAppDownscale)
                        MinimalBadge("Wireless Pairing", isSuccess = caps.supportsWirelessPairing)
                        MinimalBadge("Thermal Headroom", isSuccess = caps.supportsThermalHeadroom)
                        MinimalBadge("ART & Cleaner", isSuccess = true)
                    }
                }
            }
        }

        // 5. Transparent OS Command Log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Log Perintah OS (${logs.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (logs.isNotEmpty()) {
                    IconButton(onClick = { vm.hybrid.clearLogs() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Bersihkan log", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                Text(
                    text = "Belum ada perintah dijalankan. Semua perintah OS yang dijalankan Yonbox akan tampil transparan di sini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(logs.take(15)) { entry ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${entry.backend.label} · exit ${entry.exitCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (entry.exitCode == 0) YonboxColors.Emerald else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "${entry.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.command.lines().firstOrNull().orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (entry.output.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = entry.output.take(240),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
