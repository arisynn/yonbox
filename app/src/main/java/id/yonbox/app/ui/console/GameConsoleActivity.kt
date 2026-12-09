package id.yonbox.app.ui.console

import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import id.yonbox.app.YonboxApp
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.ArtworkSource
import id.yonbox.app.data.ConsoleArtworkState
import id.yonbox.app.data.ConsolePalette
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.InstalledAppInfo
import id.yonbox.app.data.SmartProfileMode
import id.yonbox.app.data.ThemeMode
import id.yonbox.app.domain.ConsoleModeOptions
import id.yonbox.app.domain.ConsoleModeSnapshot
import id.yonbox.app.domain.SmartModeEngine
import id.yonbox.app.service.ConsoleGuardService
import id.yonbox.app.ui.components.YonboxIcons
import id.yonbox.app.ui.components.YonboxWordmark
import id.yonbox.app.ui.screens.AppIconBitmap
import id.yonbox.app.ui.screens.YonboxSplashScreen
import id.yonbox.app.ui.theme.YonboxColors
import id.yonbox.app.ui.theme.YonboxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GameConsoleActivity : ComponentActivity() {

    private val app: YonboxApp
        get() = application as YonboxApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveConsoleWindow()

        // Lock Android Back button inside Console Mode so accidental presses don't exit
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                Toast.makeText(
                    this@GameConsoleActivity,
                    "Home & Back dikunci. Tekan Keluar Konsol di kanan atas untuk keluar.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        val autoBoot = intent?.getBooleanExtra(EXTRA_AUTO_BOOT_CONSOLE, false) == true

        setContent {
            YonboxTheme(themeMode = ThemeMode.DARK) {
                YonboxConsoleScreen(
                    app = app,
                    autoBootOnLaunch = autoBoot,
                    onExitFinished = {
                        finish()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveConsoleWindow()
        ConsoleGuardService.isPickingWallpaper = false
        app.controller.markConsoleShelfForeground()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveConsoleWindow()
    }

    private fun enableImmersiveConsoleWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        const val EXTRA_AUTO_BOOT_CONSOLE = "extra_auto_boot_console"
    }
}

@Composable
private fun YonboxConsoleScreen(
    app: YonboxApp,
    autoBootOnLaunch: Boolean,
    onExitFinished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val consoleSnapshot by app.repository.consoleSnapshot.collectAsState()
    val savedOptions by app.repository.consoleOptions.collectAsState()
    val profiles by app.repository.profiles.collectAsState()

    val options = if (consoleSnapshot.active) consoleSnapshot.options else savedOptions

    var showBootSplash by remember { mutableStateOf(autoBootOnLaunch && !consoleSnapshot.active) }
    var bootStatusText by remember { mutableStateOf("Menyiapkan Yonbox Console...") }
    var isBootReady by remember { mutableStateOf(!showBootSplash) }

    LaunchedEffect(showBootSplash) {
        if (showBootSplash && !consoleSnapshot.active) {
            val res = app.controller.enterConsoleMode(savedOptions) { step ->
                bootStatusText = step
            }
            if (res.success) {
                isBootReady = true
            } else {
                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                onExitFinished()
            }
        }
    }

    var allInstalledApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var selectedPkg by remember { mutableStateOf<String?>(null) }
    var artworkRefreshNonce by remember { mutableIntStateOf(0) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var isActionBusy by remember { mutableStateOf(false) }

    var showExceptionsDialog by remember { mutableStateOf(false) }
    var showProfileDialogFor by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }

    // Live telemetry (battery, temp, clock, ping)
    var clockText by remember { mutableStateOf(formatClockNow()) }
    var batteryTempC by remember { mutableStateOf(0f) }
    var batteryLevel by remember { mutableIntStateOf(0) }
    var pingMs by remember { mutableStateOf<Int?>(null) }

    // Auto-close GameConsoleActivity cleanly if exited from notification button while open
    var wasActiveOnce by remember { mutableStateOf(consoleSnapshot.active) }
    LaunchedEffect(consoleSnapshot.active) {
        if (consoleSnapshot.active) {
            wasActiveOnce = true
        } else if (wasActiveOnce && !isActionBusy) {
            onExitFinished()
        }
    }

    LaunchedEffect(Unit) {
        allInstalledApps = app.repository.loadLaunchableApps()
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            clockText = formatClockNow()
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                if (lvl >= 0) batteryLevel = ((lvl * 100f) / scale).toInt()
                if (tempTenths > 0) batteryTempC = tempTenths / 10f
            }
            val pingRes = app.controller.measureNetworkPing()
            if (pingRes != null) pingMs = pingRes.first
            delay(10_000L)
        }
    }

    // Auto-dismiss HUD toast banner
    LaunchedEffect(bannerMessage) {
        if (bannerMessage != null) {
            delay(2_800L)
            bannerMessage = null
        }
    }

    val shelfApps = remember(allInstalledApps, options.extraConsoleShelfPackages, profiles) {
        val profileOrder = profiles.mapIndexed { idx, p -> p.packageName to idx }.toMap()
        allInstalledApps
            .filter { it.isGame || it.packageName in options.extraConsoleShelfPackages }
            .sortedWith(
                compareBy<InstalledAppInfo>(
                    { !it.isGame },
                    { profileOrder[it.packageName] ?: Int.MAX_VALUE },
                    { it.label.lowercase() }
                )
            )
    }

    LaunchedEffect(shelfApps) {
        if (selectedPkg == null || shelfApps.none { it.packageName == selectedPkg }) {
            selectedPkg = shelfApps.firstOrNull()?.packageName
        }
    }

    val selectedApp = shelfApps.firstOrNull { it.packageName == selectedPkg }
    val selectedProfile = remember(selectedApp, profiles) {
        selectedApp?.let { appInfo ->
            profiles.firstOrNull { it.packageName == appInfo.packageName }
                ?: AppProfile(packageName = appInfo.packageName, appLabel = appInfo.label)
        }
    }

    val artworkState by produceState<ConsoleArtworkState?>(
        initialValue = null,
        selectedPkg,
        artworkRefreshNonce
    ) {
        val pkg = selectedPkg
        if (pkg == null) {
            value = null
        } else {
            // Instant local tier 1 / cached tier 2 / icon palette first, then background Play Store fetch
            val quick = app.consoleArtworkRepository.loadArtwork(pkg, allowRemoteFetch = false)
            value = quick
            if (quick.wallpaper == null) {
                value = app.consoleArtworkRepository.loadArtwork(pkg, allowRemoteFetch = true)
            }
        }
    }

    // Quietly prefetch neighbors for zero-stutter ribbon swiping
    LaunchedEffect(selectedPkg, shelfApps) {
        val idx = shelfApps.indexOfFirst { it.packageName == selectedPkg }
        if (idx >= 0) {
            listOf(idx - 1, idx + 1, idx + 2)
                .filter { it in shelfApps.indices }
                .forEach { neighborIdx ->
                    val npkg = shelfApps[neighborIdx].packageName
                    app.consoleArtworkRepository.loadArtwork(npkg, allowRemoteFetch = true)
                }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        ConsoleGuardService.isPickingWallpaper = false
        val pkg = selectedPkg ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = app.consoleArtworkRepository.saveCustomWallpaper(pkg, uri)
            if (saved) {
                artworkRefreshNonce++
                bannerMessage = "Wallpaper kustom disimpan!"
            } else {
                bannerMessage = "Gagal memuat gambar dari galeri."
            }
        }
    }

    val currentTelemetry = remember(batteryTempC, batteryLevel, options.targetHz, pingMs) {
        DeviceTelemetry(
            batteryTempC = batteryTempC,
            batteryLevel = batteryLevel,
            refreshRateHz = options.targetHz,
            pingMs = pingMs
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YonboxColors.BrandNavy)
    ) {
        // === 1. FULL-BLEED PS5 HERO BACKDROP ===
        PS5HeroBackdrop(
            selectedPackage = selectedPkg,
            artworkState = artworkState
        )

        // === 2. MAIN LANDSCAPE CONSOLE STAGE ===
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Top HUD Bar
            ConsoleTopHudBar(
                consoleActive = consoleSnapshot.active,
                options = options,
                clockText = clockText,
                batteryLevel = batteryLevel,
                batteryTempC = batteryTempC,
                pingMs = pingMs,
                isBusy = isActionBusy,
                onCleanRam = {
                    if (!isActionBusy) {
                        isActionBusy = true
                        scope.launch {
                            val res = app.controller.cleanConsoleBackgroundRam()
                            bannerMessage = res.message
                            isActionBusy = false
                        }
                    }
                },
                onOpenExceptions = { showExceptionsDialog = true },
                onRequestExit = { showExitConfirmDialog = true }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // PS5 Horizontal Game & App Ribbon
            if (shelfApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Surface(
                        onClick = { showExceptionsDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(YonboxIcons.Plus, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Belum ada game terdeteksi · Ketuk untuk tambah app ke Rak Konsol",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(shelfApps, key = { it.packageName }) { item ->
                        val isSelected = item.packageName == selectedPkg
                        PS5RibbonTile(
                            appInfo = item,
                            isSelected = isSelected,
                            onClick = { selectedPkg = item.packageName }
                        )
                    }
                    item(key = "__add_shelf_app__") {
                        Surface(
                            onClick = { showExceptionsDialog = true },
                            modifier = Modifier.size(80.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.07f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    YonboxIcons.Plus,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "App Rak",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Lower-Left Hero Info + Action Bar
            if (selectedApp != null && selectedProfile != null) {
                PS5HeroFooter(
                    appInfo = selectedApp,
                    profile = selectedProfile,
                    artworkSource = artworkState?.source ?: ArtworkSource.ICON_AMBIENT_FALLBACK,
                    options = options,
                    isBusy = isActionBusy,
                    onPlay = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            scope.launch {
                                val res = app.controller.launchGameFromConsole(
                                    packageName = selectedApp.packageName,
                                    telemetry = currentTelemetry,
                                    reportedGameFps = null
                                )
                                if (!res.success) bannerMessage = res.message
                                isActionBusy = false
                            }
                        }
                    },
                    onOpenProfile = { showProfileDialogFor = selectedApp },
                    onPickWallpaper = {
                        ConsoleGuardService.isPickingWallpaper = true
                        galleryPickerLauncher.launch("image/*")
                    },
                    onClearCustomWallpaper = {
                        scope.launch {
                            app.consoleArtworkRepository.clearCustomWallpaper(selectedApp.packageName)
                            artworkRefreshNonce++
                            bannerMessage = "Wallpaper kustom dihapus, kembali ke Play Store / tema."
                        }
                    }
                )
            }
        }

        // === 3. INLINE FLOATING HUD STATUS BANNER ===
        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF0E1742).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, YonboxColors.BrandBlueBright.copy(alpha = 0.55f))
            ) {
                Text(
                    text = bannerMessage.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }

        // === 3B. LANDSCAPE STARTUP BOOT ANIMATION OVERLAY (Yonbox -> CONSOLE + SFX) ===
        if (showBootSplash) {
            YonboxSplashScreen(
                isConsoleBoot = true,
                bootStatusText = bootStatusText,
                isBootReady = isBootReady,
                onFinished = { showBootSplash = false }
            )
        }
    }

    // === 4. CONSOLE EXCEPTIONS DIALOG (Shelf + Keep Running Background + Live Thaw for Sidekick) ===
    if (showExceptionsDialog) {
        ConsoleExceptionsDialog(
            allApps = allInstalledApps,
            currentOptions = options,
            onDismiss = { showExceptionsDialog = false },
            onSave = { updated ->
                showExceptionsDialog = false
                isActionBusy = true
                scope.launch {
                    val res = app.controller.updateActiveConsoleExceptions(updated)
                    bannerMessage = res.message
                    isActionBusy = false
                }
            }
        )
    }

    // === 5. PER-GAME PROFILE SHEET IN DARK CONSOLE STYLE ===
    val editApp = showProfileDialogFor
    if (editApp != null) {
        val currentProf = profiles.firstOrNull { it.packageName == editApp.packageName }
            ?: AppProfile(packageName = editApp.packageName, appLabel = editApp.label)
        ConsoleProfileDialog(
            profile = currentProf,
            telemetry = currentTelemetry,
            capabilities = app.controller.capabilities,
            onDismiss = { showProfileDialogFor = null },
            onApplyAndSave = { updated ->
                app.repository.upsertProfile(updated)
                showProfileDialogFor = null
                isActionBusy = true
                scope.launch {
                    val res = app.controller.applyProfile(updated, currentTelemetry, launchAfter = false)
                    bannerMessage = res.message
                    isActionBusy = false
                }
            },
            onReset = {
                showProfileDialogFor = null
                isActionBusy = true
                scope.launch {
                    val res = app.controller.resetProfile(currentProf)
                    bannerMessage = res.message
                    isActionBusy = false
                }
            }
        )
    }

    // === 6. EXIT CONSOLE CONFIRMATION ===
    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isActionBusy) showExitConfirmDialog = false },
            containerColor = Color(0xFF0E1742),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCFD9F5),
            title = { Text("Keluar dari Yonbox Console?") },
            text = {
                Text(
                    "Launcher Home HP, tombol Recents, kebijakan jaringan, background apps, dan animasi sistem akan dipulihkan kembali ke normal."
                )
            },
            confirmButton = {
                Button(
                    enabled = !isActionBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = YonboxColors.Coral),
                    onClick = {
                        isActionBusy = true
                        scope.launch {
                            val res = app.controller.exitConsoleMode()
                            showExitConfirmDialog = false
                            isActionBusy = false
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                            onExitFinished()
                        }
                    }
                ) {
                    Text(if (isActionBusy) "Memulihkan..." else "Ya, Keluar Konsol", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isActionBusy,
                    onClick = { showExitConfirmDialog = false }
                ) {
                    Text("Batal", color = Color.White.copy(alpha = 0.8f))
                }
            }
        )
    }
}

@Composable
private fun PS5HeroBackdrop(
    selectedPackage: String?,
    artworkState: ConsoleArtworkState?
) {
    val context = LocalContext.current
    val palette = artworkState?.palette ?: ConsolePalette(0xFF080F32.toInt(), 0xFF0554F7.toInt())
    val primaryColor = Color(palette.primaryColor)
    val accentColor = Color(palette.accentColor)

    Crossfade(
        targetState = artworkState,
        animationSpec = tween(durationMillis = 480),
        label = "ps5_backdrop"
    ) { state ->
        Box(modifier = Modifier.fillMaxSize()) {
            val bmp = state?.wallpaper
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Tier 3 PS5 Ambient Radial Spotlight + Translucent High-Res Icon Watermark
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.42f),
                                    primaryColor.copy(alpha = 0.85f),
                                    YonboxColors.BrandNavy
                                ),
                                center = Offset(x = 1250f, y = 240f),
                                radius = 1200f
                            )
                        )
                )
                if (selectedPackage != null) {
                    val watermarkBmp by produceState<ImageBitmap?>(initialValue = null, selectedPackage) {
                        value = withContext(Dispatchers.IO) {
                            runCatching {
                                val drawable = context.packageManager.getApplicationIcon(selectedPackage)
                                val bmpOut = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                                    drawable.bitmap
                                } else {
                                    val w = drawable.intrinsicWidth.coerceIn(128, 256)
                                    val h = drawable.intrinsicHeight.coerceIn(128, 256)
                                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                        val c = Canvas(it)
                                        drawable.setBounds(0, 0, c.width, c.height)
                                        drawable.draw(c)
                                    }
                                }
                                bmpOut.asImageBitmap()
                            }.getOrNull()
                        }
                    }
                    if (watermarkBmp != null) {
                        Image(
                            bitmap = watermarkBmp!!,
                            contentDescription = null,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 72.dp, top = 24.dp)
                                .size(250.dp)
                                .alpha(0.16f)
                                .clip(RoundedCornerShape(48.dp))
                        )
                    }
                }
            }

            // Dual cinematic dark vignette overlays for legible white PS5 typography
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to YonboxColors.BrandNavy.copy(alpha = 0.94f),
                            0.46f to YonboxColors.BrandNavy.copy(alpha = 0.58f),
                            1.0f to YonboxColors.BrandNavy.copy(alpha = 0.16f)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to YonboxColors.BrandNavy.copy(alpha = 0.72f),
                            0.25f to Color.Transparent,
                            0.62f to YonboxColors.BrandNavy.copy(alpha = 0.45f),
                            1.0f to YonboxColors.BrandNavy.copy(alpha = 0.94f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun ConsoleTopHudBar(
    consoleActive: Boolean,
    options: ConsoleModeOptions,
    clockText: String,
    batteryLevel: Int,
    batteryTempC: Float,
    pingMs: Int?,
    isBusy: Boolean,
    onCleanRam: () -> Unit,
    onOpenExceptions: () -> Unit,
    onRequestExit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Brand + Compact Lock Badge (never crowds the right Exit pill)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            YonboxWordmark(height = 16.dp)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = YonboxColors.BrandBlue
            ) {
                Text(
                    text = "CONSOLE",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (consoleActive) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = YonboxColors.Emerald.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, YonboxColors.Emerald.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            YonboxIcons.Lock,
                            contentDescription = null,
                            tint = YonboxColors.Emerald,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Isolasi Penuh",
                            color = Color(0xFFA7F3D0),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        // Right: Tools + Telemetry + Exit Pill (guaranteed unclipped)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = YonboxColors.BrandBlueBright
                )
            }

            HudPillButton(
                icon = YonboxIcons.Broom,
                label = "RAM",
                onClick = onCleanRam
            )
            HudPillButton(
                icon = YonboxIcons.PerApp,
                label = "Pengecualian",
                onClick = onOpenExceptions
            )

            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color.White.copy(alpha = 0.10f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${options.targetHz}Hz",
                        color = YonboxColors.BrandBlueBright,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (batteryLevel > 0) {
                        Text(
                            text = "$batteryLevel%",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (batteryTempC > 0f) {
                        Text(
                            text = "${"%.1f".format(Locale.US, batteryTempC)}°C",
                            color = if (batteryTempC >= 42f) YonboxColors.Amber else Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (pingMs != null) {
                        Text(
                            text = "${pingMs}ms",
                            color = if (pingMs < 60) YonboxColors.Emerald else YonboxColors.Amber,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        text = clockText,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Surface(
                onClick = onRequestExit,
                shape = RoundedCornerShape(99.dp),
                color = YonboxColors.Coral.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, YonboxColors.Coral.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        YonboxIcons.Restore,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Keluar",
                        color = Color(0xFFFEE2E2),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HudPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        color = Color.White.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun PS5RibbonTile(
    appInfo: InstalledAppInfo,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val tileSize by animateDpAsState(
        targetValue = if (isSelected) 102.dp else 78.dp,
        animationSpec = tween(durationMillis = 220),
        label = "ps5_tile_size"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(tileSize)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    if (isSelected) Color.White.copy(alpha = 0.16f)
                    else Color.White.copy(alpha = 0.06f)
                )
                .border(
                    width = if (isSelected) 2.2.dp else 1.dp,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(22.dp)
                )
                .padding(if (isSelected) 8.dp else 6.dp),
            contentAlignment = Alignment.Center
        ) {
            AppIconBitmap(
                packageName = appInfo.packageName,
                size = if (isSelected) 76.dp else 58.dp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSelected) appInfo.label else "",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(106.dp)
        )
    }
}

@Composable
private fun PS5HeroFooter(
    appInfo: InstalledAppInfo,
    profile: AppProfile,
    artworkSource: ArtworkSource,
    options: ConsoleModeOptions,
    isBusy: Boolean,
    onPlay: () -> Unit,
    onOpenProfile: () -> Unit,
    onPickWallpaper: () -> Unit,
    onClearCustomWallpaper: () -> Unit
) {
    val artTag = when (artworkSource) {
        ArtworkSource.CUSTOM_GALLERY -> "Wallpaper Kustom"
        ArtworkSource.PLAY_STORE_CACHE -> "Play Store HD"
        ArtworkSource.ICON_AMBIENT_FALLBACK -> "Tema Ikon"
    }
    val fpsTag = if (profile.fpsTarget != FpsTarget.DEFAULT) profile.fpsTarget.label else "${options.targetHz}Hz Konsol"
    val modeTag = "${profile.smartMode.label} · ${profile.downscale.shortLabel}"

    Column(
        modifier = Modifier
            .fillMaxWidth(0.68f)
            .padding(bottom = 4.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeroBadge(
                text = if (appInfo.isGame) "GAME" else "APP PILIHAN",
                bg = YonboxColors.BrandBlue.copy(alpha = 0.85f)
            )
            HeroBadge(
                text = artTag,
                bg = Color.White.copy(alpha = 0.14f)
            )
            HeroBadge(
                text = fpsTag,
                bg = YonboxColors.Emerald.copy(alpha = 0.24f)
            )
            HeroBadge(
                text = modeTag,
                bg = Color.White.copy(alpha = 0.12f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = appInfo.label,
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 34.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Primary PlayStation-style Launch Button
            Button(
                onClick = onPlay,
                enabled = !isBusy,
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = YonboxColors.BrandNavy
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(YonboxIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "MAINKAN",
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }

            // Secondary Profile Config Pill
            OutlinedButton(
                onClick = onOpenProfile,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = Color.White
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(YonboxIcons.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Atur Profil")
            }

            // Tertiary Custom Wallpaper Picker
            OutlinedButton(
                onClick = onPickWallpaper,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White.copy(alpha = 0.10f),
                    contentColor = Color.White
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(YonboxIcons.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Wallpaper")
            }

            if (artworkSource == ArtworkSource.CUSTOM_GALLERY) {
                TextButton(onClick = onClearCustomWallpaper) {
                    Text("Reset WP", color = Color(0xFFFCA5A5))
                }
            }
        }
    }
}

@Composable
private fun HeroBadge(text: String, bg: Color) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = bg
    ) {
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ConsoleExceptionsDialog(
    allApps: List<InstalledAppInfo>,
    currentOptions: ConsoleModeOptions,
    onDismiss: () -> Unit,
    onSave: (ConsoleModeOptions) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var shelfSet by remember { mutableStateOf(currentOptions.extraConsoleShelfPackages) }
    var keepBgSet by remember { mutableStateOf(currentOptions.keepBackgroundPackages) }

    val nonGames = remember(allApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allApps.filter { app ->
            !app.isGame && (q.isEmpty() || app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q))
        }
    }

    val allCandidates = remember(allApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allApps.filter { app ->
            q.isEmpty() || app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E1742),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Pengecualian Yonbox Console") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color(0xFF162259),
                    contentColor = Color.White
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Tampil di Rak (${shelfSet.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Aktif di Latar (${keepBgSet.size})") }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari aplikasi...", color = Color(0xFF98A7D1)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (selectedTab == 0) {
                        "Default rak hanya berisi Game. Centang app tambahan jika ingin muncul di rak PS5."
                    } else {
                        "App yang dicentang tidak akan di-force-stop dan jaringan tetap diizinkan (misal Discord / Musik)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF98A7D1)
                )
                Spacer(modifier = Modifier.height(6.dp))

                val listItems = if (selectedTab == 0) nonGames else allCandidates
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(listItems, key = { it.packageName }) { item ->
                        val checked = if (selectedTab == 0) {
                            item.packageName in shelfSet
                        } else {
                            item.packageName in keepBgSet
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (selectedTab == 0) {
                                        shelfSet = if (checked) shelfSet - item.packageName else shelfSet + item.packageName
                                    } else {
                                        keepBgSet = if (checked) keepBgSet - item.packageName else keepBgSet + item.packageName
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (selectedTab == 0) {
                                        shelfSet = if (isChecked) shelfSet + item.packageName else shelfSet - item.packageName
                                    } else {
                                        keepBgSet = if (isChecked) keepBgSet + item.packageName else keepBgSet - item.packageName
                                    }
                                }
                            )
                            AppIconBitmap(packageName = item.packageName, size = 28.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                                Text(
                                    item.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF98A7D1),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = YonboxColors.BrandBlue),
                onClick = {
                    onSave(
                        currentOptions.copy(
                            extraConsoleShelfPackages = shelfSet,
                            keepBackgroundPackages = keepBgSet
                        )
                    )
                }
            ) {
                Text("Simpan", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = Color(0xFF98A7D1))
            }
        }
    )
}

@Composable
private fun ConsoleProfileDialog(
    profile: AppProfile,
    telemetry: DeviceTelemetry,
    capabilities: id.yonbox.app.data.DeviceCapabilities,
    onDismiss: () -> Unit,
    onApplyAndSave: (AppProfile) -> Unit,
    onReset: () -> Unit
) {
    var smartMode by remember { mutableStateOf(profile.smartMode) }
    var downscale by remember { mutableStateOf(profile.downscale) }
    var fpsTarget by remember { mutableStateOf(profile.fpsTarget) }

    val resolvedPreview = remember(smartMode, downscale, fpsTarget, telemetry) {
        SmartModeEngine.resolve(
            profile = profile.copy(
                smartMode = smartMode,
                downscale = downscale,
                fpsTarget = fpsTarget
            ),
            caps = capabilities,
            telemetry = telemetry
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E1742),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Profil ${profile.appLabel}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Mode Pintar", style = MaterialTheme.typography.labelLarge, color = Color(0xFFCFD9F5))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartProfileMode.entries.forEach { mode ->
                        FilterChip(
                            selected = smartMode == mode,
                            onClick = { smartMode = mode },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = YonboxColors.BrandBlue,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                if (smartMode == SmartProfileMode.CUSTOM) {
                    Text("Resolusi Render", style = MaterialTheme.typography.labelLarge, color = Color(0xFFCFD9F5))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DownscalePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = downscale == preset,
                                onClick = { downscale = preset },
                                label = { Text("${preset.shortLabel} (${preset.approxTag})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = YonboxColors.BrandBlue,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Text("Target FPS", style = MaterialTheme.typography.labelLarge, color = Color(0xFFCFD9F5))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FpsTarget.entries.forEach { fps ->
                            FilterChip(
                                selected = fpsTarget == fps,
                                onClick = { fpsTarget = fps },
                                label = { Text(fps.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = YonboxColors.BrandBlue,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF162259)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Preview: ${resolvedPreview.downscale.shortLabel} · ${resolvedPreview.fpsTarget.label}",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = resolvedPreview.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF98A7D1)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = YonboxColors.BrandBlue),
                onClick = {
                    onApplyAndSave(
                        profile.copy(
                            smartMode = smartMode,
                            downscale = downscale,
                            fpsTarget = fpsTarget
                        )
                    )
                }
            ) {
                Text("Simpan & Terapkan", color = Color.White)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onReset) {
                    Text("Reset", color = Color(0xFFFCA5A5))
                }
                TextButton(onClick = onDismiss) {
                    Text("Batal", color = Color(0xFF98A7D1))
                }
            }
        }
    )
}

private fun formatClockNow(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
