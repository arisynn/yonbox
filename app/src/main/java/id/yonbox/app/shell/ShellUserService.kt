package id.yonbox.app.shell

import android.content.Context
import android.os.Build
import android.os.Process
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class ShellUserService() : IShellUserService.Stub() {

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this()

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun exec(command: String?): String {
        val cmd = command?.trim().orEmpty()
        if (cmd.isEmpty()) return "EXIT:0\n"
        return try {
            val process = ProcessBuilder("/system/bin/sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()

            val sb = StringBuilder()
            val readerThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        val buf = CharArray(2048)
                        var n: Int
                        while (reader.read(buf).also { n = it } != -1) {
                            if (sb.length < MAX_OUTPUT_CHARS) {
                                sb.append(buf, 0, n)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            readerThread.start()

            val finished = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                process.waitFor(COMMAND_TIMEOUT_SEC, TimeUnit.SECONDS)
            } else {
                readerThread.join(COMMAND_TIMEOUT_SEC * 1000L)
                if (readerThread.isAlive) {
                    false
                } else {
                    process.waitFor()
                    true
                }
            }

            if (!finished) {
                process.destroy()
                return "EXIT:124\nTimeout after ${COMMAND_TIMEOUT_SEC}s\n${sb}"
            }

            readerThread.join(1500L)
            val exitCode = process.exitValue()
            "EXIT:$exitCode\n${sb.toString().trimEnd()}"
        } catch (t: Throwable) {
            "EXIT:1\n${t.javaClass.simpleName}: ${t.message}"
        }
    }

    companion object {
        private const val COMMAND_TIMEOUT_SEC = 45L
        private const val MAX_OUTPUT_CHARS = 32_768
    }
}
