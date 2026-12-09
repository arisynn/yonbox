package id.yonbox.app.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import id.yonbox.app.YonboxApp
import id.yonbox.app.domain.ConsoleModeEngine

/**
 * Safety failsafe: if the device reboots unexpectedly while Console Mode was active,
 * locally disables `.ConsoleHomeAlias` (requiring zero ADB privileges) and clears the
 * active Console snapshot so Android immediately falls back to the normal system launcher.
 */
class ConsoleBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED) return

        val app = context.applicationContext as? YonboxApp
        val snapshot = app?.repository?.consoleSnapshot?.value
        if (snapshot?.active == true) {
            app.repository.clearConsoleSnapshot()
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
