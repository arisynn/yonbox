package id.yonbox.app.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import id.yonbox.app.YonboxApp
import id.yonbox.app.domain.ConsoleModeEngine

/**
 * Safety failsafe: if the device reboots unexpectedly while Console Mode was active:
 * 1. Locally disables `ConsoleHomeAlias` (zero ADB required) so normal Home launcher works immediately.
 * 2. Preserves `frozenPackages` with `pendingThawAfterReboot = true` so Yonbox displays a 1-tap
 *    recovery button to unsuspend all previously frozen apps once reopened.
 */
class ConsoleBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED) return

        val app = context.applicationContext as? YonboxApp
        val snapshot = app?.repository?.consoleSnapshot?.value
        if (snapshot?.active == true) {
            if (snapshot.frozenPackages.isNotEmpty()) {
                app.repository.saveConsoleSnapshot(
                    snapshot.copy(
                        active = false,
                        activeGamePackage = null,
                        pendingThawAfterReboot = true
                    )
                )
            } else {
                app.repository.clearConsoleSnapshot()
            }
        }

        runCatching {
            val alias = ComponentName(context.packageName, ConsoleModeEngine.CONSOLE_HOME_CLASS)
            context.packageManager.setComponentEnabledSetting(
                alias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
