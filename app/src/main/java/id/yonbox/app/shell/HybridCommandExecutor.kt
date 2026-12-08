package id.yonbox.app.shell

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class HybridCommandExecutor(
    val shizuku: ShizukuExecutor,
    val wirelessAdb: WirelessAdbExecutor,
    initialPreference: BackendPreference = BackendPreference.AUTO
) : CommandExecutor {

    private val _preference = MutableStateFlow(initialPreference)
    val preference: StateFlow<BackendPreference> = _preference.asStateFlow()

    private val _logs = MutableStateFlow<List<CommandLogEntry>>(emptyList())
    val logs: StateFlow<List<CommandLogEntry>> = _logs.asStateFlow()

    fun setPreference(pref: BackendPreference) {
        _preference.value = pref
    }

    fun resolveActiveBackend(): ActiveBackend {
        return when (_preference.value) {
            BackendPreference.SHIZUKU -> if (shizuku.isReady) ActiveBackend.SHIZUKU else ActiveBackend.NONE
            BackendPreference.WIRELESS_ADB -> if (wirelessAdb.isReady) ActiveBackend.WIRELESS_ADB else ActiveBackend.NONE
            BackendPreference.AUTO -> when {
                shizuku.isReady -> ActiveBackend.SHIZUKU
                wirelessAdb.isReady -> ActiveBackend.WIRELESS_ADB
                else -> ActiveBackend.NONE
            }
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    override suspend fun exec(command: String): ExecResult {
        val result = when (_preference.value) {
            BackendPreference.SHIZUKU -> shizuku.exec(command)
            BackendPreference.WIRELESS_ADB -> wirelessAdb.exec(command)
            BackendPreference.AUTO -> {
                if (shizuku.isReady || (shizuku.isBinderAlive() && shizuku.hasPermission() && shizuku.ensureReady())) {
                    shizuku.exec(command)
                } else if (wirelessAdb.isReady) {
                    wirelessAdb.exec(command)
                } else {
                    ExecResult(
                        exitCode = -1,
                        output = "Belum ada koneksi aktif. Hubungkan Shizuku atau Wireless ADB di tab Koneksi.",
                        backend = ActiveBackend.NONE,
                        durationMs = 0L
                    )
                }
            }
        }
        appendLog(command, result)
        return result
    }

    private fun appendLog(command: String, result: ExecResult) {
        val entry = CommandLogEntry(
            timestampMs = System.currentTimeMillis(),
            backend = result.backend,
            command = command,
            exitCode = result.exitCode,
            output = result.output.take(1500),
            durationMs = result.durationMs
        )
        _logs.update { current -> (listOf(entry) + current).take(MAX_LOGS) }
    }

    companion object {
        private const val MAX_LOGS = 40
    }
}
