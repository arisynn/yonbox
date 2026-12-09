package id.yonbox.app.shell

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import id.yonbox.app.BuildConfig
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.security.PrivateKey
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

    private var nsdManager: NsdManager? = null
    private var pairingListener: NsdManager.DiscoveryListener? = null
    private var connectListener: NsdManager.DiscoveryListener? = null

    val isReady: Boolean
        get() = runCatching { manager.isConnected }.getOrDefault(false)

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
                        true to "Pairing berhasil! Sekarang tap Auto-Connect."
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
                    _state.value = AdbState.CONNECTED
                    true to "Wireless ADB berhasil terhubung!"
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
                        _state.value = AdbState.CONNECTED
                        true to "Terhubung ke $cleanHost:$port"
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
            runCatching { manager.disconnect() }
            _state.value = AdbState.DISCONNECTED
        }
    }

    override suspend fun exec(command: String): ExecResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        mutex.withLock {
            if (!isReady) {
                _state.value = AdbState.DISCONNECTED
                return@withContext ExecResult(
                    exitCode = -1,
                    output = "Wireless ADB belum terhubung.",
                    backend = ActiveBackend.WIRELESS_ADB,
                    durationMs = System.currentTimeMillis() - start
                )
            }
            return@withContext runCatching {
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
                    ExecResult(code, body, ActiveBackend.WIRELESS_ADB, System.currentTimeMillis() - start)
                } else {
                    ExecResult(0, raw.trimEnd(), ActiveBackend.WIRELESS_ADB, System.currentTimeMillis() - start)
                }
            }.getOrElse { t ->
                if (!isReady) _state.value = AdbState.DISCONNECTED
                ExecResult(
                    exitCode = 1,
                    output = "ADB exec error: ${t.message ?: t.javaClass.simpleName}",
                    backend = ActiveBackend.WIRELESS_ADB,
                    durationMs = System.currentTimeMillis() - start
                )
            }
        }
    }
}
