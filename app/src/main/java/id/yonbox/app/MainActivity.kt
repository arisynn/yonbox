package id.yonbox.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.yonbox.app.data.ThemeMode
import id.yonbox.app.domain.FeatureAccess
import id.yonbox.app.domain.PremiumFeature
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.ui.UpdateUiState
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.components.PremiumUnlockSheetContent
import id.yonbox.app.ui.components.YonboxAnimatedLogo
import id.yonbox.app.ui.components.YonboxIcons
import id.yonbox.app.ui.components.YonboxLoadingIndicator
import id.yonbox.app.ui.components.YonboxWordmark
import id.yonbox.app.ui.screens.AboutSheetContent
import id.yonbox.app.ui.screens.ConnectionScreen
import id.yonbox.app.ui.screens.ForceUpdateScreen
import id.yonbox.app.ui.screens.SessionScreen
import id.yonbox.app.ui.screens.TargetAppsScreen
import id.yonbox.app.ui.screens.YonboxSplashScreen
import id.yonbox.app.ui.theme.YonboxColors
import id.yonbox.app.ui.theme.YonboxTheme

class MainActivity : ComponentActivity() {

    private val viewModel: YonboxViewModel by viewModels()

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestPostNotificationsIfNeeded()

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                val style = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            YonboxTheme(themeMode = themeMode) {
                YonboxAppShell(vm = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkForUpdatesIfDue()
        viewModel.refreshInstalledApps()
        viewModel.syncNativeSystemStates()
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun YonboxAppShell(vm: YonboxViewModel) {
    var splashDone by rememberSaveable { mutableStateOf(false) }
    val updateState by vm.updateState.collectAsState()

    when {
        !splashDone -> {
            YonboxSplashScreen(onFinished = { splashDone = true })
        }
        updateState is UpdateUiState.ForceUpdateRequired -> {
            ForceUpdateScreen(
                state = updateState as UpdateUiState.ForceUpdateRequired,
                onDownloadAndInstall = { vm.downloadAndInstallUpdate() }
            )
        }
        else -> {
            YonboxRoot(vm = vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YonboxRoot(vm: YonboxViewModel) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAbout by remember { mutableStateOf(false) }
    var showPremiumSheet by remember { mutableStateOf(false) }
    var premiumHighlight by remember { mutableStateOf<PremiumFeature?>(null) }
    val activeBackend by vm.activeBackend.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val busyLabel by vm.busyLabel.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val openPremiumInfo: (PremiumFeature?) -> Unit = { feature ->
        premiumHighlight = feature
        showPremiumSheet = true
    }

    LaunchedEffect(Unit) {
        vm.events.collect { outcome ->
            snackbarHostState.showSnackbar(outcome.message)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YonboxAnimatedLogo(
                        size = 24.dp,
                        isActive = activeBackend != ActiveBackend.NONE
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    YonboxWordmark(height = 19.dp)
                    Spacer(modifier = Modifier.weight(1f))

                    val connected = FeatureAccess.isPremiumUnlocked(activeBackend)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (connected) {
                            YonboxColors.Emerald.copy(alpha = 0.14f)
                        } else {
                            YonboxColors.Amber.copy(alpha = 0.15f)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { openPremiumInfo(null) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (connected) {
                                Icon(
                                    imageVector = YonboxIcons.Crown,
                                    contentDescription = null,
                                    tint = YonboxColors.Emerald,
                                    modifier = Modifier.size(12.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(YonboxColors.Amber)
                                )
                            }
                            Text(
                                text = if (connected) "Premium" else "Standar",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (connected) YonboxColors.Emerald else YonboxColors.Amber
                            )
                        }
                    }

                    IconButton(onClick = { vm.cycleThemeMode() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = when (themeMode) {
                                ThemeMode.SYSTEM -> YonboxIcons.AutoTheme
                                ThemeMode.LIGHT -> YonboxIcons.Sun
                                ThemeMode.DARK -> YonboxIcons.Moon
                            },
                            contentDescription = "Tema: ${themeMode.label}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(onClick = { showAbout = true }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = YonboxIcons.Info,
                            contentDescription = "Tentang Yonbox",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        YonboxLoadingIndicator(size = 20.dp)
                        Text(
                            text = busyLabel ?: "Memproses...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(YonboxIcons.Gamepad, contentDescription = null, modifier = Modifier.size(21.dp)) },
                    label = { Text("Permainan") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(YonboxIcons.Settings, contentDescription = null, modifier = Modifier.size(21.dp)) },
                    label = { Text("Sistem") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(YonboxIcons.Connection, contentDescription = null, modifier = Modifier.size(21.dp)) },
                    label = { Text("Koneksi") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> TargetAppsScreen(
                    vm = vm,
                    onOpenConnection = { selectedTab = 2 },
                    onRequirePremium = openPremiumInfo
                )
                1 -> SessionScreen(
                    vm = vm,
                    onRequirePremium = openPremiumInfo
                )
                else -> ConnectionScreen(
                    vm = vm,
                    onOpenPremiumOverview = { openPremiumInfo(null) }
                )
            }
        }
    }

    if (showAbout) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAbout = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AboutSheetContent(vm = vm)
        }
    }

    if (showPremiumSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPremiumSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            PremiumUnlockSheetContent(
                highlightedFeature = premiumHighlight,
                activeBackend = activeBackend,
                onConnectAdb = {
                    showPremiumSheet = false
                    selectedTab = 2
                },
                onDismiss = { showPremiumSheet = false }
            )
        }
    }
}
