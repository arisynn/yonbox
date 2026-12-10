package id.yonbox.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.yonbox.app.data.InstalledAppInfo
import id.yonbox.app.data.ProfileRepository
import id.yonbox.app.domain.FeatureAccess
import id.yonbox.app.domain.NativeSystemHelper
import id.yonbox.app.domain.PremiumFeature
import id.yonbox.app.domain.UltraBatteryEngine
import id.yonbox.app.domain.UltraBatteryOptions
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.components.PremiumBadge
import id.yonbox.app.ui.components.StandardBadge
import id.yonbox.app.ui.components.YonboxIcons
import id.yonbox.app.ui.theme.YonboxColors
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    vm: YonboxViewModel,
    onRequirePremium: (PremiumFeature?) -> Unit
) {
    val context = LocalContext.current
    val telemetry by vm.telemetry.collectAsState()
    val whitelist by vm.whitelist.collectAsState()
    val ultraState by vm.ultraBattery.collectAsState()
    val ultraKeepPackages by vm.ultraKeepPackages.collectAsState()
    val installedApps by vm.installedApps.collectAsState()
    val activeBackend by vm.activeBackend.collectAsState()
    val isPremium = FeatureAccess.isPremiumUnlocked(activeBackend)
    val isBusy by vm.isBusy.collectAsState()
    val focusDnd by vm.focusDndActive.collectAsState()
    val brightnessLocked by vm.brightnessLocked.collectAsState()
    val brightnessPct by vm.brightnessPercent.collectAsState()
    val screenTimeoutMs by vm.screenTimeoutMs.collectAsState()
    val mediaVolPct by vm.mediaVolumePercent.collectAsState()
    val ringerMuted by vm.ringerMuted.collectAsState()
    val touchFeedbackMuted by vm.touchFeedbackMuted.collectAsState()
    val hudActive by vm.hudOverlayActive.collectAsState()
    val fastAnim by vm.fastAnimationsActive.collectAsState()
    val activeSessionLabel by vm.activeSystemSessionLabel.collectAsState()
    val caps = vm.capabilities
    val supportedRates = caps.supportedRefreshRates

    var selectedHz by remember { mutableIntStateOf(supportedRates.maxOrNull() ?: 60) }
    var whitelistExpanded by remember { mutableStateOf(false) }
    var showUltraSheet by remember { mutableStateOf(false) }
    var showFrozenPicker by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        vm.refreshThermalAndPing()
    }

    LaunchedEffect(ultraState.active, ultraState.tempUnlockedUntilMs.isNotEmpty()) {
        if (ultraState.active && ultraState.tempUnlockedUntilMs.isNotEmpty()) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val appLabels = remember(installedApps) { installedApps.associate { it.packageName to it.label } }

    val tempColor = when {
        telemetry.batteryTempC >= 43f -> YonboxColors.Coral
        telemetry.batteryTempC >= 40f -> YonboxColors.Amber
        else -> MaterialTheme.colorScheme.primary
    }

    val tempStatus = when {
        telemetry.batteryTempC >= 43f -> "Panas"
        telemetry.batteryTempC >= 40f -> "Hangat"
        telemetry.batteryTempC > 0f -> "Sejuk"
        else -> "--"
    }

    val isCoolActive = activeSessionLabel?.startsWith("Adem") == true
    val isBoostActive = activeSessionLabel?.startsWith("Booster") == true
    val isNormalActive = activeSessionLabel == null && !ultraState.active
    val hasAnySystemTweak = !isNormalActive || focusDnd || brightnessLocked || fastAnim

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live System Telemetry Deck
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
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Status Perangkat", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "Terpisah dari profil per-app di Permainan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        MinimalBadge(
                            text = if (ultraState.active) "Hemat Ultra" else (activeSessionLabel ?: "Normal"),
                            isSuccess = !isNormalActive
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(onClick = { vm.refreshThermalAndPing() }, modifier = Modifier.size(32.dp)) {
                            Icon(YonboxIcons.Refresh, contentDescription = "Refresh", modifier = Modifier.size(17.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryMiniTile(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Thermal,
                            label = tempStatus,
                            value = String.format(Locale.US, "%.1f°", telemetry.batteryTempC),
                            accentColor = tempColor
                        )
                        TelemetryMiniTile(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Battery,
                            label = if (telemetry.isCharging) "Cas" else "Baterai",
                            value = "${telemetry.batteryLevel}%",
                            accentColor = MaterialTheme.colorScheme.onSurface
                        )
                        TelemetryMiniTile(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Fps,
                            label = "Layar",
                            value = "${telemetry.refreshRateHz}Hz",
                            accentColor = MaterialTheme.colorScheme.primary
                        )
                        TelemetryMiniTile(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Network,
                            label = telemetry.jitterMs?.let { "±${it}ms" } ?: "Ping",
                            value = telemetry.pingMs?.let { "${it}ms" } ?: "--",
                            accentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (telemetry.totalRamGb > 0f || telemetry.batteryPowerWatts > 0.05f || telemetry.batteryVoltageMv > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val ramLabel = if (telemetry.totalRamGb > 0f) {
                                String.format(Locale.US, "%.1f / %.0f GB", telemetry.availRamGb, telemetry.totalRamGb)
                            } else "--"
                            val powerLabel = when {
                                telemetry.batteryPowerWatts > 0.05f ->
                                    String.format(Locale.US, "%.1fW · %dmA", telemetry.batteryPowerWatts, telemetry.batteryCurrentMa)
                                telemetry.batteryVoltageMv > 0 ->
                                    String.format(Locale.US, "%.2fV", telemetry.batteryVoltageMv / 1000f)
                                else -> "--"
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("RAM Bebas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(ramLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (telemetry.isCharging) "Daya Cas" else "Daya", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(powerLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    telemetry.thermalHeadroom?.let { hr ->
                        Spacer(modifier = Modifier.height(14.dp))
                        val clamped = hr.coerceIn(0f, 1f)
                        val hrLabel = when {
                            clamped >= 0.85f -> "Beban thermal tinggi · disarankan Mode Adem"
                            clamped >= 0.55f -> "Beban thermal sedang"
                            else -> "Thermal headroom lega"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(hrLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${(clamped * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = tempColor)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { clamped },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = tempColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }

        // 1B. Local (No-ADB) Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Kontrol Lokal",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StandardBadge("Tanpa ADB")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UtilityToggleTile(
                        modifier = Modifier.weight(1f),
                        icon = YonboxIcons.Fps,
                        title = "Monitor HUD",
                        subtitle = if (hudActive) "Overlay aktif di layar" else "FPS, suhu, daya & RAM",
                        active = hudActive,
                        enabled = !isBusy,
                        locked = false,
                        onClick = { vm.togglePerformanceHud() }
                    )
                    UtilityToggleTile(
                        modifier = Modifier.weight(1f),
                        icon = YonboxIcons.Focus,
                        title = "Focus DND",
                        subtitle = if (focusDnd) "Notif disenyapkan" else "Redam pop-up",
                        active = focusDnd,
                        enabled = !isBusy,
                        locked = false,
                        onClick = { vm.toggleFocusDnd() }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UtilityToggleTile(
                        modifier = Modifier.weight(1f),
                        icon = YonboxIcons.Sun,
                        title = "Kunci Layar",
                        subtitle = if (brightnessLocked) "Manual ($brightnessPct%)" else "Anti redup tiba-tiba",
                        active = brightnessLocked,
                        enabled = !isBusy,
                        locked = false,
                        onClick = { vm.toggleBrightnessLock() }
                    )
                    UtilityToggleTile(
                        modifier = Modifier.weight(1f),
                        icon = YonboxIcons.BellRing,
                        title = "Senyap Dering",
                        subtitle = if (ringerMuted) "Dering senyap · media on" else "Dering normal",
                        active = ringerMuted,
                        enabled = !isBusy,
                        locked = false,
                        onClick = { vm.toggleRingerMute() }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UtilityToggleTile(
                        modifier = Modifier.weight(1f),
                        icon = YonboxIcons.Bolt,
                        title = "Getar & Sentuh",
                        subtitle = if (touchFeedbackMuted) "Getar/suara sentuh mati" else "Bawaan HP",
                        active = touchFeedbackMuted,
                        enabled = !isBusy,
                        locked = false,
                        onClick = { vm.toggleTouchFeedbackMute() }
                    )
                    UtilityToggleTile(
                        modifier = Modifier.weight(1f),
                        icon = YonboxIcons.Settings,
                        title = "Setelan Layar",
                        subtitle = "Buka Refresh Rate HP",
                        active = false,
                        enabled = !isBusy,
                        locked = false,
                        onClick = { NativeSystemHelper.openDisplaySettings(context) }
                    )
                }

                // Quick Display & Audio Presets Card (100% No-ADB)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kecerahan Layar", style = MaterialTheme.typography.labelLarge)
                            Text("$brightnessPct%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(25, 50, 75, 100).forEach { pct ->
                                FilterChip(
                                    selected = brightnessLocked && kotlin.math.abs(brightnessPct - pct) <= 6,
                                    onClick = { vm.setBrightnessPreset(pct) },
                                    label = { Text("$pct%", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Timeout Layar", style = MaterialTheme.typography.labelLarge)
                            val timeoutText = if (screenTimeoutMs >= 60_000) "${screenTimeoutMs / 60_000} menit" else "${screenTimeoutMs / 1000} detik"
                            Text(timeoutText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                60_000 to "1m",
                                300_000 to "5m",
                                600_000 to "10m",
                                1_800_000 to "30m"
                            ).forEach { (ms, label) ->
                                FilterChip(
                                    selected = screenTimeoutMs == ms,
                                    onClick = { vm.setScreenTimeoutPreset(ms) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Volume Media", style = MaterialTheme.typography.labelLarge)
                            Text("$mediaVolPct%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 40, 75, 100).forEach { pct ->
                                FilterChip(
                                    selected = kotlin.math.abs(mediaVolPct - pct) <= 6,
                                    onClick = { vm.setMediaVolumePreset(pct) },
                                    label = { Text(if (pct == 0) "Senyap" else "$pct%", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. System-Level (ADB / UID 2000) Section Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onRequirePremium(null) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Kontrol Sistem",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PremiumBadge(unlocked = isPremium, compact = false)
            }
        }

        // 2B. HEMAT BATERAI ULTRA CARD (Manual App Selection + "Buka 5 Menit" Auto Re-Freeze)
        item {
            val active = ultraState.active
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (active) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (active) 1.5.dp else 1.dp,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            YonboxIcons.Battery,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hemat Baterai Ultra", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (active) {
                                    "${ultraState.keptPackages.size} aktif terus · ${ultraState.frozenPackages.size} dibekukan · Ketuk app abu-abu untuk Buka 5 Menit"
                                } else {
                                    "Pilih manual app yang tetap aktif — lainnya dibekukan (ketuk ikon abu-abu untuk Buka 5 Menit)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (active) {
                            MinimalBadge(text = "AKTIF", isSuccess = true)
                        } else if (!isPremium) {
                            PremiumBadge(unlocked = false, compact = true)
                        }
                    }

                    // Live countdown section for any app currently unlocked for 5 minutes
                    if (active && ultraState.tempUnlockedUntilMs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        ultraState.tempUnlockedUntilMs.entries.sortedBy { it.value }.forEach { (pkg, deadline) ->
                            val remSec = ((deadline - nowMs) / 1000L).coerceAtLeast(0L)
                            val remText = "${remSec / 60}m ${remSec % 60}d"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconBitmap(packageName = pkg, size = 26.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appLabels[pkg] ?: pkg,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            YonboxIcons.Timer,
                                            contentDescription = null,
                                            tint = YonboxColors.Amber,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Buka sementara · sisa $remText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = YonboxColors.Amber
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { vm.extendTempUnlock(pkg) },
                                    enabled = !isBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("+5m", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = { vm.refreezeTempApp(pkg) },
                                    enabled = !isBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Bekukan", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (active) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (ultraState.frozenPackages.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { showFrozenPicker = true },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(YonboxIcons.Snowflake, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("App Beku (${ultraState.frozenPackages.size})", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Button(
                                onClick = { vm.deactivateUltraBattery() },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(YonboxIcons.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Matikan & Pulihkan", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                if (isPremium) showUltraSheet = true
                                else onRequirePremium(PremiumFeature.ULTRA_BATTERY)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                if (isPremium) YonboxIcons.Bolt else YonboxIcons.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isPremium) "Pilih App & Aktifkan Hemat Ultra"
                                else "Hemat Baterai Ultra (Butuh ADB)"
                            )
                        }
                    }
                }
            }
        }

        // 3. Refresh Rate & 3 Tactile System Mode Cards (Normal / Adem / Booster)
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
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Layar & Mode Performa", style = MaterialTheme.typography.titleSmall)
                            if (!isPremium) {
                                PremiumBadge(unlocked = false, compact = true)
                            }
                        }
                        Text(
                            text = "${selectedHz} Hz",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        supportedRates.forEach { hz ->
                            FilterChip(
                                selected = selectedHz == hz,
                                onClick = { selectedHz = hz },
                                label = { Text("$hz Hz", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SystemModeCard(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Restore,
                            title = "Normal",
                            subtitle = "Adaptif",
                            selected = isNormalActive,
                            enabled = !isBusy,
                            onClick = {
                                if (isPremium) vm.restoreSessionNormal()
                                else onRequirePremium(PremiumFeature.SYSTEM_REFRESH_PERF)
                            }
                        )
                        SystemModeCard(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Thermal,
                            title = "Adem",
                            subtitle = "${selectedHz}Hz Sejuk",
                            selected = isCoolActive,
                            enabled = !isBusy,
                            onClick = {
                                if (isPremium) vm.setSessionCoolHz(selectedHz)
                                else onRequirePremium(PremiumFeature.SYSTEM_REFRESH_PERF)
                            }
                        )
                        SystemModeCard(
                            modifier = Modifier.weight(1f),
                            icon = YonboxIcons.Fps,
                            title = "Booster",
                            subtitle = "${selectedHz}Hz Maks",
                            selected = isBoostActive,
                            isWarningAccent = true,
                            enabled = !isBusy,
                            onClick = {
                                if (isPremium) vm.setSessionWildBoost(selectedHz)
                                else onRequirePremium(PremiumFeature.SYSTEM_REFRESH_PERF)
                            }
                        )
                    }

                    if (telemetry.batteryTempC >= 42f) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Suhu baterai ≥42°C — pilih Mode Adem agar performa tidak turun karena thermal throttle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = YonboxColors.Amber
                        )
                    }
                }
            }
        }

        // 4. Premium Utility Row (Animasi 0.5x & Bersihkan RAM)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UtilityToggleTile(
                    modifier = Modifier.weight(1f),
                    icon = YonboxIcons.Bolt,
                    title = "Animasi 0.5×",
                    subtitle = if (fastAnim) "Transisi instan" else "Percepat respons UI",
                    active = fastAnim,
                    enabled = !isBusy,
                    locked = !isPremium,
                    onClick = {
                        if (isPremium) vm.toggleFastAnimations()
                        else onRequirePremium(PremiumFeature.FAST_ANIMATIONS)
                    }
                )
                UtilityToggleTile(
                    modifier = Modifier.weight(1f),
                    icon = YonboxIcons.Broom,
                    title = "Bersihkan RAM",
                    subtitle = "Tutup BG + cache",
                    active = false,
                    enabled = !isBusy,
                    locked = !isPremium,
                    onClick = {
                        if (isPremium) vm.cleanBackground(null)
                        else onRequirePremium(PremiumFeature.CLEAN_BACKGROUND_RAM)
                    }
                )
            }
        }

        // 5. Collapsible Whitelist Dropdown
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
                            .clickable { whitelistExpanded = !whitelistExpanded }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            YonboxIcons.PerApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Whitelist Bersihkan RAM (${whitelist.size})", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "App musik & chat yang tidak ditutup saat Bersihkan RAM",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (whitelistExpanded) YonboxIcons.ChevronUp else YonboxIcons.ChevronDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    AnimatedVisibility(visible = whitelistExpanded) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

        // 6. Restore All System Controls Button
        if (hasAnySystemTweak) {
            item {
                Button(
                    onClick = { vm.restoreSessionNormal() },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(YonboxIcons.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pulihkan Semua Pengaturan Sistem")
                }
            }
        }
    }

    if (showUltraSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showUltraSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            UltraBatterySetupSheet(
                initialOptions = ultraState.options,
                initialKeepPackages = ultraKeepPackages,
                installedApps = installedApps,
                onActivate = { chosenOptions, chosenKeep ->
                    showUltraSheet = false
                    vm.activateUltraBattery(chosenOptions, chosenKeep)
                }
            )
        }
    }

    if (showFrozenPicker) {
        FrozenAppsDialog(
            frozenPackages = ultraState.frozenPackages,
            labelLookup = appLabels,
            onDismiss = { showFrozenPicker = false },
            onOpenFiveMinutes = { pkg ->
                showFrozenPicker = false
                vm.tempUnlockFrozenApp(pkg)
            },
            onKeepAlwaysActive = { pkg ->
                showFrozenPicker = false
                vm.keepFrozenAppActive(pkg)
            }
        )
    }
}

@Composable
private fun UltraBatterySetupSheet(
    initialOptions: UltraBatteryOptions,
    initialKeepPackages: Set<String>,
    installedApps: List<InstalledAppInfo>,
    onActivate: (UltraBatteryOptions, Set<String>) -> Unit
) {
    var layerDisplay by remember { mutableStateOf(initialOptions.layerDisplayHaptic) }
    var layerSaver by remember { mutableStateOf(initialOptions.layerSaverAndDoze) }
    var layerRadio by remember { mutableStateOf(initialOptions.layerRadioScanOff) }
    var keepBt by remember { mutableStateOf(initialOptions.keepBluetoothOn) }
    var layerFreeze by remember { mutableStateOf(initialOptions.layerFreezeApps) }
    var keepSet by remember { mutableStateOf(initialKeepPackages) }
    var searchQuery by remember { mutableStateOf("") }

    val selectableApps = remember(installedApps) {
        installedApps.filter { it.packageName !in UltraBatteryEngine.CORE_SAFETY_PACKAGES }
    }
    val filteredApps = remember(selectableApps, keepSet, searchQuery) {
        val q = searchQuery.trim().lowercase()
        selectableApps
            .filter { app ->
                q.isEmpty() ||
                    app.label.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in keepSet }
                    .thenBy { it.label.lowercase() }
            )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Hemat Baterai Ultra", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Kontrol manual penuh tanpa mode otomatis. Semua pengaturan awal di-backup otomatis & resolusi layar tidak diubah.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Manual App Picker: user chooses explicitly which apps stay active
        UltraOptionSwitch(
            title = "Bekukan Aplikasi Lainnya",
            subtitle = "App yang tidak dicentang akan dibekukan (ketuk ikon abu-abu untuk opsi Buka 5 Menit)",
            checked = layerFreeze,
            onCheckedChange = { layerFreeze = it }
        )

        if (layerFreeze) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Pilih App yang Tetap Aktif Terus",
                            style = MaterialTheme.typography.labelLarge
                        )
                        MinimalBadge(
                            text = "${keepSet.size} dipilih",
                            highlighted = keepSet.isNotEmpty()
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari aplikasi...", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(YonboxIcons.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val checked = app.packageName in keepSet
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        keepSet = if (checked) keepSet - app.packageName else keepSet + app.packageName
                                    }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconBitmap(packageName = app.packageName, size = 30.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (checked) "Tetap aktif terus" else "Akan dibekukan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        keepSet = if (isChecked) keepSet + app.packageName else keepSet - app.packageName
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        UltraOptionSwitch(
            title = "Layar 60Hz, Dark AMOLED & Haptic Off",
            subtitle = "60Hz, Dark Mode, Animasi 0×, Timeout 30s, AOD & getar mati",
            checked = layerDisplay,
            onCheckedChange = { layerDisplay = it }
        )
        UltraOptionSwitch(
            title = "Battery Saver & Aggressive Doze",
            subtitle = "Battery Saver sistem + Quick Doze 15 detik + buffer log hemat",
            checked = layerSaver,
            onCheckedChange = { layerSaver = it }
        )
        UltraOptionSwitch(
            title = "Matikan Radio & Scan Sensor",
            subtitle = "Matikan scan Wi-Fi/BLE latar, GPS/Lokasi, NFC & mobile data always-on",
            checked = layerRadio,
            onCheckedChange = { layerRadio = it }
        )
        if (layerRadio) {
            UltraOptionSwitch(
                title = "Jaga Bluetooth Tetap Nyala",
                subtitle = "Aktifkan jika sedang memakai TWS / earphone Bluetooth",
                checked = keepBt,
                onCheckedChange = { keepBt = it }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Button(
            onClick = {
                onActivate(
                    UltraBatteryOptions(
                        layerDisplayHaptic = layerDisplay,
                        layerSaverAndDoze = layerSaver,
                        layerRadioScanOff = layerRadio,
                        keepBluetoothOn = keepBt,
                        layerFreezeApps = layerFreeze
                    ),
                    keepSet
                )
            },
            enabled = layerDisplay || layerSaver || layerRadio || layerFreeze,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(YonboxIcons.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Aktifkan Hemat Baterai Ultra")
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun UltraOptionSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FrozenAppsDialog(
    frozenPackages: List<String>,
    labelLookup: Map<String, String>,
    onDismiss: () -> Unit,
    onOpenFiveMinutes: (String) -> Unit,
    onKeepAlwaysActive: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(frozenPackages, query, labelLookup) {
        val q = query.trim().lowercase()
        frozenPackages.filter { pkg ->
            val label = labelLookup[pkg].orEmpty()
            q.isEmpty() || pkg.lowercase().contains(q) || label.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aplikasi Dibekukan (${frozenPackages.size})") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pilih '5 Menit' untuk buka sementara (beku lagi otomatis), atau 'Aktif Terus' untuk kecualikan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari app yang dibekukan...") },
                    leadingIcon = { Icon(YonboxIcons.Search, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it }) { pkg ->
                        val label = labelLookup[pkg] ?: pkg
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIconBitmap(packageName = pkg, size = 30.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(pkg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { onOpenFiveMinutes(pkg) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(9.dp)
                                    ) {
                                        Icon(YonboxIcons.Timer, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Buka 5 Menit", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { onKeepAlwaysActive(pkg) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(9.dp)
                                    ) {
                                        Text("Aktif Terus", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun TelemetryMiniTile(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(17.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun SystemModeCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    isWarningAccent: Boolean = false,
    onClick: () -> Unit
) {
    val activeColor = if (isWarningAccent) YonboxColors.Amber else MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(13.dp),
        color = if (selected) activeColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) activeColor else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UtilityToggleTile(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    enabled: Boolean,
    locked: Boolean = false,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (active) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (active) 1.3.dp else 1.dp,
            color = if (active) accent else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                if (active) {
                    Icon(
                        imageVector = YonboxIcons.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                } else if (locked) {
                    Icon(
                        imageVector = YonboxIcons.Lock,
                        contentDescription = "Butuh ADB",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
