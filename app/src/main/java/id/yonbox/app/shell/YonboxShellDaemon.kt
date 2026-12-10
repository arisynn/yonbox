package id.yonbox.app.shell

import android.os.Process
import android.util.Base64
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Shizuku-style persistent UID 2000 (shell) local daemon launched once via Wireless ADB:
 * `printf '%s\n' '<TOKEN>' | nohup env CLASSPATH=<apk> app_process /system/bin id.yonbox.app.shell.YonboxShellDaemon <port> >/dev/null 2>&1 &`
 *
 * Security & Lifecycle:
 * - Binds strictly to loopback 127.0.0.1 (unreachable from Wi-Fi / LAN).
 * - Receives its 256-bit random session token over stdin (never visible in `ps` argv or `/data/local/tmp`).
 * - Verifies token in constant time (`MessageDigest.isEqual`) on every connection.
 * - Survives Yonbox app restarts, Wi-Fi toggles, and Wireless Debugging toggles until device reboot or `STOP`.
 */
@Keep
object YonboxShellDaemon {

    private const val MAX_OUTPUT_BYTES = 512 * 1024

    @Keep
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.isEmpty()) {
            System.err.println("Usage: YonboxShellDaemon <port>")
            exitProcess(2)
        }
        val port = args[0].toIntOrNull()?.takeIf { it in 1024..65535 } ?: run {
            System.err.println("Invalid port: ${args[0]}")
            exitProcess(2)
        }

        val token = runCatching {
            BufferedReader(InputStreamReader(System.`in`, StandardCharsets.UTF_8)).readLine()?.trim()
        }.getOrNull().orEmpty()
        runCatching { System.`in`.close() }

        if (token.length < 32) {
            System.err.println("Missing or weak daemon auth token")
            exitProcess(2)
        }
        val expectedTokenBytes = token.toByteArray(StandardCharsets.UTF_8)

        val server = runCatching {
            ServerSocket(port, 16, InetAddress.getByName("127.0.0.1")).apply {
                reuseAddress = true
            }
        }.getOrElse { t ->
            System.err.println("Bind failed on 127.0.0.1:$port: ${t.message}")
            exitProcess(1)
        }

        val running = AtomicBoolean(true)
        val pool = Executors.newFixedThreadPool(4) { runnable ->
            Thread(runnable, "yonbox-daemon-worker").apply { isDaemon = true }
        }

        while (running.get()) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            pool.execute {
                handleClient(client, expectedTokenBytes, running, server)
            }
        }

        runCatching { server.close() }
        pool.shutdownNow()
        exitProcess(0)
    }

    private fun handleClient(
        socket: Socket,
        expectedTokenBytes: ByteArray,
        running: AtomicBoolean,
        server: ServerSocket
    ) {
        try {
            socket.soTimeout = 60_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))

            val line = reader.readLine() ?: return
            val firstSpace = line.indexOf(' ')
            if (firstSpace <= 0) return

            val providedToken = line.substring(0, firstSpace)
            if (!MessageDigest.isEqual(providedToken.toByteArray(StandardCharsets.UTF_8), expectedTokenBytes)) {
                return
            }

            val rest = line.substring(firstSpace + 1).trim()
            when {
                rest == "PING" -> {
                    writer.write("PONG:${Process.myUid()}:${Process.myPid()}\n")
                    writer.flush()
                }
                rest == "STOP" -> {
                    writer.write("BYE\n")
                    writer.flush()
                    running.set(false)
                    runCatching { server.close() }
                }
                rest.startsWith("EXEC ") -> {
                    val b64Cmd = rest.substring(5).trim()
                    val cmd = String(Base64.decode(b64Cmd, Base64.DEFAULT), StandardCharsets.UTF_8)
                    val (exitCode, output) = runShellCommand(cmd)
                    val b64Out = Base64.encodeToString(output.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                    writer.write("RESULT $exitCode $b64Out\n")
                    writer.flush()
                }
            }
        } catch (_: Throwable) {
            // Ignore malformed / disconnected client
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun runShellCommand(command: String): Pair<Int, String> {
        return runCatching {
            val proc = ProcessBuilder("/system/bin/sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            proc.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    if (out.size() < MAX_OUTPUT_BYTES) {
                        val remaining = MAX_OUTPUT_BYTES - out.size()
                        out.write(buf, 0, minOf(n, remaining))
                    }
                }
            }
            val code = proc.waitFor()
            code to out.toString(StandardCharsets.UTF_8.name()).trimEnd()
        }.getOrElse { t ->
            1 to "Daemon exec error: ${t.message ?: t.javaClass.simpleName}"
        }
    }
}
