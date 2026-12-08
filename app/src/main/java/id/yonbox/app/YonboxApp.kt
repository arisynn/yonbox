package id.yonbox.app

import android.app.Application
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.ProfileRepository
import id.yonbox.app.domain.ToolboxController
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

    override fun onCreate() {
        super.onCreate()
        repository = ProfileRepository(this)
        shizukuExecutor = ShizukuExecutor(this)
        wirelessAdbExecutor = WirelessAdbExecutor(this)
        hybridExecutor = HybridCommandExecutor(
            shizuku = shizukuExecutor,
            wirelessAdb = wirelessAdbExecutor,
            initialPreference = repository.backendPreference.value
        )
        val caps = DeviceCapabilities.detect(refreshRates = querySupportedRefreshRates())
        controller = ToolboxController(
            appContext = this,
            executor = hybridExecutor,
            repository = repository,
            capabilities = caps
        )
        shizukuExecutor.startListening()
    }

    private fun querySupportedRefreshRates(): List<Int> {
        return runCatching {
            val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return listOf(60)
            display.supportedModes
                .map { it.refreshRate.roundToInt() }
                .filter { it in 45..240 }
                .distinct()
                .sorted()
                .ifEmpty { listOf(60) }
        }.getOrDefault(listOf(60))
    }
}
