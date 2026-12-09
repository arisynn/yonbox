<p align="center">
  <img src="branding/kit_v2/Yonbox_Branding_Kit/06_Banners/readme_header_dark.svg" alt="Yonbox Banner" width="100%" />
</p>

<h1 align="center">Yonbox</h1>

<p align="center">
  <strong>YONBOX — Your Android. Your Console. Your Rules.</strong><br/>
  Minimalist Per-App Android Gaming, Dedicated Console Launcher &amp; Ultra Battery Toolbox<br/>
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

## Visual Showcase

<p align="center">
  <img src="branding/showcase/yonbox_showcase.gif" alt="Yonbox Showcase Animation" width="88%" />
</p>

<p align="center">
  <img src="branding/showcase/yonbox_home.png" alt="Yonbox Per-App Gaming Tab" width="29%" />
  &nbsp;&nbsp;
  <img src="branding/showcase/yonbox_console.png" alt="Yonbox Console Landscape Launcher & Sidekick" width="63%" />
</p>

---

## Key Features

- **OS-Native & Non-Invasive Design:** Uses standard documented Android platform commands and binder APIs (`am compat`, `cmd game`, `cmd package compile`, `cmd netpolicy`, `cmd role`, `cmd statusbar`, `IPackageManager.setPackagesSuspendedAsUser`, `settings`, `cmd notification`, `am force-stop`). Yonbox never alters game APKs, OBB files, or game process memory. *(Note: external tool policies are governed by individual game publishers.)*
- **Per-App Tuning (`Permainan`):** Per-game **Render Scale (`30%–100%`)** and **FPS Lock (`30 / 45 / 60 / 90 / 120 FPS`)** with automatic device & GameManager FPS cap detection — strictly isolated from global system display and thermal settings.
- **Yonbox Console Mode:** Dedicated landscape game console launcher (`GameConsoleActivity`):
  - Assigns Yonbox Console as temporary Home launcher (`android.app.role.HOME`) and disables Notification Shade, Quick Settings, Recents, and notification peeking natively via `cmd statusbar send-disable-flag`.
  - Freezes competing non-game apps (`pm suspend`), enforces 4-layer notification lockdown, prioritizes network traffic (`cmd netpolicy`), and resumes active games seamlessly without relogin (`LANJUTKAN` / `Tutup Game`).
  - **Yonbox Sidekick:** Compact swipe-only floating mini-dock (`218dp`) with hold-to-drag Left/Right edge snap, live telemetry (`Hz · °C · %`), Wi-Fi/BT toggles & scoped network/TWS pickers, DND toggle, RAM cleaner, slim brightness bar, and proportioned 9:16 Freeform Floating Windows exclusively for user-excepted apps.
- **System Controls & Hemat Baterai Ultra (`Sistem`):** Live temperature, ping/jitter, thermal headroom deck, `Adem / Booster` display Hz locks, and manual **Hemat Baterai Ultra** with native `"Buka 5 Menit"` dialog & auto re-freeze watcher.
- **Dual Privileged Connection (`Koneksi`):** Choose **Koneksi Langsung** (built-in Wireless ADB with Shizuku-style inline notification pairing) or **Shizuku** — no PC cable required.
- **Channel-Verified Updater:** Checks GitHub Releases per channel (`Official` vs `Beta`), verifies APK **SHA-256 digests** against `sha256sums.txt`, and pins package name + V2/V1 release **signing certificate** before launching installation.

---

## Side-by-Side Channels (Official vs Beta)

| Channel | Package ID | Launcher Label | Target |
| :--- | :--- | :--- | :--- |
| **Official** | `id.yonbox.app` | `Yonbox` | Stable public releases ([Releases](https://github.com/arisynn/yonbox/releases)) |
| **Beta** | `id.yonbox.app.beta` | `Yonbox Beta` | Experimental builds installed cleanly side-by-side |

Both variants protect each other in their safety allowlists so neither freezes or kills the other.

---

## Android & OEM Compatibility Matrix

| Feature | AOSP / Pixel | Xiaomi / POCO HyperOS | Samsung One UI | OPPO / Realme / OnePlus | vivo / iQOO | Min OS |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **Per-App Render Scale & GameManager FPS** | Yes | Yes | Yes | Yes | Yes | Android 12+ |
| **ART `speed-profile` / Cleaner / DND** | Yes | Yes | Yes | Yes | Yes | Android 7+ |
| **Standalone Wireless ADB Pairing** | Yes | Yes | Yes | Yes | Yes | Android 11+ |
| **Shizuku Execution** | Yes | Yes | Yes | Yes | Yes | Android 7+ |
| **Console `pm suspend` & StatusBar Shade Lock** | Yes | Yes | Yes | Yes | Yes | Android 10+ |
| **Temporary Primary Home Role (`HOME`)** | Yes | 3-Button Full / Gesture Guard Fallback | Yes | Yes | Yes | Android 10+ |

---

## Measured Overhead & GPU Render Scaling (`POCO F7 Pro · Android 16`)

Measured directly on test device **POCO F7 Pro (`24117RK2CG`, Android 16 / SDK 36, `1440×3200` 120Hz)**:

| Metric / Preset | Resolution / Operation | Measured Value / Impact |
| :--- | :--- | :--- |
| Launcher app discovery | `cmd package query-activities` | **65 ms** |
| System telemetry & netpolicy probe | `cmd game` + `settings` + `cmd netpolicy` | **83 ms** |
| `ORIGINAL (100%)` | `1440 × 3200` (baseline) | 4.61M px/frame (0% savings) |
| `P75 (75%)` | `1080 × 2400` | **−44% GPU pixel load** |
| `P65 (~720p)` | `936 × 2080` | **−58% GPU pixel load** |
| `P50 (540p)` | `720 × 1600` | **−75% GPU pixel load** |
| `P35 (~360p)` | `504 × 1120` | **−88% GPU pixel load** |

---

## Build from Source

Requires **JDK 17** and **Android SDK Platform 35** (`build-tools;35.0.0`):

```bash
# Run lint quality checks & unit tests for both flavors
./gradlew lintOfficialDebug lintBetaDebug testOfficialDebugUnitTest testBetaDebugUnitTest

# Build release APKs (CI enforces -PstrictReleaseSigning=true)
./gradlew assembleOfficialRelease
./gradlew assembleBetaRelease
```

APKs are automatically linted, unit-tested, checksummed, and signed in [GitHub Actions](.github/workflows/build-apk.yml).

---

## Documentation & Policies

- [CHANGELOG.md](CHANGELOG.md) — Release history & version notes
- [ROADMAP.md](ROADMAP.md) — Upcoming milestones
- [PRIVACY.md](PRIVACY.md) — Zero-tracking / zero-ad privacy policy
- [SECURITY.md](SECURITY.md) — Threat model, APK certificate verification, & reboot recovery
- [CONTRIBUTING.md](CONTRIBUTING.md) — Architecture rules & PR guidelines
- [LICENSE](LICENSE) — Apache License 2.0 ([NOTICE](NOTICE))

---

## Developer & Support

- **Developer:** Karisyono
- **Instagram:** [@kryn.yon](https://www.instagram.com/kryn.yon)
- **Support & Security Email:** [yonbox.assist@outlook.co.id](mailto:yonbox.assist@outlook.co.id)
- **Donate (Saweria):** [saweria.co/Karisyono](https://saweria.co/Karisyono)
