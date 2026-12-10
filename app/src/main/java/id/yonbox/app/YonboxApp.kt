package id.yonbox.app

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import id.yonbox.app.data.ConsoleArtworkRepository
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.ProfileRepository
import id.yonbox.app.domain.SmartModeEngine
import id.yonbox.app.domain.ToolboxController
import id.yonbox.app.service.ConsoleGuardService
import id.yonbox.app.service.UltraBatteryWatcherService
import id.yonbox.app.shell.HybridCommandExecutor
import id.yonbox.app.shell.ShizukuExecutor
import id.yonbox.app.shell.WirelessAdbExecutor
import kotlin.math.roundToInt

class YonboxApp : Application() {

    lateinit var repository: ProfileRepository
        private set
    lateinit var shizukuExecutor: ShizukuExecutor
        private set
    lateinit var wirelessAdbExecutor: WirelessAdbExecutor
        private set
    lateinit var hybridExecutor: HybridCommandExecutor
        private set
    lateinit var controller: ToolboxController
        private set
    lateinit var consoleArtworkRepository: ConsoleArtworkRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = ProfileRepository(this)
        consoleArtworkRepository = ConsoleArtworkRepository(this)
        shizukuExecutor = ShizukuExecutor(this)
        wirelessAdbExecutor = WirelessAdbExecutor(this)
        hybridExecutor = HybridCommandExecutor(
            shizuku = shizukuExecutor,
            wirelessAdb = wirelessAdbExecutor,
            initialPreference = repository.backendPreference.value
        )
        val caps = DeviceCapabilities.detect(
            refreshRates = querySupportedRefreshRates(),
            totalRamGb = queryTotalRamGb(),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            socModel = SmartModeEngine.readSocModelSafe()
        )
        controller = ToolboxController(
            appContext = this,
            executor = hybridExecutor,
            repository = repository,
            capabilities = caps
        )
        shizukuExecutor.startListening()
        if (repository.ultraBattery.value.active) {
            UltraBatteryWatcherService.start(this)
        }
        if (repository.consoleSnapshot.value.active) {
            ConsoleGuardService.start(this)
        }
    }

    private fun queryTotalRamGb(): Float {
        return runCatching {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 8f
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            (info.totalMem.toFloat() / (1024f * 1024f * 1024f)).coerceAtLeast(1f)
        }.getOrDefault(8f)
    }

    private fun querySupportedRefreshRates(): List<Int> {
        return runCatching {
            val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return listOf(60)
            val rates = mutableListOf<Int>()
            for (mode in display.supportedModes) {
                rates += mode.refreshRate.roundToInt()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    mode.alternativeRefreshRates.forEach { alt ->
                        rates += alt.roundToInt()
                    }
                }
            }
            rates
                .filter { it in 45..240 }
                .distinct()
                .sorted()
                .ifEmpty { listOf(60) }
        }.getOrDefault(listOf(60))
    }
}
