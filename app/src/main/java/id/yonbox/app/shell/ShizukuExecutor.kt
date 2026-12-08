package id.yonbox.app.shell

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import id.yonbox.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class ShizukuState(val label: String) {
    UNAVAILABLE("Shizuku tidak aktif"),
    NEEDS_PERMISSION("Perlu izin Shizuku"),
    BINDING("Menghubungkan Shizuku..."),
    READY("Shizuku Siap")
}

class ShizukuExecutor(private val appContext: Context) : CommandExecutor {

    private val _state = MutableStateFlow(ShizukuState.UNAVAILABLE)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val _uid = MutableStateFlow(-1)
    val uid: StateFlow<Int> = _uid.asStateFlow()

    private var userService: IShellUserService? = null
    private val mutex = Mutex()

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("yonbox_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                val iface = IShellUserService.Stub.asInterface(service)
                userService = iface
                _uid.value = runCatching { iface.uid }.getOrDefault(2000)
                _state.value = ShizukuState.READY
            } else {
                userService = null
                _state.value = ShizukuState.UNAVAILABLE
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            _uid.value = -1
            refreshState()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
        if (hasPermission()) {
            bindService()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        _uid.value = -1
        _state.value = ShizukuState.UNAVAILABLE
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQ_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                bindService()
            } else {
                _state.value = ShizukuState.NEEDS_PERMISSION
            }
        }
    }

    fun startListening() {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshState()
        if (isBinderAlive() && hasPermission()) {
            bindService()
        }
    }

    fun stopListening() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
        unbindService()
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            appContext.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        }.getOrDefault(false)
    }

    fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean {
        if (!isBinderAlive()) return false
        return runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun refreshState() {
        _state.value = when {
            !isBinderAlive() -> ShizukuState.UNAVAILABLE
            !hasPermission() -> ShizukuState.NEEDS_PERMISSION
            userService?.asBinder()?.pingBinder() == true -> ShizukuState.READY
            else -> ShizukuState.BINDING
        }
    }

    fun requestPermission() {
        if (!isBinderAlive()) {
            _state.value = ShizukuState.UNAVAILABLE
            return
        }
        if (hasPermission()) {
            bindService()
        } else {
            runCatching { Shizuku.requestPermission(SHIZUKU_PERMISSION_REQ_CODE) }
        }
    }

    fun bindService() {
        if (!isBinderAlive() || !hasPermission()) {
            refreshState()
            return
        }
        if (userService?.asBinder()?.pingBinder() == true) {
            _state.value = ShizukuState.READY
            return
        }
        _state.value = ShizukuState.BINDING
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            _state.value = ShizukuState.UNAVAILABLE
        }
    }

    fun unbindService() {
        runCatching {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
        userService = null
        _uid.value = -1
    }

    val isReady: Boolean
        get() = userService?.asBinder()?.pingBinder() == true

    suspend fun ensureReady(): Boolean {
        if (isReady) return true
        if (!isBinderAlive() || !hasPermission()) return false
        bindService()
        repeat(20) {
            if (isReady) return true
            delay(100)
        }
        return isReady
    }

    override suspend fun exec(command: String): ExecResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        mutex.withLock {
            if (!ensureReady()) {
                return@withContext ExecResult(
                    exitCode = -1,
                    output = "Shizuku belum siap atau izin belum diberikan.",
                    backend = ActiveBackend.SHIZUKU,
                    durationMs = System.currentTimeMillis() - start
                )
            }
            val raw = runCatching { userService!!.exec(command) }
                .getOrElse { "EXIT:1\n${it.javaClass.simpleName}: ${it.message}" }
            val parsed = parseShellResponse(raw)
            ExecResult(
                exitCode = parsed.first,
                output = parsed.second,
                backend = ActiveBackend.SHIZUKU,
                durationMs = System.currentTimeMillis() - start
            )
        }
    }

    companion object {
        const val SHIZUKU_PERMISSION_REQ_CODE = 7701

        internal fun parseShellResponse(raw: String): Pair<Int, String> {
            val nl = raw.indexOf('\n')
            val firstLine = if (nl >= 0) raw.substring(0, nl) else raw
            val body = if (nl >= 0) raw.substring(nl + 1) else ""
            val exitCode = firstLine.removePrefix("EXIT:").trim().toIntOrNull() ?: 1
            return exitCode to body
        }
    }
}
