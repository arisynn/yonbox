# Changelog

All notable changes to **Yonbox** are documented in this file.

## [0.2.3] - 2026-12-10

### Added
- **Shizuku-Style Persistent UID 2000 Daemon (`YonboxShellDaemon`):** Direct Wireless ADB (`Koneksi Langsung`) now bootstraps a lightweight loopback-only UID 2000 daemon authenticated with a per-session 256-bit random token over stdin. After pairing once and connecting once, UID 2000 stays alive across Yonbox restarts and even when Wi-Fi or Wireless Debugging is turned off (until device reboot), with automatic instant reconnect on app launch.
- **No-ADB Floating Performance HUD (`PerformanceHudService`):** Lightweight draggable overlay pill displaying live Choreographer FPS / display Hz, color-coded battery temperature, live power draw (W), battery %, and available RAM — works 100% without ADB.
- **Expanded Local (No-ADB) Controls & Telemetry:** Added live RAM available/total and battery power draw (W & mA) telemetry, quick brightness presets (`25% / 50% / 75% / 100%`), screen timeout presets (`1m / 5m / 10m / 30m`), media volume presets, ringer mute toggle, touch feedback mute toggle, display settings shortcut, and per-game **Info / Cache** quick shortcut.

### Changed
- **Cleaner Non-Promotional UI:** Removed all "Premium", "Gratis", and crown badge labels across the app and replaced them with concise, neutral technical labels (`Tanpa ADB` / `Butuh ADB` / `UID 2000`).

---

## [0.2.2] - 2026-12-10

### Added
- **Standard vs Free Premium Separation:** Clearly separated no-ADB Standard controls (Focus DND, Brightness Lock, telemetry, game launcher) from free ADB/Shizuku Premium controls.

### Fixed
- **Stuck 60Hz Refresh Rate Prevention (HyperOS / Android 12+):**
  - Persisted active System Session state (`Adem` / `Booster`) across app restarts and added automatic live OS refresh-rate lock detection (`CommandBuilder.detectActiveSessionLabelFromOs` + `ToolboxController.syncSystemSessionStateFromOs`) so Tab **Sesi** always shows real locked-Hz status and surfaces the one-tap restore button.
  - Fixed **Hemat Baterai Ultra** restore (`UltraBatteryEngine`) when backed-up refresh rate or power keys were `"null"` or captured during HyperOS dynamic-idle 60Hz, preventing permanent 60Hz lock after deactivation.
  - Fixed **Yonbox Console** exit (`ConsoleModeEngine`) so stale HyperOS dynamic-idle `miui_refresh_rate=60` or leftover Yonbox `min_refresh_rate=60` session locks never overwrite clean `maxHz` / adaptive restoration.
  - Enhanced `YonboxApp.querySupportedRefreshRates()` to inspect `Display.Mode.alternativeRefreshRates` on Android 12+ alongside primary mode refresh rates.

---

## [0.2.1] - 2026-12-09

### Fixed
- **HyperOS Sidebar Restore (`DockAssistantView` Surface Recovery):** Stopped revoking `SYSTEM_ALERT_WINDOW` on `uid=1000` `com.miui.securitycenter` during Console Mode entry (suppresses Xiaomi sidebar cleanly via `dock_switch_status=0` and `side_button=0`), and added an ordered `SYSTEM_ALERT_WINDOW allow` + settle pause + `dock_switch_status` `0 -> 1` toggle on Console Mode exit so `DockAssistantView` reliably recreates its touch hitbox above `GestureStubRight`.
- **Reboot Recovery (`thawPendingConsoleApps`):** Restores full backed-up Console settings, Home role, and Xiaomi sidebar toggles instead of thawing packages alone.

---

## [0.2.0] - 2026-12-09

### Added
- **Yonbox Console Mode:** Dedicated landscape game console launcher (`GameConsoleActivity`) featuring adaptive icon-tinted Deep Navy backdrops, quick game shelf, live hardware telemetry, and resume-without-relogin support (`LANJUTKAN` / `Tutup Game`).
- **Yonbox Sidekick:** Compact floating mini-dock (`ConsoleSidekickOverlay`) with swipe-only open (prevents accidental mid-game taps), hold-to-drag edge snap (Left/Right persistence), Wi-Fi/Bluetooth toggles & scoped network/TWS pickers, notification DND toggle, RAM cleaner, slim brightness bar, and 9:16 Freeform Floating Windows exclusively for user-excepted apps.
- **Total Console Isolation:** Full non-allowed app freeze (`pm suspend`), native StatusBar shade/QS/Recents/peek lockdown (`cmd statusbar send-disable-flag`), 4-layer notification suppression, OEM sidebar suppression (`dock_switch_status`, `side_button`), `cmd netpolicy` UID allowlisting, and `BOOT_COMPLETED` failsafe recovery.
- **Channel-Aware Verified Updater (`UpdateChecker`):** Verifies SHA-256 checksums against release `sha256sums.txt`, validates matching package ID (`id.yonbox.app` vs `id.yonbox.app.beta`), and checks APK signing certificates before installation.
- **Side-by-Side Gradle Flavors:** Separated `official` (`id.yonbox.app`) and `beta` (`id.yonbox.app.beta`, *Yonbox Beta*) for safe concurrent testing.

### Fixed
- Enabled Android Lint checks on release builds (`checkReleaseBuilds = true`, `abortOnError = true`) and CI `-PstrictReleaseSigning=true` enforcement.
- Replaced narrow portrait-sized dialogs in Console Mode with full 2-column landscape dialogs.
- Fixed cross-channel update collision so Beta builds only track prerelease Beta releases and Official builds track stable Official releases.

---

## [0.1.0] - 2026-12-09

### Added
- Initial public release of Yonbox (`id.yonbox.app`).
- **Permainan (Per-App Profiles):** Auto-detect installed games, per-game Render Scale (`30%–100%`), FPS Lock (`30–120 FPS`) with device & GameManager FPS cap detection, `speed-profile` ART optimization, and Smart Modes (`Otomatis / Normal / Adem / Kompetitif / Kustom`).
- **Sistem & Hemat Baterai Ultra:** Live telemetry deck, Ping/Jitter test, display Hz locks (`Adem` / `Booster`), Focus DND, Brightness Lock, `0.5x` animation speed, RAM cleaner, and manual-keep Ultra Battery Saver with native `"Buka 5 Menit"` dialog & auto re-freeze watcher.
- **Koneksi (Dual Privileged Backends):** Built-in **Koneksi Langsung** (Standalone Wireless ADB with Shizuku-style inline notification pairing) and **Shizuku** integration.
- **Branding Kit v2:** Pure-SVG icons, adaptive Light/Dark Navy (`#080F32`) + Electric Blue (`#0554F7`) theme, and 60fps *Snake-Up-Into-Strip* animated splash screen with synced audio SFX.
