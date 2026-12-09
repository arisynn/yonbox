package id.yonbox.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.InstalledAppInfo
import id.yonbox.app.data.LaunchPerfMode
import id.yonbox.app.data.SmartProfileMode
import id.yonbox.app.domain.SmartModeEngine
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.components.YonboxAnimatedLogo
import id.yonbox.app.ui.theme.YonboxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetAppsScreen(
    vm: YonboxViewModel,
    onOpenConnection: () -> Unit
) {
    val homeApps by vm.homeApps.collectAsState()
    val installedApps by vm.installedApps.collectAsState()
    val hiddenPackages by vm.hiddenPackages.collectAsState()
    val telemetry by vm.telemetry.collectAsState()
    val activeBackend by vm.activeBackend.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val caps = vm.capabilities

    var showPicker by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingProfile by remember { mutableStateOf<AppProfile?>(null) }

    val displayedApps = remember(homeApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) homeApps
        else homeApps.filter { it.appLabel.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Minimal connection prompt ONLY when disconnected
        if (activeBackend == ActiveBackend.NONE) {
            item {
                Surface(
                    onClick = onOpenConnection,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hubungkan Shizuku / Wireless ADB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Atur →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Minimalist Header Row with Adaptive Device Tier Subtitle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Game & App (${homeApps.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${caps.hardwareTier.label} · ${caps.totalRamGb.toInt()}GB · ${caps.supportedRefreshRates.maxOrNull() ?: 60}Hz",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (homeApps.size > 4) {
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = "Cari",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                FilledTonalButton(
                    onClick = { showPicker = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("App", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (showSearch) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari game...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (displayedApps.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    YonboxAnimatedLogo(
                        size = 80.dp,
                        isActive = activeBackend != ActiveBackend.NONE,
                        showContainerBg = true
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "Tidak ditemukan" else "Belum ada game terdeteksi",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = { showPicker = true }) {
                        Text("+ Pilih App Manual")
                    }
                }
            }
        } else {
            items(displayedApps, key = { it.packageName }) { profile ->
                MinimalGameRow(
                    profile = profile,
                    caps = caps,
                    telemetry = telemetry,
                    enabled = !isBusy,
                    onClickCard = { editingProfile = profile },
                    onQuickLaunch = { vm.applyProfile(profile, launchAfter = true) }
                )
            }
        }

        if (hiddenPackages.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(onClick = { vm.restoreHiddenGames() }) {
                        Text(
                            text = "Tampilkan ${hiddenPackages.size} game tersembunyi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        AppPickerDialog(
            apps = installedApps,
            alreadyVisible = homeApps.map { it.packageName }.toSet(),
            onDismiss = { showPicker = false },
            onSelect = { chosen ->
                vm.addTargetApp(chosen)
                showPicker = false
                editingProfile = AppProfile(packageName = chosen.packageName, appLabel = chosen.label)
            }
        )
    }

    editingProfile?.let { profile ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingProfile = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ProfileEditorSheet(
                initial = profile,
                caps = caps,
                telemetry = telemetry,
                onSaveAndApply = { updated, launch ->
                    editingProfile = null
                    vm.applyProfile(updated, launchAfter = launch)
                },
                onOptimizeArt = {
                    editingProfile = null
                    vm.optimizeArt(profile)
                },
                onReset = {
                    editingProfile = null
                    vm.resetProfile(profile)
                },
                onHide = {
                    editingProfile = null
                    vm.hideFromHome(profile.packageName)
                }
            )
        }
    }
}

@Composable
private fun MinimalGameRow(
    profile: AppProfile,
    caps: DeviceCapabilities,
    telemetry: DeviceTelemetry,
    enabled: Boolean,
    onClickCard: () -> Unit,
    onQuickLaunch: () -> Unit
) {
    val resolved = remember(profile, telemetry.batteryTempC, telemetry.batteryLevel, telemetry.isCharging, telemetry.displayWidth) {
        SmartModeEngine.resolve(profile, caps, telemetry)
    }
    val active = profile.hasActiveOverride

    Surface(
        onClick = onClickCard,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconBitmap(packageName = profile.packageName, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.appLabel,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MinimalBadge(
                        text = profile.smartMode.label,
                        highlighted = profile.smartMode != SmartProfileMode.NORMAL,
                        isSuccess = active
                    )
                    if (profile.smartMode != SmartProfileMode.NORMAL) {
                        val summary = buildString {
                            if (resolved.downscale != DownscalePreset.ORIGINAL) {
                                append(resolved.downscale.shortLabel)
                            } else {
                                append("Asli")
                            }
                            if (resolved.fpsTarget != FpsTarget.DEFAULT) {
                                append(" · ")
                                append(resolved.fpsTarget.label)
                            }
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = "Bawaan HP",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            FilledTonalIconButton(
                onClick = onQuickLaunch,
                enabled = enabled,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Apply & Buka",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorSheet(
    initial: AppProfile,
    caps: DeviceCapabilities,
    telemetry: DeviceTelemetry,
    onSaveAndApply: (AppProfile, Boolean) -> Unit,
    onOptimizeArt: () -> Unit,
    onReset: () -> Unit,
    onHide: () -> Unit
) {
    var smartMode by remember { mutableStateOf(initial.smartMode) }
    var downscale by remember { mutableStateOf(initial.downscale) }
    var fpsTarget by remember { mutableStateOf(initial.fpsTarget) }
    var perfMode by remember { mutableStateOf(initial.launchPerfMode) }
    var cleanBg by remember { mutableStateOf(initial.cleanBackgroundOnLaunch) }
    var enableDnd by remember { mutableStateOf(initial.enableDndOnLaunch) }

    val previewProfile = initial.copy(
        smartMode = smartMode,
        downscale = downscale,
        fpsTarget = fpsTarget,
        launchPerfMode = perfMode,
        cleanBackgroundOnLaunch = cleanBg,
        enableDndOnLaunch = enableDnd
    )
    val resolved = SmartModeEngine.resolve(previewProfile, caps, telemetry)
    val (rw, rh) = resolved.downscale.scaledResolution(telemetry.displayWidth, telemetry.displayHeight)
    val savings = resolved.downscale.gpuPixelSavingsPercent()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconBitmap(packageName = initial.packageName, size = 38.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(initial.appLabel, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(initial.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onHide) {
                Icon(Icons.Outlined.VisibilityOff, contentDescription = "Sembunyikan", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Smart Mode Selector (5 Modes)
        Text("Mode Profil", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SmartProfileMode.entries.forEach { mode ->
                FilterChip(
                    selected = smartMode == mode,
                    onClick = { smartMode = mode },
                    leadingIcon = if (mode == SmartProfileMode.AUTO) {
                        { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    } else null,
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Adaptive Preview Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = resolved.reason,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                val detail = buildString {
                    if (resolved.downscale == DownscalePreset.ORIGINAL) {
                        append("Resolusi asli (${telemetry.displayWidth}×${telemetry.displayHeight})")
                    } else {
                        append("Render ${rw}×${rh} (-$savings% piksel GPU)")
                    }
                    if (resolved.cleanBackground) append(" · Bersihkan BG")
                    if (resolved.enableDnd) append(" · Focus DND")
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Manual Controls ONLY shown when Kustom is chosen -> keeps preset modes super minimalist!
        if (smartMode == SmartProfileMode.CUSTOM) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            Text("Lock Scale (Per-App)", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DownscalePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = downscale == preset,
                        onClick = { downscale = preset },
                        enabled = caps.supportsPerAppDownscale,
                        label = {
                            Text(
                                if (preset == DownscalePreset.ORIGINAL) "Asli" else "${preset.shortLabel} (${preset.approxTag})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text("Lock FPS (Per-App)", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FpsTarget.entries.forEach { target ->
                    FilterChip(
                        selected = fpsTarget == target,
                        onClick = { fpsTarget = target },
                        enabled = caps.supportsGameManager,
                        label = { Text(target.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text("Mode Layar saat Buka", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LaunchPerfMode.entries.forEach { mode ->
                    FilterChip(
                        selected = perfMode == mode,
                        onClick = { perfMode = mode },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Bersihkan App Lain", style = MaterialTheme.typography.bodyMedium)
                    Text("Game & whitelist musik tetap aman", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cleanBg, onCheckedChange = { cleanBg = it })
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Focus DND", style = MaterialTheme.typography.bodyMedium)
                    Text("Redam pop-up notifikasi saat main", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = enableDnd, onCheckedChange = { enableDnd = it })
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Compact Utility Actions Row (ART & Reset)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = onOptimizeArt,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ART Anti-Stutter", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset Normal", style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onSaveAndApply(previewProfile, false) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Terapkan")
            }
            Button(
                onClick = { onSaveAndApply(previewProfile, true) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Apply & Buka")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AppPickerDialog(
    apps: List<InstalledAppInfo>,
    alreadyVisible: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (InstalledAppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query, alreadyVisible) {
        val q = query.trim().lowercase()
        apps.filter { app ->
            app.packageName !in alreadyVisible && (
                q.isEmpty() || app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah App") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari aplikasi...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(app) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconBitmap(packageName = app.packageName, size = 34.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (app.isGame) {
                                MinimalBadge(text = "Game", highlighted = true)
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
fun MinimalBadge(
    text: String,
    highlighted: Boolean = false,
    isSuccess: Boolean = false
) {
    val bg = when {
        isSuccess -> YonboxColors.Emerald.copy(alpha = 0.14f)
        highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        isSuccess -> YonboxColors.Emerald
        highlighted -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AppIconBitmap(packageName: String, size: Dp) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawableToBitmap(drawable).asImageBitmap()
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(11.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = packageName.takeLast(2).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val w = drawable.intrinsicWidth.coerceIn(64, 144)
    val h = drawable.intrinsicHeight.coerceIn(64, 144)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}
