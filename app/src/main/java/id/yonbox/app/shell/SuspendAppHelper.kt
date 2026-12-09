package id.yonbox.app.shell

import android.os.Build
import android.os.IBinder
import android.os.PersistableBundle
import androidx.annotation.Keep
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.system.exitProcess

/**
 * Executed via `CLASSPATH=<apk> app_process /system/bin id.yonbox.app.shell.SuspendAppHelper suspend <pkgs...>`
 * under UID 2000 (com.android.shell) for BOTH Shizuku and Koneksi Langsung (Wireless ADB).
 *
 * Uses Android's native `IPackageManager.setPackagesSuspendedAsUser` with a custom `SuspendDialogInfo`
 * featuring a "Buka 5 Menit" (`BUTTON_ACTION_UNSUSPEND`) button so tapping any greyed-out frozen app
 * lets the user temporarily unlock it directly from the OS dialog!
 */
@Keep
object SuspendAppHelper {

    private const val CALLING_PKG = "com.android.shell"
    private const val BUTTON_ACTION_UNSUSPEND = 1
    private const val DIALOG_TITLE = "Dibekukan oleh Yonbox"
    private const val DIALOG_MESSAGE =
        "%1\$s sedang dibekukan untuk hemat baterai. Ketuk 'Buka 5 Menit' untuk memakai sebentar."
    private const val DIALOG_BUTTON = "Buka 5 Menit"
    private const val CONSOLE_DIALOG_TITLE = "Terkunci oleh Yonbox Console"
    private const val CONSOLE_DIALOG_MESSAGE =
        "%1\$s dibekukan sementara untuk fokus game. Keluar dari Yonbox Console atau tambahkan ke Pengecualian untuk membukanya."

    @Keep
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.size < 2) {
            System.err.println("Usage: SuspendAppHelper <suspend|suspend_console|unsuspend> <pkg1> [pkg2...]")
            exitProcess(2)
        }
        val mode = args[0].lowercase()
        val isConsoleStrict = mode == "suspend_console"
        val suspend = when (mode) {
            "suspend", "suspend_console" -> true
            "unsuspend" -> false
            else -> {
                System.err.println("Unknown mode: $mode")
                exitProcess(2)
            }
        }
        val packages = args.drop(1).filter { it.isNotBlank() }.distinct()
        if (packages.isEmpty()) {
            println("SUSPEND_HELPER_OK:0")
            exitProcess(0)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            System.err.println("SUSPEND_HELPER_UNSUPPORTED_API:${Build.VERSION.SDK_INT}")
            exitProcess(1)
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
            }

            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getDeclaredMethod("getService", String::class.java)
            val binder = getService.invoke(null, "package") as? IBinder
                ?: error("PackageManager binder unavailable")

            val stubClass = Class.forName("android.content.pm.IPackageManager\$Stub")
            val asInterface = stubClass.getDeclaredMethod("asInterface", IBinder::class.java)
            val ipm = asInterface.invoke(null, binder) ?: error("IPackageManager interface null")

            val dialogInfo = if (suspend) buildSuspendDialogInfo(consoleStrict = isConsoleStrict) else null

            val method = ipm.javaClass.methods.firstOrNull { m ->
                m.name == "setPackagesSuspendedAsUser" &&
                    m.parameterTypes.size >= 7 &&
                    m.parameterTypes[0] == Array<String>::class.java &&
                    m.parameterTypes[1] == Boolean::class.javaPrimitiveType
            } ?: error("setPackagesSuspendedAsUser not found on ${ipm.javaClass.name}")

            var failedCount = 0
            packages.chunked(40).forEach { chunk ->
                val invokeArgs = buildInvocationArgs(
                    paramTypes = method.parameterTypes,
                    packages = chunk.toTypedArray(),
                    suspend = suspend,
                    dialogInfo = dialogInfo
                )
                val res = method.invoke(ipm, *invokeArgs)
                if (res is Array<*>) {
                    failedCount += res.size
                }
            }

            val succeeded = (packages.size - failedCount).coerceAtLeast(0)
            println("SUSPEND_HELPER_OK:$succeeded")
            exitProcess(0)
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            System.err.println("SUSPEND_HELPER_ERR:${cause.javaClass.simpleName}: ${cause.message}")
            exitProcess(1)
        }
    }

    private fun buildSuspendDialogInfo(consoleStrict: Boolean): Any? {
        return runCatching {
            val builderClass = Class.forName("android.content.pm.SuspendDialogInfo\$Builder")
            val builder = builderClass.getDeclaredConstructor().newInstance()

            // Title (API 30+)
            runCatching {
                builderClass.getMethod("setTitle", String::class.java)
                    .invoke(builder, if (consoleStrict) CONSOLE_DIALOG_TITLE else DIALOG_TITLE)
            }

            // Message (API 29+)
            runCatching {
                builderClass.getMethod("setMessage", String::class.java)
                    .invoke(builder, if (consoleStrict) CONSOLE_DIALOG_MESSAGE else DIALOG_MESSAGE)
            }

            if (!consoleStrict) {
                // Neutral button text "Buka 5 Menit" (API 30+) — Ultra Battery only
                runCatching {
                    builderClass.getMethod("setNeutralButtonText", String::class.java)
                        .invoke(builder, DIALOG_BUTTON)
                }

                // Neutral button action BUTTON_ACTION_UNSUSPEND = 1 (API 30+)
                runCatching {
                    builderClass.getMethod("setNeutralButtonAction", Int::class.javaPrimitiveType)
                        .invoke(builder, BUTTON_ACTION_UNSUSPEND)
                }
            }

            builderClass.getMethod("build").invoke(builder)
        }.getOrNull()
    }

    /**
     * Dynamically adapts to all Android 10–16 `setPackagesSuspendedAsUser` overloads:
     * - API 29–33 (7 args): (String[], boolean, PersistableBundle, PersistableBundle, SuspendDialogInfo, String callingPkg, int userId)
     * - API 34 early (8 args): (..., SuspendDialogInfo, String suspendingPkg, int suspendingUserId, int targetUserId)
     * - API 34–36 (9 args): (..., SuspendDialogInfo, int flags, String suspendingPkg, int suspendingUserId, int targetUserId)
     */
    private fun buildInvocationArgs(
        paramTypes: Array<Class<*>>,
        packages: Array<String>,
        suspend: Boolean,
        dialogInfo: Any?
    ): Array<Any?> {
        var seenString = false
        return Array(paramTypes.size) { idx ->
            val type = paramTypes[idx]
            when {
                type == Array<String>::class.java -> packages
                type == Boolean::class.javaPrimitiveType || type == Boolean::class.javaObjectType -> suspend
                type == PersistableBundle::class.java -> null
                type.name == "android.content.pm.SuspendDialogInfo" -> dialogInfo
                type == String::class.java -> {
                    seenString = true
                    CALLING_PKG
                }
                type == Int::class.javaPrimitiveType || type == Int::class.javaObjectType -> {
                    // flags (before String) = 0; suspendingUserId / targetUserId (after String) = 0
                    if (seenString) 0 else 0
                }
                else -> null
            }
        }
    }
}
