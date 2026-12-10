package id.yonbox.app.shell

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Base64
import id.yonbox.app.BuildConfig
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate

enum class AdbState(val label: String) {
    DISCONNECTED("Belum terhubung"),
    PAIRING("Menyandingkan..."),
    CONNECTING("Menghubungkan..."),
    CONNECTED("Terhubung")
}

data class DiscoveredAdbService(
    val host: String,
    val port: Int,
    val serviceName: String
)

private class YonboxAdbConnectionManager(
    private val keyManager: AdbKeyManager
) : AbsAdbConnectionManager() {

    init {
        setApi(Build.VERSION.SDK_INT)
    }

    override fun getPrivateKey(): PrivateKey = keyManager.privateKey
    override fun getCertificate(): Certificate = keyManager.certificate
    override fun getDeviceName(): String = if (BuildConfig.IS_BETA) "Yonbox Beta" else "Yonbox"
}

class WirelessAdbExecutor(private val appContext: Context) : CommandExecutor {

    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val keyManager by lazy { AdbKeyManager(appContext) }
    private val manager by lazy { YonboxAdbConnectionManager(keyManager) }
    private val mutex = Mutex()

    private val _state = MutableStateFlow(AdbState.DISCONNECTED)
    val state: StateFlow<AdbState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _discoveredPairing = MutableStateFlow<DiscoveredAdbService?>(null)
    val discoveredPairing: StateFlow<DiscoveredAdbService?> = _discoveredPairing.asStateFlow()

    private val _discoveredConnect = MutableStateFlow<DiscoveredAdbService?>(null)
    val discoveredConnect: StateFlow<DiscoveredAdbService?> = _discoveredConnect.asStateFlow()

    private val _isPersistentDaemon = MutableStateFlow(false)
    val isPersistentDaemon: StateFlow<Boolean> = _isPersistentDaemon.asStateFlow()

    private val _daemonUid = MutableStateFlow(2000)
    val daemonUid: StateFlow<Int> = _daemonUid.asStateFlow()

    @Volatile
    private var daemonPort: Int = 0
    @Volatile
    private var daemonToken: String = ""
    @Volatile
    private var daemonAlive: Boolean = false

    private var nsdManager: NsdManager? = null
    private var pairingListener: NsdManager.DiscoveryListener? = null
    private var connectListener: NsdManager.DiscoveryListener? = null

    private val isAdbSocketConnected: Boolean
        get() = runCatching { manager.isConnected }.getOrDefault(false)

    val isReady: Boolean
        get() = daemonAlive || isAdbSocketConnected

    val supportsWirelessPairing: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun startMdnsDiscovery() {
        if (nsdManager != null) return
        val nsd = runCatching {
            appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return
        nsdManager = nsd

        if (supportsWirelessPairing) {
            val pListener = createDiscoveryListener(nsd) { service ->
                _discoveredPairing.value = service
            }
            pairingListener = pListener
            runCatching {
                nsd.discoverServices("_adb-tls-pairing._tcp.", NsdManager.PROTOCOL_DNS_SD, pListener)
            }
        }

        val cListener = createDiscoveryListener(nsd) { service ->
            _discoveredConnect.value = service
        }
        connectListener = cListener
        val connectType = if (supportsWirelessPairing) "_adb-tls-connect._tcp." else "_adb._tcp."
        runCatching {
            nsd.discoverServices(connectType, NsdManager.PROTOCOL_DNS_SD, cListener)
        }
    }

    fun restartPairingDiscovery() {
        _discoveredPairing.value = null
        stopMdnsDiscovery()
        startMdnsDiscovery()
    }

    fun stopMdnsDiscovery() {
        val nsd = nsdManager ?: return
        pairingListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        connectListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        pairingListener = null
        connectListener = null
        nsdManager = null
    }

    @Suppress("DEPRECATION")
    private fun createDiscoveryListener(
        nsd: NsdManager,
        onResolved: (DiscoveredAdbService) -> Unit
    ): NsdManager.DiscoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) {}
        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            runCatching {
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val host = info.host?.hostAddress ?: "127.0.0.1"
                        if (info.port > 0) {
                            onResolved(DiscoveredAdbService(host, info.port, info.serviceName ?: "adb"))
                        }
                    }
                })
            }
        }
        override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
        override fun onDiscoveryStopped(serviceType: String) {}
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
    }

    /**
     * Silently restores UID 2000 connectivity on app startup:
     * 1. Probes the persistent UID 2000 `YonboxShellDaemon` on 127.0.0.1 (<20ms, works even if Wi-Fi is OFF!).
     * 2. If not running (e.g. after device reboot) and Wireless Debugging was previously used + mDNS is available,
     *    reconnects automatically without needing to re-pair.
     */
    suspend fun tryAutoRestoreConnection(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (tryReconnectDaemonLocked()) {
                return@withContext true
            }
            if (!prefs.getBoolean(KEY_EVER_CONNECTED, false)) {
                return@withContext false
            }
            val discovered = _discoveredConnect.value ?: return@withContext false
            val ok = runCatching { manager.connect(discovered.host, discovered.port) }.getOrDefault(false)
            if (ok) {
                bootstrapPersistentDaemonLocked()
                _state.value = AdbState.CONNECTED
                true
            } else {
                false
            }
        }
    }

    suspend fun pair(host: String, port: Int, pairingCode: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                return@withContext false to "Wireless Pairing membutuhkan Android 11+. Untuk Android 7–10, aktifkan TCP ADB (adb tcpip 5555) lalu sambungkan ke 127.0.0.1:5555."
            }
            mutex.withLock {
                _state.value = AdbState.PAIRING
                _lastError.value = null
                runCatching {
                    val cleanHost = host.trim().ifEmpty { "127.0.0.1" }
                    val cleanCode = pairingCode.trim()
                    val ok = manager.pair(cleanHost, port, cleanCode)
                    _state.value = if (isReady) AdbState.CONNECTED else AdbState.DISCONNECTED
                    if (ok) {
                        true to "Pairing berhasil! Sekarang tap Hubungkan."
                    } else {
                        _lastError.value = "Pairing gagal — pastikan port & kode 6 digit cocok."
                        false to (_lastError.value ?: "Pairing gagal")
                    }
                }.getOrElse { t ->
                    _state.value = AdbState.DISCONNECTED
                    val msg = "Pairing error: ${t.message ?: t.javaClass.simpleName}"
                    _lastError.value = msg
                    false to msg
                }
            }
        }

    suspend fun autoConnect(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            _state.value = AdbState.CONNECTING
            _lastError.value = null

            // Fast-path: if persistent UID 2000 daemon is still running since last connect, reuse immediately!
            if (tryReconnectDaemonLocked()) {
                return@withContext true to "Terhubung ke layanan UID ${_daemonUid.value} persisten!"
            }

            runCatching {
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val discovered = _discoveredConnect.value
                    if (discovered != null && runCatching { manager.connect(discovered.host, discovered.port) }.getOrDefault(false)) {
                        true
                    } else {
                        manager.autoConnect(appContext, 6000L)
                    }
                } else {
                    manager.connect("127.0.0.1", 5555)
                }
                if (ok) {
                    prefs.edit().putBoolean(KEY_EVER_CONNECTED, true).apply()
                    val daemonStarted = bootstrapPersistentDaemonLocked()
                    _state.value = AdbState.CONNECTED
                    if (daemonStarted) {
                        true to "Terhubung · Layanan UID ${_daemonUid.value} persisten aktif sampai HP restart."
                    } else {
                        true to "Wireless ADB berhasil terhubung!"
                    }
                } else {
                    _state.value = AdbState.DISCONNECTED
                    val msg = if (supportsWirelessPairing) {
                        "Tidak menemukan port Wireless Debugging. Pastikan Wireless Debugging aktif & sudah dipair."
                    } else {
                        "Gagal konek ke 127.0.0.1:5555. Jalankan 'adb tcpip 5555' dari PC atau pakai Shizuku."
                    }
                    _lastError.value = msg
                    false to msg
                }
            }.getOrElse { t ->
                _state.value = AdbState.DISCONNECTED
                val msg = "Gagal connect: ${t.message ?: t.javaClass.simpleName}"
                _lastError.value = msg
                false to msg
            }
        }
    }

    suspend fun connectManual(host: String, port: Int): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                _state.value = AdbState.CONNECTING
                _lastError.value = null
                runCatching {
                    val cleanHost = host.trim().ifEmpty { "127.0.0.1" }
                    val ok = manager.connect(cleanHost, port)
                    if (ok) {
                        prefs.edit().putBoolean(KEY_EVER_CONNECTED, true).apply()
                        val daemonStarted = bootstrapPersistentDaemonLocked()
                        _state.value = AdbState.CONNECTED
                        if (daemonStarted) {
                            true to "Terhubung ke $cleanHost:$port · UID ${_daemonUid.value} persisten aktif."
                        } else {
                            true to "Terhubung ke $cleanHost:$port"
                        }
                    } else {
                        _state.value = AdbState.DISCONNECTED
                        val msg = "Gagal konek ke $cleanHost:$port"
                        _lastError.value = msg
                        false to msg
                    }
                }.getOrElse { t ->
                    _state.value = AdbState.DISCONNECTED
                    val msg = "Error connect: ${t.message ?: t.javaClass.simpleName}"
                    _lastError.value = msg
                    false to msg
                }
            }
        }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock {
            stopDaemonLocked()
            runCatching { manager.disconnect() }
            _isPersistentDaemon.value = false
            _state.value = AdbState.DISCONNECTED
        }
    }

    override suspend fun exec(command: String): ExecResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        mutex.withLock {
            // 1. Prefer persistent UID 2000 loopback daemon (survives Wi-Fi & Wireless Debugging off)
            if (daemonAlive || tryReconnectDaemonLocked()) {
                val daemonRes = execViaDaemonLocked(command, start)
                if (daemonRes != null) {
                    return@withContext daemonRes
                }
                // Daemon died unexpectedly; fall through to Wireless ADB stream
                daemonAlive = false
                _isPersistentDaemon.value = false
            }

            // 2. Fallback to active Wireless ADB TLS socket (and re-bootstrap daemon if connected)
            if (!isAdbSocketConnected) {
                val discovered = _discoveredConnect.value
                if (discovered != null && prefs.getBoolean(KEY_EVER_CONNECTED, false)) {
                    val reconnected = runCatching { manager.connect(discovered.host, discovered.port) }.getOrDefault(false)
                    if (reconnected) {
                        bootstrapPersistentDaemonLocked()
                        _state.value = AdbState.CONNECTED
                    }
                }
            }

            if (!isAdbSocketConnected) {
                _state.value = AdbState.DISCONNECTED
                return@withContext ExecResult(
                    exitCode = -1,
                    output = "Koneksi Langsung belum aktif.",
                    backend = ActiveBackend.WIRELESS_ADB,
                    durationMs = System.currentTimeMillis() - start
                )
            }

            return@withContext execViaAdbStreamLocked(command, start)
        }
    }

    private fun execViaAdbStreamLocked(command: String, startMs: Long): ExecResult {
        return runCatching {
            val sentinel = "__YONBOX_EXIT__"
            val wrapped = "($command) 2>&1; printf '\\n${sentinel}:%d\\n' \$?"
            val stream = manager.openStream("shell:$wrapped")
            val raw = stream.use { s ->
                BufferedReader(InputStreamReader(s.openInputStream())).use { reader ->
                    reader.readText()
                }
            }
            val idx = raw.lastIndexOf("$sentinel:")
            if (idx >= 0) {
                val body = raw.substring(0, idx).trimEnd()
                val code = raw.substring(idx + sentinel.length + 1).trim().toIntOrNull() ?: 0
                ExecResult(code, body, ActiveBackend.WIRELESS_ADB, System.currentTimeMillis() - startMs)
            } else {
                ExecResult(0, raw.trimEnd(), ActiveBackend.WIRELESS_ADB, System.currentTimeMillis() - startMs)
            }
        }.getOrElse { t ->
            if (!isReady) _state.value = AdbState.DISCONNECTED
            ExecResult(
                exitCode = 1,
                output = "ADB exec error: ${t.message ?: t.javaClass.simpleName}",
                backend = ActiveBackend.WIRELESS_ADB,
                durationMs = System.currentTimeMillis() - startMs
            )
        }
    }

    private suspend fun bootstrapPersistentDaemonLocked(): Boolean {
        if (tryReconnectDaemonLocked()) return true
        if (!isAdbSocketConnected) return false

        val newPort = 43000 + SecureRandom().nextInt(14000)
        val newToken = generateHexToken()
        val appPkg = appContext.packageName
        val launchCmd = """
            YONBOX_APK=${'$'}(pm path $appPkg 2>/dev/null | head -n1 | sed 's/^package://')
            if [ -n "${'$'}YONBOX_APK" ]; then
              (printf '%s\n' '$newToken' | nohup env CLASSPATH="${'$'}YONBOX_APK" app_process /system/bin id.yonbox.app.shell.YonboxShellDaemon $newPort >/dev/null 2>&1 &)
              sleep 0.25
              echo DAEMON_LAUNCHED
            else
              echo DAEMON_NO_APK
            fi
        """.trimIndent()

        val launchRes = execViaAdbStreamLocked(launchCmd, System.currentTimeMillis())
        if (!launchRes.output.contains("DAEMON_LAUNCHED")) {
            return false
        }

        repeat(6) {
            val uid = pingDaemon(newPort, newToken)
            if (uid != null) {
                daemonPort = newPort
                daemonToken = newToken
                daemonAlive = true
                _daemonUid.value = uid
                _isPersistentDaemon.value = true
                prefs.edit()
                    .putInt(KEY_DAEMON_PORT, newPort)
                    .putString(KEY_DAEMON_TOKEN, newToken)
                    .apply()
                return true
            }
            delay(160L)
        }
        return false
    }

    private fun tryReconnectDaemonLocked(): Boolean {
        val port = if (daemonPort > 0) daemonPort else prefs.getInt(KEY_DAEMON_PORT, 0)
        val token = daemonToken.ifBlank { prefs.getString(KEY_DAEMON_TOKEN, "").orEmpty() }
        if (port !in 1024..65535 || token.length < 32) {
            daemonAlive = false
            _isPersistentDaemon.value = false
            return false
        }
        val uid = pingDaemon(port, token)
        return if (uid != null) {
            daemonPort = port
            daemonToken = token
            daemonAlive = true
            _daemonUid.value = uid
            _isPersistentDaemon.value = true
            _state.value = AdbState.CONNECTED
            true
        } else {
            daemonAlive = false
            _isPersistentDaemon.value = false
            false
        }
    }

    private fun pingDaemon(port: Int, token: String): Int? {
        return runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 600)
                s.soTimeout = 1000
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                writer.write("$token PING\n")
                writer.flush()
                val resp = reader.readLine()?.trim().orEmpty()
                if (resp.startsWith("PONG:")) {
                    resp.split(":").getOrNull(1)?.toIntOrNull() ?: 2000
                } else null
            }
        }.getOrNull()
    }

    private fun execViaDaemonLocked(command: String, startMs: Long): ExecResult? {
        val port = daemonPort
        val token = daemonToken
        if (port !in 1024..65535 || token.length < 32) return null

        return runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 1500)
                s.soTimeout = 45_000
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                val b64Cmd = Base64.encodeToString(command.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                writer.write("$token EXEC $b64Cmd\n")
                writer.flush()
                val line = reader.readLine() ?: return null
                if (!line.startsWith("RESULT ")) return null
                val parts = line.split(" ", limit = 3)
                val code = parts.getOrNull(1)?.toIntOrNull() ?: 1
                val b64Out = parts.getOrNull(2).orEmpty()
                val out = if (b64Out.isNotEmpty()) {
                    String(Base64.decode(b64Out, Base64.DEFAULT), StandardCharsets.UTF_8)
                } else ""
                ExecResult(code, out, ActiveBackend.WIRELESS_ADB, System.currentTimeMillis() - startMs)
            }
        }.getOrNull()
    }

    private fun stopDaemonLocked() {
        val port = if (daemonPort > 0) daemonPort else prefs.getInt(KEY_DAEMON_PORT, 0)
        val token = daemonToken.ifBlank { prefs.getString(KEY_DAEMON_TOKEN, "").orEmpty() }
        if (port in 1024..65535 && token.length >= 32) {
            runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", port), 600)
                    s.soTimeout = 800
                    val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
                    writer.write("$token STOP\n")
                    writer.flush()
                }
            }
        }
        daemonPort = 0
        daemonToken = ""
        daemonAlive = false
        prefs.edit().remove(KEY_DAEMON_PORT).remove(KEY_DAEMON_TOKEN).apply()
    }

    private fun generateHexToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "yonbox_direct_adb_v1"
        private const val KEY_DAEMON_PORT = "daemon_port"
        private const val KEY_DAEMON_TOKEN = "daemon_token"
        private const val KEY_EVER_CONNECTED = "ever_connected"
    }
}
