package id.yonbox.app.shell

import kotlinx.serialization.Serializable

@Serializable
enum class BackendPreference {
    AUTO,
    SHIZUKU,
    WIRELESS_ADB
}

enum class ActiveBackend(val label: String) {
    NONE("Belum Terhubung"),
    SHIZUKU("Shizuku"),
    WIRELESS_ADB("Koneksi Langsung")
}

data class ExecResult(
    val exitCode: Int,
    val output: String,
    val backend: ActiveBackend,
    val durationMs: Long
) {
    val isSuccess: Boolean get() = exitCode == 0
}

data class CommandLogEntry(
    val timestampMs: Long,
    val backend: ActiveBackend,
    val command: String,
    val exitCode: Int,
    val output: String,
    val durationMs: Long
)

interface CommandExecutor {
    suspend fun exec(command: String): ExecResult
}
