package id.yonbox.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import id.yonbox.app.data.SmartProfileMode
import id.yonbox.app.domain.ConsoleModeOptions
import id.yonbox.app.domain.FeatureAccess
import id.yonbox.app.domain.PremiumFeature
import id.yonbox.app.domain.SmartModeEngine
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.components.PremiumBadge
import id.yonbox.app.ui.components.StandardBadge
import id.yonbox.app.ui.components.YonboxAnimatedLogo
import id.yonbox.app.ui.components.YonboxIcons
import id.yonbox.app.ui.console.GameConsoleActivity
import id.yonbox.app.ui.theme.YonboxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetAppsScreen(
    vm: YonboxViewModel,
    onOpenConnection: () -> Unit,
    onRequirePremium: (PremiumFeature?) -> Unit
) {
    val homeApps by vm.homeApps.collectAsState()
    val installedApps by vm.installedApps.collectAsState()
    val hiddenPackages by vm.hiddenPackages.collectAsState()
    val gameFpsHints by vm.gameFpsHints.collectAsState()
    val telemetry by vm.telemetry.collectAsState()
    val activeBackend by vm.activeBackend.collectAsState()
    val isPremium = FeatureAccess.isPremiumUnlocked(activeBackend)
    val consoleSnapshot by vm.consoleSnapshot.collectAsState()
    val consoleOptions by vm.consoleOptions.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val caps = vm.capabilities
    val context = LocalContext.current

    var showPicker by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingProfile by remember { mutableStateOf<AppProfile?>(null) }
    var showConsoleSetup by remember { mutableStateOf(false) }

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
        if (!isPremium) {
            item {
                Surface(
                    onClick = { onRequirePremium(null) },
                    shape = RoundedCornerShape(14.dp),
                    color = YonboxColors.Amber.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, YonboxColors.Amber.copy(alpha = 0.36f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = YonboxIcons.Crown,
                            contentDescription = null,
                            tint = YonboxColors.Amber,
                            modifier = Modifier.size(19.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mode Standar · Tanpa ADB",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Hubungkan ADB/Shizuku (100% gratis) untuk buka fitur Premium",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Info →",
                            style = MaterialTheme.typography.labelLarge,
                            color = YonboxColors.Amber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            YonboxConsoleEntryCard(
                consoleActive = consoleSnapshot.active,
                pendingThawCount = if (consoleSnapshot.pendingThawAfterReboot) consoleSnapshot.frozenPackages.size else 0,
                targetHz = consoleSnapshot.options.targetHz,
                isConnected = isPremium,
                isBusy = isBusy,
                onOpenSetupOrConsole = {
                    if (consoleSnapshot.active) {
                        context.startActivity(
                            Intent(context, GameConsoleActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    } else if (!isPremium) {
                        context.startActivity(
                            Intent(context, GameConsoleActivity::class.java).apply {
                                putExtra(GameConsoleActivity.EXTRA_LITE_MODE, true)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    } else {
                        showConsoleSetup = true
                    }
                },
                onOpenConsolePremiumInfo = {
                    if (isPremium) {
                        showConsoleSetup = true
                    } else {
                        onRequirePremium(PremiumFeature.CONSOLE_ISOLATION)
                    }
                },
                onExitConsole = { vm.exitConsoleMode() },
                onThawPending = { vm.thawPendingConsoleApps() }
            )
        }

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
                        text = "Khusus per-app · ${caps.hardwareTier.label} ${caps.totalRamGb.toInt()}GB",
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
                            imageVector = if (showSearch) YonboxIcons.Close else YonboxIcons.Search,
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
                    Icon(YonboxIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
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
                    reportedGameFps = gameFpsHints[profile.packageName],
                    isPremiumUnlocked = isPremium,
                    enabled = !isBusy,
                    onClickCard = { editingProfile = profile },
                    onQuickLaunch = {
                        if (isPremium) {
                            vm.applyProfile(profile, launchAfter = true)
                        } else {
                            vm.launchGameDirect(profile)
                        }
                    }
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
                reportedGameFps = gameFpsHints[profile.packageName],
                isPremiumUnlocked = isPremium,
                onSaveAndApply = { updated, launch ->
                    editingProfile = null
                    if (isPremium) {
                        vm.applyProfile(updated, launchAfter = launch)
                    } else {
                        onRequirePremium(PremiumFeature.PER_APP_PROFILE)
                    }
                },
                onLaunchStandard = {
                    editingProfile = null
                    vm.launchGameDirect(profile)
                },
                onOptimizeArt = {
                    editingProfile = null
                    if (isPremium) {
                        vm.optimizeArt(profile)
                    } else {
                        onRequirePremium(PremiumFeature.ART_OPTIMIZER)
                    }
                },
                onReset = {
                    editingProfile = null
                    if (isPremium) {
                        vm.resetProfile(profile)
                    } else {
                        onRequirePremium(PremiumFeature.PER_APP_PROFILE)
                    }
                },
                onHide = {
                    editingProfile = null
                    vm.hideFromHome(profile.packageName)
                }
            )
        }
    }

    if (showConsoleSetup) {
        val consoleSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showConsoleSetup = false },
            sheetState = consoleSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ConsoleSetupSheet(
                initialOptions = consoleOptions,
                caps = caps,
                installedApps = installedApps,
                isConnected = activeBackend != ActiveBackend.NONE,
                isBusy = isBusy,
                onOpenConnection = {
                    showConsoleSetup = false
                    onOpenConnection()
                },
                onActivateConsole = { chosenOptions ->
                    showConsoleSetup = false
                    vm.saveConsoleOptions(chosenOptions)
                    // Immediately launch GameConsoleActivity in sensorLandscape to play Yonbox CONSOLE startup boot!
                    context.startActivity(
                        Intent(context, GameConsoleActivity::class.java).apply {
                            putExtra(GameConsoleActivity.EXTRA_AUTO_BOOT_CONSOLE, true)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun YonboxConsoleEntryCard(
    consoleActive: Boolean,
    pendingThawCount: Int,
    targetHz: Int,
    isConnected: Boolean,
    isBusy: Boolean,
    onOpenSetupOrConsole: () -> Unit,
    onOpenConsolePremiumInfo: () -> Unit,
    onExitConsole: () -> Unit,
    onThawPending: () -> Unit
) {
    Surface(
        onClick = onOpenSetupOrConsole,
        shape = RoundedCornerShape(16.dp),
        color = YonboxColors.BrandNavy,
        border = BorderStroke(
            1.2.dp,
            if (consoleActive) YonboxColors.Emerald.copy(alpha = 0.7f)
            else YonboxColors.BrandBlue.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = YonboxIcons.Gamepad,
                    contentDescription = null,
                    tint = YonboxColors.BrandBlueBright,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Yonbox Console",
                    style = MaterialTheme.typography.titleMedium,
                    color = YonboxColors.NeutralWhite,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = when {
                        consoleActive -> YonboxColors.Emerald.copy(alpha = 0.22f)
                        isConnected -> YonboxColors.Emerald.copy(alpha = 0.22f)
                        else -> YonboxColors.BrandBlue.copy(alpha = 0.30f)
                    }
                ) {
                    Text(
                        text = when {
                            consoleActive -> "AKTIF · ${targetHz}Hz"
                            isConnected -> "PREMIUM"
                            else -> "LITE · TANPA ADB"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (consoleActive || isConnected) YonboxColors.Emerald else YonboxColors.BrandBlueBright,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = when {
                    consoleActive ->
                        "Mode Konsol aktif — Home & navigasi terkunci ke Yonbox Console. GPU, CPU & jaringan difokuskan penuh."
                    isConnected ->
                        "Mode konsol layar penuh khusus game. Mengisolasi app lain, memblokir notifikasi, dan dilengkapi Yonbox Sidekick."
                    else ->
                        "Langsung buka Yonbox Console Lite (rak game layar penuh & telemetri) tanpa ADB. Isolasi penuh tersedia di mode Premium."
                },
                style = MaterialTheme.typography.bodySmall,
                color = YonboxColors.NeutralWhite.copy(alpha = 0.78f)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenSetupOrConsole,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(YonboxIcons.Play, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            consoleActive -> "Buka Konsol"
                            isConnected -> "Masuk Konsol"
                            else -> "Buka Console Lite"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (consoleActive) {
                    OutlinedButton(
                        onClick = onExitConsole,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, YonboxColors.Coral.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            text = "Keluar Konsol",
                            style = MaterialTheme.typography.labelLarge,
                            color = YonboxColors.Coral
                        )
                    }
                } else if (pendingThawCount > 0) {
                    OutlinedButton(
                        onClick = onThawPending,
                        enabled = !isBusy && isConnected,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, YonboxColors.Amber.copy(alpha = 0.75f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            text = "Cairkan $pendingThawCount App",
                            style = MaterialTheme.typography.labelLarge,
                            color = YonboxColors.Amber
                        )
                    }
                } else if (!isConnected) {
                    OutlinedButton(
                        onClick = onOpenConsolePremiumInfo,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, YonboxColors.Amber.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(
                            YonboxIcons.Crown,
                            contentDescription = null,
                            tint = YonboxColors.Amber,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Isolasi Penuh",
                            style = MaterialTheme.typography.labelSmall,
                            color = YonboxColors.Amber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleSetupSheet(
    initialOptions: ConsoleModeOptions,
    caps: DeviceCapabilities,
    installedApps: List<InstalledAppInfo>,
    isConnected: Boolean,
    isBusy: Boolean,
    onOpenConnection: () -> Unit,
    onActivateConsole: (ConsoleModeOptions) -> Unit
) {
    val rates = caps.supportedRefreshRates.ifEmpty { listOf(60) }
    var targetHz by remember {
        mutableStateOf(
            if (initialOptions.targetHz in rates) initialOptions.targetHz else (rates.maxOrNull() ?: 60)
        )
    }
    var wildBoost by remember { mutableStateOf(initialOptions.wildBoost) }
    var focusNetwork by remember { mutableStateOf(initialOptions.focusNetwork) }
    var focusDnd by remember { mutableStateOf(initialOptions.focusDnd) }
    var totalSilenceDnd by remember { mutableStateOf(initialOptions.totalSilenceDnd) }
    var freezeOtherApps by remember { mutableStateOf(initialOptions.freezeOtherApps) }
    var lockStatusBarShade by remember { mutableStateOf(initialOptions.lockStatusBarShade) }
    var enableSidekick by remember { mutableStateOf(initialOptions.enableSidekickOverlay) }
    var keepBg by remember { mutableStateOf(initialOptions.keepBackgroundPackages) }
    var extraShelf by remember { mutableStateOf(initialOptions.extraConsoleShelfPackages) }
    var showExceptionsPicker by remember { mutableStateOf(false) }

    val nonGames = remember(installedApps) { installedApps.filter { !it.isGame } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(YonboxIcons.Gamepad, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Masuk Yonbox Console", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        if (!isConnected) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ADB / Shizuku belum terhubung. Koneksi wajib aktif agar Yonbox bisa mengunci tombol Home & Recents serta mengisolasi app latar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FilledTonalButton(onClick = onOpenConnection) {
                        Text("Buka Tab Koneksi")
                    }
                }
            }
        }

        Text("Target Refresh Rate Layar", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rates.forEach { hz ->
                FilterChip(
                    selected = targetHz == hz,
                    onClick = { targetHz = hz },
                    label = { Text("${hz}Hz") }
                )
            }
        }

        Text("Mode Performa", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !wildBoost,
                onClick = { wildBoost = false },
                label = { Text("Adem · Seimbang") }
            )
            FilterChip(
                selected = wildBoost,
                onClick = { wildBoost = true },
                label = { Text("Booster Maks") }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Fokus Jaringan Game", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Batasi data latar app lain & tunda scan Wi-Fi/BLE",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = focusNetwork, onCheckedChange = { focusNetwork = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Bekukan Semua App Lain (Total)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Bekukan app pihak ketiga & bawaan non-inti (Chrome/YT/WA) kecuali Pengecualian",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = freezeOtherApps, onCheckedChange = { freezeOtherApps = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Blokir Swipe Notifikasi & Control Center", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Matikan tarikan atas-ke-bawah; kontrol Wi-Fi, BT & layar pindah ke Yonbox Sidekick",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = lockStatusBarShade, onCheckedChange = { lockStatusBarShade = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Yonbox Sidekick (Sidebar Game)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Handle tipis di tepi layar untuk Wi-Fi, BT, kecerahan & Floating Window app pengecualian",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = enableSidekick, onCheckedChange = { enableSidekick = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Blokir Notifikasi Penuh (4-Lapis)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Matikan pop-up heads-up, chat bubbles, suara & getar notifikasi",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = focusDnd, onCheckedChange = { focusDnd = it })
        }

        if (focusDnd) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Senyap Mutlak (Blokir Alarm juga)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        "Gunakan DND 'none' alih-alih 'alarms'",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = totalSilenceDnd, onCheckedChange = { totalSilenceDnd = it })
            }
        }

        Surface(
            onClick = { showExceptionsPicker = !showExceptionsPicker },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pengecualian & App Rak Non-Game", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "${keepBg.size} tetap aktif di latar · ${extraShelf.size} tampil di Rak Konsol",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    if (showExceptionsPicker) YonboxIcons.ChevronUp else YonboxIcons.ChevronDown,
                    contentDescription = null
                )
            }
        }

        if (showExceptionsPicker && nonGames.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                nonGames.take(40).forEach { appInfo ->
                    val inBg = appInfo.packageName in keepBg
                    val inShelf = appInfo.packageName in extraShelf
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconBitmap(packageName = appInfo.packageName, size = 26.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = appInfo.label,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = inBg,
                                onCheckedChange = { chk ->
                                    keepBg = if (chk) keepBg + appInfo.packageName else keepBg - appInfo.packageName
                                }
                            )
                            Text("Latar", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.width(4.dp))
                            Checkbox(
                                checked = inShelf,
                                onCheckedChange = { chk ->
                                    extraShelf = if (chk) extraShelf + appInfo.packageName else extraShelf - appInfo.packageName
                                }
                            )
                            Text("Rak", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                onActivateConsole(
                    ConsoleModeOptions(
                        targetHz = targetHz,
                        wildBoost = wildBoost,
                        focusNetwork = focusNetwork,
                        focusDnd = focusDnd,
                        totalSilenceDnd = totalSilenceDnd,
                        freezeOtherApps = freezeOtherApps,
                        lockStatusBarShade = lockStatusBarShade,
                        enableSidekickOverlay = enableSidekick,
                        keepBackgroundPackages = keepBg,
                        extraConsoleShelfPackages = extraShelf
                    )
                )
            },
            enabled = isConnected && !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(YonboxIcons.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Aktifkan & Masuk Yonbox Console")
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun MinimalGameRow(
    profile: AppProfile,
    caps: DeviceCapabilities,
    telemetry: DeviceTelemetry,
    reportedGameFps: Int?,
    isPremiumUnlocked: Boolean,
    enabled: Boolean,
    onClickCard: () -> Unit,
    onQuickLaunch: () -> Unit
) {
    val resolved = remember(profile, telemetry.batteryTempC, telemetry.batteryLevel, telemetry.isCharging, telemetry.displayWidth, reportedGameFps) {
        SmartModeEngine.resolve(profile, caps, telemetry, reportedGameFps)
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
                    if (!isPremiumUnlocked) {
                        StandardBadge(text = "Standar")
                        Text(
                            text = "Buka langsung · Profil butuh ADB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        MinimalBadge(
                            text = profile.smartMode.label,
                            highlighted = profile.smartMode != SmartProfileMode.NORMAL,
                            isSuccess = active
                        )
                        val summary = if (profile.smartMode == SmartProfileMode.NORMAL) {
                            "Maks ${resolved.maxSupportedFps} FPS"
                        } else {
                            buildString {
                                append(if (resolved.downscale == DownscalePreset.ORIGINAL) "Asli" else resolved.downscale.shortLabel)
                                if (resolved.fpsTarget != FpsTarget.DEFAULT) {
                                    append(" · ")
                                    append(resolved.fpsTarget.label)
                                }
                            }
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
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
                    imageVector = YonboxIcons.Play,
                    contentDescription = if (isPremiumUnlocked) "Apply & Buka" else "Buka Game",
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
    reportedGameFps: Int?,
    isPremiumUnlocked: Boolean,
    onSaveAndApply: (AppProfile, Boolean) -> Unit,
    onLaunchStandard: () -> Unit,
    onOptimizeArt: () -> Unit,
    onReset: () -> Unit,
    onHide: () -> Unit
) {
    var smartMode by remember { mutableStateOf(initial.smartMode) }
    var downscale by remember { mutableStateOf(initial.downscale) }
    var fpsTarget by remember { mutableStateOf(initial.fpsTarget) }
    var unlockAllFps by remember { mutableStateOf(initial.unlockAllFpsOptions) }

    val previewProfile = initial.copy(
        smartMode = smartMode,
        downscale = downscale,
        fpsTarget = fpsTarget,
        unlockAllFpsOptions = unlockAllFps
    )
    val resolved = SmartModeEngine.resolve(previewProfile, caps, telemetry, reportedGameFps)
    val (rw, rh) = resolved.downscale.scaledResolution(telemetry.displayWidth, telemetry.displayHeight)
    val savings = resolved.downscale.gpuPixelSavingsPercent()
    val deviceMaxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
    val allowedMaxFps = if (unlockAllFps) deviceMaxHz else resolved.maxSupportedFps

    val availableFpsTargets = FpsTarget.entries.filter { target ->
        target == FpsTarget.DEFAULT || target.fps <= allowedMaxFps
    }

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
                Text(
                    text = "Khusus app ini · Maks terdeteksi ${resolved.maxSupportedFps} FPS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onHide) {
                Icon(YonboxIcons.EyeOff, contentDescription = "Sembunyikan", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Smart Mode Selector (5 Per-App Modes)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Mode Profil App", style = MaterialTheme.typography.labelLarge)
            PremiumBadge(unlocked = isPremiumUnlocked, compact = !isPremiumUnlocked)
        }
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
                        { Icon(YonboxIcons.Sparkles, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    } else null,
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Per-App Adaptive Preview Card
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
                Text(
                    text = if (resolved.downscale == DownscalePreset.ORIGINAL) {
                        "Resolusi asli (${telemetry.displayWidth}×${telemetry.displayHeight}) · Pengaturan sistem tidak diubah"
                    } else {
                        "Render ${rw}×${rh} (-$savings% piksel GPU) · Pengaturan sistem tidak diubah"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Manual Per-App Scale & FPS Controls (shown ONLY in Kustom mode)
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
                availableFpsTargets.forEach { target ->
                    FilterChip(
                        selected = resolved.fpsTarget == target,
                        onClick = { fpsTarget = target },
                        enabled = caps.supportsGameManager,
                        label = { Text(target.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (deviceMaxHz > resolved.maxSupportedFps) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Buka opsi hingga ${deviceMaxHz} FPS", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Game terdeteksi mentok ${resolved.maxSupportedFps} FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = unlockAllFps, onCheckedChange = { unlockAllFps = it })
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = onOptimizeArt,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(
                    imageVector = if (isPremiumUnlocked) YonboxIcons.Bolt else YonboxIcons.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("ART Anti-Stutter", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(YonboxIcons.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset Normal", style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (isPremiumUnlocked) {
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
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onSaveAndApply(previewProfile, false) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(YonboxIcons.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Terapkan", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onLaunchStandard,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(YonboxIcons.Play, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Buka Game")
                }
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
                    leadingIcon = { Icon(YonboxIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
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
    var bitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(packageName) {
        bitmap = withContext(Dispatchers.IO) {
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
