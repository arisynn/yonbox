package id.yonbox.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import id.yonbox.app.domain.ConsoleModeOptions
import id.yonbox.app.domain.ConsoleModeSnapshot
import id.yonbox.app.domain.UltraBatterySnapshot
import id.yonbox.app.shell.BackendPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ProfileRepository(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences("yonbox_store_v1", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _profiles = MutableStateFlow<List<AppProfile>>(loadProfiles())
    val profiles: StateFlow<List<AppProfile>> = _profiles.asStateFlow()

    private val _hiddenPackages = MutableStateFlow<Set<String>>(loadHiddenPackages())
    val hiddenPackages: StateFlow<Set<String>> = _hiddenPackages.asStateFlow()

    private val _whitelist = MutableStateFlow<Set<String>>(loadWhitelist())
    val whitelist: StateFlow<Set<String>> = _whitelist.asStateFlow()

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _backendPreference = MutableStateFlow(loadBackendPreference())
    val backendPreference: StateFlow<BackendPreference> = _backendPreference.asStateFlow()

    private val _ultraBattery = MutableStateFlow(loadUltraBatterySnapshot())
    val ultraBattery: StateFlow<UltraBatterySnapshot> = _ultraBattery.asStateFlow()

    private val _ultraKeepPackages = MutableStateFlow(loadUltraKeepPackages())
    val ultraKeepPackages: StateFlow<Set<String>> = _ultraKeepPackages.asStateFlow()

    private val _consoleSnapshot = MutableStateFlow(loadConsoleSnapshot())
    val consoleSnapshot: StateFlow<ConsoleModeSnapshot> = _consoleSnapshot.asStateFlow()

    private val _consoleOptions = MutableStateFlow(loadConsoleOptions())
    val consoleOptions: StateFlow<ConsoleModeOptions> = _consoleOptions.asStateFlow()

    private val _activeSystemSessionLabel = MutableStateFlow(loadActiveSystemSessionLabel())
    val activeSystemSessionLabel: StateFlow<String?> = _activeSystemSessionLabel.asStateFlow()

    private fun loadProfiles(): List<AppProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AppProfile>>(raw) }.getOrDefault(emptyList())
    }

    private fun saveProfiles(list: List<AppProfile>) {
        _profiles.value = list
        prefs.edit().putString(KEY_PROFILES, json.encodeToString(list)).apply()
    }

    fun upsertProfile(profile: AppProfile) {
        unhidePackage(profile.packageName)
        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.packageName == profile.packageName }
        if (idx >= 0) {
            current[idx] = profile
        } else {
            current.add(0, profile)
        }
        saveProfiles(current)
    }

    fun removeProfile(packageName: String) {
        saveProfiles(_profiles.value.filterNot { it.packageName == packageName })
    }

    fun markApplied(packageName: String, timestampMs: Long?) {
        val current = _profiles.value.map {
            if (it.packageName == packageName) it.copy(lastAppliedAtMs = timestampMs) else it
        }
        saveProfiles(current)
    }

    fun markCompiled(packageName: String, timestampMs: Long) {
        val current = _profiles.value.map {
            if (it.packageName == packageName) it.copy(lastCompiledAtMs = timestampMs) else it
        }
        saveProfiles(current)
    }

    private fun loadHiddenPackages(): Set<String> {
        val raw = prefs.getString(KEY_HIDDEN, null) ?: return emptySet()
        return runCatching { json.decodeFromString<Set<String>>(raw) }.getOrDefault(emptySet())
    }

    fun hidePackage(packageName: String) {
        val updated = _hiddenPackages.value + packageName
        _hiddenPackages.value = updated
        prefs.edit().putString(KEY_HIDDEN, json.encodeToString(updated)).apply()
        removeProfile(packageName)
    }

    fun unhidePackage(packageName: String) {
        if (!_hiddenPackages.value.contains(packageName)) return
        val updated = _hiddenPackages.value - packageName
        _hiddenPackages.value = updated
        prefs.edit().putString(KEY_HIDDEN, json.encodeToString(updated)).apply()
    }

    fun clearHiddenPackages() {
        _hiddenPackages.value = emptySet()
        prefs.edit().remove(KEY_HIDDEN).apply()
    }

    private fun loadWhitelist(): Set<String> {
        val raw = prefs.getString(KEY_WHITELIST, null)
        if (raw == null) return DEFAULT_WHITELIST
        return runCatching { json.decodeFromString<Set<String>>(raw) }.getOrDefault(DEFAULT_WHITELIST)
    }

    fun toggleWhitelist(packageName: String) {
        val updated = _whitelist.value.toMutableSet()
        if (updated.contains(packageName)) {
            if (packageName !in PROTECTED_PACKAGES) updated.remove(packageName)
        } else {
            updated.add(packageName)
        }
        _whitelist.value = updated
        prefs.edit().putString(KEY_WHITELIST, json.encodeToString(updated)).apply()
    }

    private fun loadThemeMode(): ThemeMode {
        val name = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return runCatching { ThemeMode.valueOf(name) }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    private fun loadBackendPreference(): BackendPreference {
        val name = prefs.getString(KEY_BACKEND, BackendPreference.AUTO.name) ?: BackendPreference.AUTO.name
        return runCatching { BackendPreference.valueOf(name) }.getOrDefault(BackendPreference.AUTO)
    }

    fun setBackendPreference(pref: BackendPreference) {
        _backendPreference.value = pref
        prefs.edit().putString(KEY_BACKEND, pref.name).apply()
    }

    private fun loadUltraBatterySnapshot(): UltraBatterySnapshot {
        val raw = prefs.getString(KEY_ULTRA_BATTERY, null) ?: return UltraBatterySnapshot()
        return runCatching { json.decodeFromString<UltraBatterySnapshot>(raw) }.getOrDefault(UltraBatterySnapshot())
    }

    fun saveUltraBatterySnapshot(snapshot: UltraBatterySnapshot) {
        _ultraBattery.value = snapshot
        prefs.edit().putString(KEY_ULTRA_BATTERY, json.encodeToString(snapshot)).apply()
    }

    fun clearUltraBatterySnapshot() {
        _ultraBattery.value = UltraBatterySnapshot()
        prefs.edit().remove(KEY_ULTRA_BATTERY).apply()
    }

    private fun loadUltraKeepPackages(): Set<String> {
        val raw = prefs.getString(KEY_ULTRA_KEEP, null) ?: return emptySet()
        return runCatching { json.decodeFromString<Set<String>>(raw) }.getOrDefault(emptySet())
    }

    fun setUltraKeepPackages(packages: Set<String>) {
        _ultraKeepPackages.value = packages
        prefs.edit().putString(KEY_ULTRA_KEEP, json.encodeToString(packages)).apply()
    }

    fun addUltraKeepPackage(packageName: String) {
        if (packageName in _ultraKeepPackages.value) return
        setUltraKeepPackages(_ultraKeepPackages.value + packageName)
    }

    private fun loadConsoleSnapshot(): ConsoleModeSnapshot {
        val raw = prefs.getString(KEY_CONSOLE_SNAPSHOT, null) ?: return ConsoleModeSnapshot()
        return runCatching { json.decodeFromString<ConsoleModeSnapshot>(raw) }.getOrDefault(ConsoleModeSnapshot())
    }

    fun saveConsoleSnapshot(snapshot: ConsoleModeSnapshot) {
        _consoleSnapshot.value = snapshot
        prefs.edit().putString(KEY_CONSOLE_SNAPSHOT, json.encodeToString(snapshot)).apply()
    }

    fun clearConsoleSnapshot() {
        _consoleSnapshot.value = ConsoleModeSnapshot()
        prefs.edit().remove(KEY_CONSOLE_SNAPSHOT).apply()
    }

    private fun loadConsoleOptions(): ConsoleModeOptions {
        val raw = prefs.getString(KEY_CONSOLE_OPTIONS, null) ?: return ConsoleModeOptions()
        return runCatching { json.decodeFromString<ConsoleModeOptions>(raw) }.getOrDefault(ConsoleModeOptions())
    }

    fun saveConsoleOptions(options: ConsoleModeOptions) {
        _consoleOptions.value = options
        prefs.edit().putString(KEY_CONSOLE_OPTIONS, json.encodeToString(options)).apply()
    }

    private fun loadActiveSystemSessionLabel(): String? {
        return prefs.getString(KEY_ACTIVE_SYSTEM_SESSION, null)?.takeIf { it.isNotBlank() }
    }

    fun setActiveSystemSessionLabel(label: String?) {
        val clean = label?.trim()?.takeIf { it.isNotEmpty() }
        if (_activeSystemSessionLabel.value == clean) return
        _activeSystemSessionLabel.value = clean
        if (clean == null) {
            prefs.edit().remove(KEY_ACTIVE_SYSTEM_SESSION).apply()
        } else {
            prefs.edit().putString(KEY_ACTIVE_SYSTEM_SESSION, clean).apply()
        }
    }

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            pm.queryIntentActivities(intent, 0)
        }

        val seen = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>(resolved.size)
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == appContext.packageName || !seen.add(pkg)) continue
            val appInfo = ri.activityInfo?.applicationInfo
            val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            val isGame = isLikelyGame(pkg, appInfo)
            result.add(InstalledAppInfo(pkg, label, isGame))
        }
        result.sortedWith(compareByDescending<InstalledAppInfo> { it.isGame }.thenBy { it.label.lowercase() })
    }

    private fun isLikelyGame(pkg: String, appInfo: ApplicationInfo?): Boolean {
        if (pkg in EXCLUDED_NON_GAMES) return false
        if (appInfo != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo.category == ApplicationInfo.CATEGORY_GAME) {
                return true
            }
            @Suppress("DEPRECATION")
            if ((appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
                return true
            }
        }
        return isKnownGamePackage(pkg)
    }

    companion object {
        private const val KEY_PROFILES = "profiles_json"
        private const val KEY_HIDDEN = "hidden_pkgs_json"
        private const val KEY_WHITELIST = "whitelist_json"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_BACKEND = "backend_pref"
        private const val KEY_ULTRA_BATTERY = "ultra_battery_snapshot_json"
        private const val KEY_ULTRA_KEEP = "ultra_keep_pkgs_json"
        private const val KEY_CONSOLE_SNAPSHOT = "console_mode_snapshot_json"
        private const val KEY_CONSOLE_OPTIONS = "console_mode_options_json"
        private const val KEY_ACTIVE_SYSTEM_SESSION = "active_system_session_label"

        val PROTECTED_PACKAGES = setOf(
            "id.yonbox.app",
            "id.yonbox.app.beta",
            "moe.shizuku.privileged.api",
            "com.google.android.inputmethod.latin"
        )

        val DEFAULT_WHITELIST = PROTECTED_PACKAGES + setOf(
            "com.spotify.music",
            "com.yonzmusic.app",
            "com.google.android.apps.youtube.music",
            "app.revanced.android.apps.youtube.music",
            "app.morphe.android.apps.youtube.music",
            "com.termux"
        )

        val EXCLUDED_NON_GAMES = setOf(
            "com.google.android.play.games",
            "com.valvesoftware.android.steam.community",
            "com.nova.peshub22",
            "com.antutu.benchmark.full"
        )

        private val KNOWN_GAME_HINTS = listOf(
            "mobile.legends", "tencent.ig", "pubg", "mihoyo", "genshin", "honkai",
            "wuthering", "kurogame", "garena", "supercell", "konami.pesam", "mojang",
            "minecraft", "winlator", "egggame", "silksong", "miniclip", "mekorama",
            "shatteredpixel", "mindustry", "com.chess", "petkingdom", "onetmatch3",
            "animalconnect", "riotgames", "activision", "ea.gp", "gameloft", "roblox"
        )

        fun isKnownGamePackage(pkg: String): Boolean {
            if (pkg in EXCLUDED_NON_GAMES) return false
            val lower = pkg.lowercase()
            return KNOWN_GAME_HINTS.any { lower.contains(it) }
        }
    }
}
