package id.yonbox.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.yonbox.app.domain.FeatureAccess
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.shell.AdbState
import id.yonbox.app.shell.ShizukuState
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.components.PremiumBadge
import id.yonbox.app.ui.components.YonboxIcons
import id.yonbox.app.ui.theme.YonboxColors

@Composable
fun ConnectionScreen(
    vm: YonboxViewModel,
    onOpenPremiumOverview: () -> Unit
) {
    val context = LocalContext.current
    val activeBackend by vm.activeBackend.collectAsState()
    val isPremium = FeatureAccess.isPremiumUnlocked(activeBackend)
    val shizukuState by vm.shizuku.state.collectAsState()
    val shizukuUid by vm.shizuku.uid.collectAsState()
    val adbState by vm.wirelessAdb.state.collectAsState()
    val adbError by vm.wirelessAdb.lastError.collectAsState()
    val discoveredPair by vm.wirelessAdb.discoveredPairing.collectAsState()
    val discoveredConnect by vm.wirelessAdb.discoveredConnect.collectAsState()
    val logs by vm.logs.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val caps = vm.capabilities

    var manualExpanded by remember { mutableStateOf(false) }
    var logsExpanded by remember { mutableStateOf(false) }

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
        item {
            Surface(
                onClick = onOpenPremiumOverview,
                shape = RoundedCornerShape(16.dp),
                color = if (isPremium) {
                    YonboxColors.Emerald.copy(alpha = 0.10f)
                } else {
                    YonboxColors.Amber.copy(alpha = 0.10f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isPremium) YonboxColors.Emerald.copy(alpha = 0.42f)
                    else YonboxColors.Amber.copy(alpha = 0.40f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = YonboxIcons.Crown,
                            contentDescription = null,
                            tint = if (isPremium) YonboxColors.Emerald else YonboxColors.Amber,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = if (isPremium) {
                                "Mode Premium Aktif · ${activeBackend.label}"
                            } else {
                                "Aktifkan Fitur Premium (100% Gratis)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        PremiumBadge(unlocked = isPremium, compact = true)
                    }
                    Text(
                        text = if (isPremium) {
                            "Seluruh fitur tingkat sistem (Profil Per-App, Console Isolasi Penuh, Hemat Ultra, Kunci Hz) sudah terbuka."
                        } else {
                            "Pilih Koneksi Langsung (Wireless ADB) atau Shizuku di bawah untuk membuka semua fitur Premium secara otomatis tanpa biaya."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Lihat perbandingan fitur Standar vs Premium →",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPremium) YonboxColors.Emerald else YonboxColors.Amber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 1. Koneksi Langsung (Direct Connect with Shizuku-style Notification Pairing + Step-by-Step Guide)
        item {
            val isDirectActive = adbState == AdbState.CONNECTED
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (activeBackend == ActiveBackend.WIRELESS_ADB) {
                        YonboxColors.Emerald.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            YonboxIcons.Bolt,
                            contentDescription = null,
                            tint = if (isDirectActive) YonboxColors.Emerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Koneksi Langsung", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = adbState.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDirectActive) YonboxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeBackend == ActiveBackend.WIRELESS_ADB) {
                            MinimalBadge(text = "Aktif", isSuccess = true)
                        }
                    }

                    adbError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Clean Step-by-Step Guide
                    if (caps.supportsWirelessPairing) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepGuideRow("1", "Tap \"Pairing via Notifikasi\" untuk membuka Opsi Pengembang.")
                            StepGuideRow("2", "Aktifkan Debugging Nirkabel (Wireless Debugging), lalu ketuk \"Pasangkan perangkat dengan kode\".")
                            StepGuideRow("3", "Tarik panel notifikasi → ketuk \"Masukkan Kode Pairing\" di notifikasi Yonbox → ketik 6 digit kode.")
                            StepGuideRow("4", "Selesai! Lain kali cukup aktifkan Wireless Debugging lalu tap \"Hubungkan\".")
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepGuideRow("1", "Aktifkan USB Debugging di Opsi Pengembang (Android ${caps.androidRelease}).")
                            StepGuideRow("2", "Jalankan \"adb tcpip 5555\" dari PC sekali, lalu tap \"Hubungkan\".")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (caps.supportsWirelessPairing) {
                        Button(
                            onClick = {
                                vm.startNotificationPairing()
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(YonboxIcons.BellRing, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pairing via Notifikasi")
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { vm.connectDirectAuto() },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(YonboxIcons.Connection, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isDirectActive) "Hubungkan Ulang" else "Hubungkan")
                        }
                        if (isDirectActive) {
                            OutlinedButton(
                                onClick = { vm.disconnectDirect() },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(YonboxIcons.Unlink, contentDescription = "Putus", modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Collapsible Manual Fallback Dropdown
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { manualExpanded = !manualExpanded }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Input Port / Kode Manual",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (manualExpanded) YonboxIcons.ChevronUp else YonboxIcons.ChevronDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(visible = manualExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (caps.supportsWirelessPairing) {
                                discoveredPair?.let {
                                    MinimalBadge(text = "Port pairing terdeteksi: ${it.host}:${it.port}", highlighted = true)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = pairPort,
                                        onValueChange = { pairPort = it.filter(Char::isDigit) },
                                        label = { Text("Port Pair") },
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
                                OutlinedButton(
                                    onClick = {
                                        val p = pairPort.toIntOrNull()
                                        if (p != null && pairCode.length == 6) {
                                            vm.pairDirectManual(pairHost, p, pairCode)
                                        }
                                    },
                                    enabled = !isBusy && pairPort.toIntOrNull() != null && pairCode.length == 6,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Pasangkan Manual")
                                }
                            }

                            discoveredConnect?.let {
                                MinimalBadge(text = "Port konek terdeteksi: ${it.host}:${it.port}", highlighted = true)
                            }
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
                                        manualPort.toIntOrNull()?.let { vm.connectDirectManual(manualHost, it) }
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
            }
        }

        // 2. Shizuku Card (Clean Direct Alternative)
        item {
            val shizukuReady = shizukuState == ShizukuState.READY
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (activeBackend == ActiveBackend.SHIZUKU) {
                        YonboxColors.Emerald.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            YonboxIcons.NonRoot,
                            contentDescription = null,
                            tint = if (shizukuReady) YonboxColors.Emerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shizuku", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (shizukuReady) "Siap · UID $shizukuUid" else shizukuState.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (shizukuReady) YonboxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeBackend == ActiveBackend.SHIZUKU) {
                            MinimalBadge(text = "Aktif", isSuccess = true)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { vm.connectShizuku() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                when (shizukuState) {
                                    ShizukuState.NEEDS_PERMISSION -> "Minta Izin Shizuku"
                                    ShizukuState.READY -> "Pakai Shizuku"
                                    else -> "Hubungkan Shizuku"
                                }
                            )
                        }
                        if (vm.shizuku.isShizukuInstalled()) {
                            OutlinedButton(
                                onClick = {
                                    val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                    if (launch != null) context.startActivity(launch)
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Buka App")
                            }
                        }
                    }
                }
            }
        }

        // 3. Collapsible Dropdown OS Command Log
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { logsExpanded = !logsExpanded }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            YonboxIcons.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Log Perintah OS (${logs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (logsExpanded && logs.isNotEmpty()) {
                            IconButton(
                                onClick = { vm.hybrid.clearLogs() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(YonboxIcons.Trash, contentDescription = "Bersihkan", modifier = Modifier.size(17.dp))
                            }
                        }
                        Icon(
                            imageVector = if (logsExpanded) YonboxIcons.ChevronUp else YonboxIcons.ChevronDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(visible = logsExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            if (logs.isEmpty()) {
                                Text(
                                    text = "Belum ada perintah dijalankan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            } else {
                                logs.take(15).forEach { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.background,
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
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = entry.command.lines().firstOrNull().orEmpty(),
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (entry.output.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = entry.output.take(220),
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
                }
            }
        }
    }
}

@Composable
private fun StepGuideRow(step: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
