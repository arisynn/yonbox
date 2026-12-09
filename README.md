<p align="center">
  <img src="branding/kit_v2/Yonbox_Branding_Kit/06_Banners/readme_header_dark.svg" alt="Yonbox Banner" width="100%" />
</p>

<h1 align="center">Yonbox</h1>

<p align="center">
  Minimalist Per-App Android Gaming, Console Launcher & Ultra Battery Toolbox<br/>
  <strong>Android 7.0+ (minSdk 24) · ARM64 &amp; ARMv7 · No Root Required</strong>
</p>

<p align="center">
  <a href="https://github.com/arisynn/yonbox/actions/workflows/build-apk.yml">
    <img src="https://github.com/arisynn/yonbox/actions/workflows/build-apk.yml/badge.svg" alt="CI Build" />
  </a>
  <a href="https://github.com/arisynn/yonbox/releases">
    <img src="https://img.shields.io/github/v/release/arisynn/yonbox?color=0554F7&label=Official%20Release" alt="Latest Official Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Apache--2.0-10B981.svg" alt="License: Apache 2.0" />
  </a>
</p>

---

## Highlights

- **100% OS-Native & Account-Safe:** Uses only documented Android shell & binder APIs (`am compat`, `cmd game`, `cmd package compile`, `cmd netpolicy`, `cmd role`, `IPackageManager.setPackagesSuspendedAsUser`, `settings`, `cmd notification`, `cmd power`, `am force-stop`). Never modifies game files, OBBs, APKs, or game process memory.
- **Per-App Tuning (`Permainan`):** Per-game **Render Scale (`30%–100%`)** and **FPS Lock (`30 / 45 / 60 / 90 / 120 FPS`)** with automatic device & game FPS capability checks — strictly isolated from global display/thermal settings.
- **Yonbox Console (`Beta` Channel):** Turns your phone into a dedicated **Landscape Game Console Launcher**:
  - Assigns Yonbox Console as temporary primary Home launcher (`android.app.role.HOME`) and disables Notification Shade / Quick Settings / Recents natively via `cmd statusbar send-disable-flag`.
  - Freezes non-game apps (`pm suspend`), suppresses OEM sidebars, prioritizes network traffic (`cmd netpolicy`), and replaces Control Center with **Yonbox Sidekick** (live telemetry, Adem/Booster/Hz switcher, Wi-Fi/BT/Brightness/Volume, Screenshot, and properly proportioned Floating Windows exclusively for excepted apps).
  - Resumes background games seamlessly without relogin, plus completely reversible exit restoration & `BOOT_COMPLETED` failsafe.
- **System Session & Hemat Baterai Ultra (`Sistem`):** Live temperature/ping/headroom deck, `Adem / Booster` display Hz lock, `Focus DND`, `0.5x` animation speed, and manual **Hemat Baterai Ultra** with native `"Buka 5 Menit"` auto re-freeze dialog.
- **Dual Privileged Connection (`Koneksi`):** Choose **Koneksi Langsung** (built-in Wireless ADB with Shizuku-style inline notification pairing) or **Shizuku** — no PC cable needed.

---

## Side-by-Side Channels (Official vs Beta)

Yonbox ships two separate Android `applicationId` flavors so **Official** and **Beta** can stay installed side-by-side without overwriting each other:

| Channel | Package ID | Launcher Label | Target |
| :--- | :--- | :--- | :--- |
| **Official** | `id.yonbox.app` | `Yonbox` | Stable public releases ([Releases](https://github.com/arisynn/yonbox/releases)) |
| **Beta** | `id.yonbox.app.beta` | `Yonbox Beta` | Experimental builds (such as **Yonbox Console Mode**) |

Both apps share a mutual safe list so neither version suspends or stops the other.

---

## Build from Source

Requires **JDK 17** and **Android SDK Platform 35** (`build-tools;35.0.0`):

```bash
# Run unit tests for both flavors
./gradlew testOfficialDebugUnitTest testBetaDebugUnitTest

# Build APKs per channel
./gradlew assembleOfficialRelease
./gradlew assembleBetaRelease
```

APKs are also automatically built and verified in [GitHub Actions](.github/workflows/build-apk.yml).

---

## Project Structure

```text
app/src/main/java/id/yonbox/app/
├── data/          # Preferences, per-app profiles, ConsoleArtworkRepository
├── domain/        # CommandBuilder, SmartModeEngine, UltraBatteryEngine, ConsoleModeEngine
├── service/       # Foreground guards (ConsoleGuard, UltraBatteryWatcher, Pairing, Session)
├── shell/         # HybridCommandExecutor, ShizukuExecutor, Standalone WirelessAdbExecutor
├── update/        # GitHub Release checker & in-app APK updater
└── ui/            # Jetpack Compose screens, Branding Kit v2 SVGs, Yonbox GameConsoleActivity
branding/          # Official Yonbox SVG assets & Branding Kit v2 tokens
```

---

## Developer & Support

- **Developer:** Karisyono
- **Instagram:** [@kryn.yon](https://www.instagram.com/kryn.yon)
- **Contact Support:** [yonbox.assist@outlook.co.id](mailto:yonbox.assist@outlook.co.id)
- **Donate (Saweria):** [saweria.co/Karisyono](https://saweria.co/Karisyono)

Licensed under the [Apache License 2.0](LICENSE).
