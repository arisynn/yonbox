package id.yonbox.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.yonbox.app.data.ProfileRepository
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.theme.YonboxColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionScreen(vm: YonboxViewModel) {
    val telemetry by vm.telemetry.collectAsState()
    val whitelist by vm.whitelist.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val focusDnd by vm.focusDndActive.collectAsState()
    val activeSessionLabel by vm.activeSystemSessionLabel.collectAsState()
    val caps = vm.capabilities
    val supportedRates = caps.supportedRefreshRates

    var selectedHz by remember { mutableIntStateOf(supportedRates.maxOrNull() ?: 60) }

    LaunchedEffect(Unit) {
        vm.refreshThermalAndPing()
    }

    val tempColor = when {
        telemetry.batteryTempC >= 43f -> YonboxColors.Coral
        telemetry.batteryTempC >= 40f -> YonboxColors.Amber
        else -> YonboxColors.Emerald
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Telemetry Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Monitor Realtime", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.refreshThermalAndPing() }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricColumn(
                            label = "Suhu Baterai",
                            value = String.format(Locale.US, "%.1f°C", telemetry.batteryTempC),
                            valueColor = tempColor
                        )
                        MetricColumn(
                            label = "Baterai",
                            value = "${telemetry.batteryLevel}%${if (telemetry.isCharging) " ⚡" else ""}"
                        )
                        MetricColumn(
                            label = "Layar",
                            value = "${telemetry.refreshRateHz} Hz"
                        )
                        MetricColumn(
                            label = "Ping",
                            value = telemetry.pingMs?.let { "${it}ms" } ?: "--"
                        )
                    }

                    telemetry.thermalHeadroom?.let { hr ->
                        Spacer(modifier = Modifier.height(12.dp))
                        val clamped = hr.coerceIn(0f, 1f)
                        val hrLabel = when {
                            clamped >= 0.85f -> "Mendekati Thermal Throttle"
                            clamped >= 0.55f -> "Hangat — disarankan Mode Adem"
                            else -> "Thermal Headroom Lega"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(hrLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${(clamped * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = tempColor)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { clamped },
                            modifier = Modifier.fillMaxWidth(),
                            color = tempColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }

                    telemetry.jitterMs?.let { jitter ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Jitter jaringan: ${jitter}ms (${if (jitter <= 12) "Stabil" else "Agak fluktuatif"})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Refresh Rate & Thermal Mode Controls (Strictly System-Wide, Separate from Per-App Beranda)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kontrol Sistem (Sesi Main)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        MinimalBadge(
                            text = activeSessionLabel ?: "Normal",
                            isSuccess = activeSessionLabel != null
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Mengatur layar & sistem secara global (terpisah dari profil game di Beranda).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        supportedRates.forEach { hz ->
                            FilterChip(
                                selected = selectedHz == hz,
                                onClick = { selectedHz = hz },
                                label = { Text("${hz} Hz") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { vm.setSessionCoolHz(selectedHz) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.AcUnit, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Adem ${selectedHz}Hz")
                        }

                        FilledTonalButton(
                            onClick = { vm.setSessionWildBoost(selectedHz) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Booster")
                        }
                    }

                    if (telemetry.batteryTempC >= 42f) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Suhu sudah ≥42°C — disarankan pakai Mode Adem agar tidak thermal throttle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = YonboxColors.Amber
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { vm.toggleFocusDnd() },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.DoNotDisturbOn, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (focusDnd) "DND: Aktif" else "Focus DND")
                        }

                        OutlinedButton(
                            onClick = { vm.cleanBackground(null) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bersihkan BG")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { vm.restoreSessionNormal() },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Selesai Main · Pulihkan Normal")
                    }
                }
            }
        }

        // 3. Cleaner Whitelist Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Whitelist App (Tidak Ditutup)", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Aplikasi musik & penting yang tetap dibiarkan jalan saat membersihkan background.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val quickMusicPackages = listOf(
                        "com.spotify.music" to "Spotify",
                        "com.yonzmusic.app" to "YonzMusic",
                        "com.google.android.apps.youtube.music" to "YT Music",
                        "app.morphe.android.apps.youtube.music" to "YT Music Morphe",
                        "app.revanced.android.apps.youtube.music" to "YT Music RVX",
                        "com.whatsapp" to "WhatsApp",
                        "org.telegram.messenger" to "Telegram",
                        "com.discord" to "Discord",
                        "com.termux" to "Termux"
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickMusicPackages.forEach { (pkg, label) ->
                            val selected = whitelist.contains(pkg)
                            FilterChip(
                                selected = selected,
                                onClick = { vm.toggleWhitelist(pkg) },
                                enabled = pkg !in ProfileRepository.PROTECTED_PACKAGES,
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}
