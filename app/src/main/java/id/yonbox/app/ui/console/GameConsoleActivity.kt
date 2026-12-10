package id.yonbox.app.ui.console

import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import id.yonbox.app.YonboxApp
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.ConsolePalette
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.InstalledAppInfo
import id.yonbox.app.data.SmartProfileMode
import id.yonbox.app.data.ThemeMode
import id.yonbox.app.domain.ConsoleModeOptions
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

    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveConsoleWindow()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!app.repository.consoleSnapshot.value.active) {
                    finish()
                } else {
                    Toast.makeText(
                        this@GameConsoleActivity,
                        "Tekan Keluar di kanan atas untuk kembali ke sistem normal.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        })

        val autoBoot = intent?.getBooleanExtra(EXTRA_AUTO_BOOT_CONSOLE, false) == true
        val liteMode = intent?.getBooleanExtra(EXTRA_LITE_MODE, false) == true &&
            !app.repository.consoleSnapshot.value.active

        setContent {
            YonboxTheme(themeMode = ThemeMode.DARK) {
                YonboxConsoleScreen(
                    app = app,
                    autoBootOnLaunch = autoBoot,
                    isLiteMode = liteMode,
                    resumeTrigger = resumeTick.intValue,
                    onExitFinished = { finish() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveConsoleWindow()
        ConsoleGuardService.isPickingWallpaper = false
        app.controller.markConsoleShelfForeground()
        resumeTick.intValue++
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
        const val EXTRA_LITE_MODE = "extra_lite_mode"
    }
}

@Composable
private fun YonboxConsoleScreen(
    app: YonboxApp,
    autoBootOnLaunch: Boolean,
    isLiteMode: Boolean,
    resumeTrigger: Int,
    onExitFinished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val consoleSnapshot by app.repository.consoleSnapshot.collectAsState()
    val savedOptions by app.repository.consoleOptions.collectAsState()
    val profiles by app.repository.profiles.collectAsState()
    val runningGames by app.controller.runningConsoleGames.collectAsState()

    val effectiveLiteMode = isLiteMode && !consoleSnapshot.active
    val options = if (consoleSnapshot.active) consoleSnapshot.options else savedOptions

    var showBootSplash by remember { mutableStateOf(autoBootOnLaunch && !consoleSnapshot.active && !effectiveLiteMode) }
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
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var isActionBusy by remember { mutableStateOf(false) }

    var showExceptionsDialog by remember { mutableStateOf(false) }
    var showProfileDialogFor by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }

    var clockText by remember { mutableStateOf(formatClockNow()) }
    var batteryTempC by remember { mutableStateOf(0f) }
    var batteryLevel by remember { mutableIntStateOf(0) }
    var pingMs by remember { mutableStateOf<Int?>(null) }

    var wasActiveOnce by remember { mutableStateOf(consoleSnapshot.active) }
    LaunchedEffect(consoleSnapshot.active) {
        if (consoleSnapshot.active) {
            wasActiveOnce = true
        } else if (wasActiveOnce && !isActionBusy && !showBootSplash) {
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

    LaunchedEffect(bannerMessage) {
        if (bannerMessage != null) {
            delay(2_800L)
            bannerMessage = null
        }
    }

    val shelfApps = remember(allInstalledApps, options.extraConsoleShelfPackages, profiles, runningGames) {
        val profileOrder = profiles.mapIndexed { idx, p -> p.packageName to idx }.toMap()
        allInstalledApps
            .filter { it.isGame || it.packageName in options.extraConsoleShelfPackages }
            .sortedWith(
                compareBy<InstalledAppInfo>(
                    { it.packageName !in runningGames },
                    { !it.isGame },
                    { profileOrder[it.packageName] ?: Int.MAX_VALUE },
                    { it.label.lowercase() }
                )
            )
    }

    // Refresh which games are still alive in RAM every time user returns to Yonbox Console
    LaunchedEffect(resumeTrigger, shelfApps.size, consoleSnapshot.active) {
        if (consoleSnapshot.active && shelfApps.isNotEmpty()) {
            app.controller.refreshRunningConsoleGames(shelfApps.map { it.packageName })
        }
    }

    LaunchedEffect(shelfApps) {
        if (selectedPkg == null || shelfApps.none { it.packageName == selectedPkg }) {
            selectedPkg = shelfApps.firstOrNull()?.packageName
        }
    }

    val selectedApp = shelfApps.firstOrNull { it.packageName == selectedPkg }
    val isSelectedRunning = selectedApp != null && selectedApp.packageName in runningGames
    val selectedProfile = remember(selectedApp, profiles) {
        selectedApp?.let { appInfo ->
            profiles.firstOrNull { it.packageName == appInfo.packageName }
                ?: AppProfile(packageName = appInfo.packageName, appLabel = appInfo.label)
        }
    }

    // Instant offline icon-accent palette (clean Yonbox minimalist stage — no external promo banners)
    var palette by remember {
        mutableStateOf(ConsolePalette(0xFF080F32.toInt(), 0xFF0554F7.toInt()))
    }
    LaunchedEffect(selectedPkg) {
        val pkg = selectedPkg
        palette = if (pkg != null) {
            app.consoleArtworkRepository.getPalette(pkg)
        } else {
            ConsolePalette(0xFF080F32.toInt(), 0xFF0554F7.toInt())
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
        // === 1. MINIMALIST YONBOX CONSOLE STUDIO BACKDROP ===
        YonboxConsoleBackdrop(
            selectedPackage = selectedPkg,
            palette = palette
        )

        // === 2. MAIN LANDSCAPE CONSOLE STAGE ===
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            ConsoleTopHudBar(
                consoleActive = consoleSnapshot.active,
                isLiteMode = effectiveLiteMode,
                options = options,
                clockText = clockText,
                batteryLevel = batteryLevel,
                batteryTempC = batteryTempC,
                pingMs = pingMs,
                isBusy = isActionBusy,
                onCleanRam = {
                    if (effectiveLiteMode) {
                        bannerMessage = "Bersihkan RAM adalah fitur Premium (Gratis via ADB/Shizuku di tab Koneksi)."
                    } else if (!isActionBusy) {
                        isActionBusy = true
                        scope.launch {
                            val res = app.controller.cleanConsoleBackgroundRam()
                            bannerMessage = res.message
                            isActionBusy = false
                        }
                    }
                },
                onOpenExceptions = { showExceptionsDialog = true },
                onTapLiteBadge = {
                    bannerMessage = "Console Lite (Tanpa ADB) · Hubungkan ADB/Shizuku gratis untuk isolasi penuh & Sidekick."
                },
                onRequestExit = {
                    if (effectiveLiteMode) {
                        onExitFinished()
                    } else {
                        showExitConfirmDialog = true
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Horizontal Console Game & App Ribbon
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
                        ConsoleRibbonTile(
                            appInfo = item,
                            isSelected = item.packageName == selectedPkg,
                            isRunning = item.packageName in runningGames,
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
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tambah",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Lower-Left Hero Info + Smart Launch / Resume Bar
            if (selectedApp != null && selectedProfile != null) {
                ConsoleHeroFooter(
                    appInfo = selectedApp,
                    profile = selectedProfile,
                    isRunning = isSelectedRunning,
                    isLiteMode = effectiveLiteMode,
                    options = options,
                    isBusy = isActionBusy,
                    onPlayOrResume = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            scope.launch {
                                val res = app.controller.launchGameFromConsole(
                                    packageName = selectedApp.packageName,
                                    telemetry = currentTelemetry,
                                    reportedGameFps = null,
                                    forceRestart = false
                                )
                                if (!res.success) bannerMessage = res.message
                                isActionBusy = false
                            }
                        }
                    },
                    onOpenProfile = {
                        if (effectiveLiteMode) {
                            bannerMessage = "Profil Per-Game (Scale & FPS) adalah fitur Premium (Gratis via ADB/Shizuku)."
                        } else {
                            showProfileDialogFor = selectedApp
                        }
                    },
                    onCloseRunningGame = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            scope.launch {
                                val res = app.controller.closeGameFromConsole(selectedApp.packageName)
                                bannerMessage = res.message
                                isActionBusy = false
                            }
                        }
                    }
                )
            }
        }

        // === 3. INLINE FLOATING STATUS BANNER ===
        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 62.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF0E1742).copy(alpha = 0.94f),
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

    // === 4. CONSOLE EXCEPTIONS DIALOG (Shelf + Background + Sidekick Floating Window) ===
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

    // === 5. PER-GAME PROFILE DIALOG ===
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

    // === 6. EXIT CONSOLE CONFIRMATION (Landscape Modal) ===
    if (showExitConfirmDialog) {
        Dialog(
            onDismissRequest = { if (!isActionBusy) showExitConfirmDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .padding(16.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0E1742),
                border = BorderStroke(1.dp, YonboxColors.Coral.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            YonboxIcons.Restore,
                            contentDescription = null,
                            tint = YonboxColors.Coral,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Keluar dari Yonbox Console?",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Launcher Home HP, panel notifikasi, semua aplikasi yang dibekukan, kebijakan jaringan, dan layar akan dipulihkan kembali ke normal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCFD9F5)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !isActionBusy,
                            onClick = { showExitConfirmDialog = false }
                        ) {
                            Text("Batal", color = Color.White.copy(alpha = 0.8f))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = !isActionBusy,
                            shape = RoundedCornerShape(12.dp),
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
                    }
                }
            }
        }
    }
}

@Composable
private fun YonboxConsoleBackdrop(
    selectedPackage: String?,
    palette: ConsolePalette
) {
    val context = LocalContext.current
    val primaryColor = Color(palette.primaryColor)
    val accentColor = Color(palette.accentColor)

    Crossfade(
        targetState = selectedPackage to palette,
        animationSpec = tween(durationMillis = 420),
        label = "yonbox_console_backdrop"
    ) { (pkg, _) ->
        Box(modifier = Modifier.fillMaxSize()) {
            // Minimalist Deep Navy studio stage with soft adaptive icon-accent radial glow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.34f),
                                primaryColor.copy(alpha = 0.72f),
                                YonboxColors.BrandNavy
                            ),
                            center = Offset(x = 1350f, y = 260f),
                            radius = 1250f
                        )
                    )
            )
            // Subtle BrandBlue lower-left anchor glow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                YonboxColors.BrandBlue.copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(x = 240f, y = 920f),
                            radius = 760f
                        )
                    )
            )

            // Crisp translucent icon emblem anchored on the right (clean minimalist look)
            if (pkg != null) {
                var watermarkBmp by remember(pkg) { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(pkg) {
                    watermarkBmp = withContext(Dispatchers.IO) {
                        runCatching {
                            val drawable = context.packageManager.getApplicationIcon(pkg)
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
                            .padding(end = 68.dp, top = 36.dp)
                            .size(210.dp)
                            .alpha(0.16f)
                            .clip(RoundedCornerShape(46.dp))
                    )
                }
            }

            // Soft vignette for crisp white typography readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to YonboxColors.BrandNavy.copy(alpha = 0.88f),
                            0.55f to YonboxColors.BrandNavy.copy(alpha = 0.35f),
                            1.0f to YonboxColors.BrandNavy.copy(alpha = 0.22f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun ConsoleTopHudBar(
    consoleActive: Boolean,
    isLiteMode: Boolean,
    options: ConsoleModeOptions,
    clockText: String,
    batteryLevel: Int,
    batteryTempC: Float,
    pingMs: Int?,
    isBusy: Boolean,
    onCleanRam: () -> Unit,
    onOpenExceptions: () -> Unit,
    onTapLiteBadge: () -> Unit,
    onRequestExit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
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
                            text = "Isolasi Aktif",
                            color = Color(0xFFA7F3D0),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            } else if (isLiteMode) {
                Surface(
                    onClick = onTapLiteBadge,
                    shape = RoundedCornerShape(99.dp),
                    color = YonboxColors.Amber.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, YonboxColors.Amber.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LITE · Tanpa ADB",
                            color = Color(0xFFFDE68A),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = YonboxColors.BrandBlueBright
                )
            }

            HudPillButton(
                icon = if (isLiteMode) YonboxIcons.Lock else YonboxIcons.Broom,
                label = "RAM",
                onClick = onCleanRam
            )
            HudPillButton(
                icon = YonboxIcons.PerApp,
                label = if (isLiteMode) "Rak App" else "Pengecualian",
                onClick = onOpenExceptions
            )

            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color.White.copy(alpha = 0.10f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (!isLiteMode) {
                        Text(
                            text = "${options.targetHz}Hz",
                            color = YonboxColors.BrandBlueBright,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        YonboxIcons.Restore,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun ConsoleRibbonTile(
    appInfo: InstalledAppInfo,
    isSelected: Boolean,
    isRunning: Boolean,
    onClick: () -> Unit
) {
    val tileSize by animateDpAsState(
        targetValue = if (isSelected) 100.dp else 78.dp,
        animationSpec = tween(durationMillis = 200),
        label = "console_tile_size"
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
                    if (isSelected) YonboxColors.BrandBlue.copy(alpha = 0.22f)
                    else Color.White.copy(alpha = 0.06f)
                )
                .border(
                    width = if (isSelected) 2.2.dp else 1.dp,
                    color = when {
                        isSelected && isRunning -> YonboxColors.Emerald
                        isSelected -> YonboxColors.BrandBlueBright
                        isRunning -> YonboxColors.Emerald.copy(alpha = 0.55f)
                        else -> Color.White.copy(alpha = 0.15f)
                    },
                    shape = RoundedCornerShape(22.dp)
                )
                .padding(if (isSelected) 8.dp else 6.dp),
            contentAlignment = Alignment.Center
        ) {
            AppIconBitmap(
                packageName = appInfo.packageName,
                size = if (isSelected) 74.dp else 56.dp
            )
            if (isRunning) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(YonboxColors.Emerald)
                        .border(1.5.dp, YonboxColors.BrandNavy, CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSelected) appInfo.label else "",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(104.dp)
        )
    }
}

@Composable
private fun ConsoleHeroFooter(
    appInfo: InstalledAppInfo,
    profile: AppProfile,
    isRunning: Boolean,
    isLiteMode: Boolean,
    options: ConsoleModeOptions,
    isBusy: Boolean,
    onPlayOrResume: () -> Unit,
    onOpenProfile: () -> Unit,
    onCloseRunningGame: () -> Unit
) {
    val fpsTag = if (profile.fpsTarget != FpsTarget.DEFAULT) profile.fpsTarget.label else "${options.targetHz}Hz"
    val modeTag = "${profile.smartMode.label} · ${profile.downscale.shortLabel}"

    Column(
        modifier = Modifier
            .fillMaxWidth(0.72f)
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
            if (isRunning) {
                HeroBadge(
                    text = "● SEDANG BERJALAN",
                    bg = YonboxColors.Emerald.copy(alpha = 0.30f)
                )
            }
            if (isLiteMode) {
                HeroBadge(
                    text = "MODE STANDAR",
                    bg = Color.White.copy(alpha = 0.14f)
                )
            } else {
                HeroBadge(
                    text = fpsTag,
                    bg = Color.White.copy(alpha = 0.14f)
                )
                HeroBadge(
                    text = modeTag,
                    bg = Color.White.copy(alpha = 0.12f)
                )
            }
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
            Button(
                onClick = onPlayOrResume,
                enabled = !isBusy,
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) YonboxColors.Emerald else Color.White,
                    contentColor = if (isRunning) Color.White else YonboxColors.BrandNavy
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(YonboxIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) "LANJUTKAN" else "MAINKAN",
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }

            OutlinedButton(
                onClick = onOpenProfile,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(
                    1.dp,
                    if (isLiteMode) YonboxColors.Amber.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.32f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = if (isLiteMode) Color(0xFFFDE68A) else Color.White
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    imageVector = if (isLiteMode) YonboxIcons.Lock else YonboxIcons.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isLiteMode) "Profil (Premium)" else "Atur Profil")
            }

            if (isRunning) {
                OutlinedButton(
                    onClick = onCloseRunningGame,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, YonboxColors.Coral.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = YonboxColors.Coral.copy(alpha = 0.14f),
                        contentColor = Color(0xFFFECACA)
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(YonboxIcons.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tutup Game")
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

    val listItems = if (selectedTab == 0) nonGames else allCandidates

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.84f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E1742),
            border = BorderStroke(1.dp, YonboxColors.BrandBlueBright.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Title, Category Tabs, Search, Explanation, Save/Cancel
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Pengecualian Konsol",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = { selectedTab = 0 },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selectedTab == 0) YonboxColors.BrandBlue else Color(0xFF162259)
                            ) {
                                Text(
                                    text = "Rak & Sidekick (${shelfSet.size})",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            Surface(
                                onClick = { selectedTab = 1 },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selectedTab == 1) YonboxColors.BrandBlue else Color(0xFF162259)
                            ) {
                                Text(
                                    text = "Aktif Latar (${keepBgSet.size})",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Cari aplikasi...", color = Color(0xFF98A7D1), style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(YonboxIcons.Search, contentDescription = null, tint = Color(0xFF98A7D1), modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = if (selectedTab == 0) {
                                "App yang dicentang tampil di Rak Konsol & ikon melayang Yonbox Sidekick (tidak dibekukan)."
                            } else {
                                "App yang dicentang tetap berjalan di latar & akses jaringannya diizinkan (misal Discord / Musik)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF98A7D1)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Batal", color = Color(0xFFCFD9F5))
                        }
                        Button(
                            onClick = {
                                onSave(
                                    currentOptions.copy(
                                        extraConsoleShelfPackages = shelfSet,
                                        keepBackgroundPackages = keepBgSet
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = YonboxColors.BrandBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Simpan", color = Color.White)
                        }
                    }
                }

                // Right Pane: Full-height spacious app list (5-6 apps clearly visible at once!)
                Surface(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A1238),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                    .background(if (checked) YonboxColors.BrandBlue.copy(alpha = 0.18f) else Color.Transparent)
                                    .clickable {
                                        if (selectedTab == 0) {
                                            shelfSet = if (checked) shelfSet - item.packageName else shelfSet + item.packageName
                                        } else {
                                            keepBgSet = if (checked) keepBgSet - item.packageName else keepBgSet + item.packageName
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
                                AppIconBitmap(packageName = item.packageName, size = 30.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = Color.White
                                    )
                                    Text(
                                        text = item.packageName,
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
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .fillMaxHeight(0.80f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E1742),
            border = BorderStroke(1.dp, YonboxColors.BrandBlueBright.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Game identity, Smart Mode selector, Preview & Actions
                Column(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppIconBitmap(packageName = profile.packageName, size = 34.dp)
                            Column {
                                Text(
                                    text = profile.appLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Profil Per-Game",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF98A7D1)
                                )
                            }
                        }

                        Text("Mode Pintar", style = MaterialTheme.typography.labelLarge, color = Color(0xFFCFD9F5))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF162259),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Preview: ${resolvedPreview.downscale.shortLabel} · ${resolvedPreview.fpsTarget.label}",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = resolvedPreview.reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF98A7D1)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onReset) {
                            Text("Reset", color = Color(0xFFFCA5A5))
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Batal", color = Color(0xFF98A7D1))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            shape = RoundedCornerShape(12.dp),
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
                            Text("Simpan", color = Color.White)
                        }
                    }
                }

                // Right Pane: Custom Scale & FPS grid (or mode info summary)
                Surface(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A1238),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (smartMode == SmartProfileMode.CUSTOM) {
                            Text("Resolusi Render", style = MaterialTheme.typography.labelLarge, color = Color(0xFFCFD9F5))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        } else {
                            Text(
                                text = "Pengaturan Mode ${smartMode.label}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = smartMode.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF98A7D1)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "• Resolusi otomatis: ${resolvedPreview.downscale.shortLabel} (${resolvedPreview.downscale.approxTag})\n• Target FPS: ${resolvedPreview.fpsTarget.label}\n• Pilih mode Kustom di sebelah kiri jika ingin mengatur skala & FPS secara manual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCFD9F5),
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatClockNow(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
