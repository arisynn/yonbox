package id.yonbox.app.domain

import id.yonbox.app.shell.ActiveBackend

/**
 * Separates Yonbox capabilities by technical permission level:
 * - [STANDARD]: Works locally using standard Android APIs (no ADB/Shizuku needed).
 * - [PREMIUM]: Advanced system-level controls requiring UID 2000 shell access via Direct ADB or Shizuku.
 */
enum class AccessTier(val label: String) {
    STANDARD("Lokal"),
    PREMIUM("ADB")
}

enum class PremiumFeature(
    val title: String,
    val shortSummary: String,
    val whyAdbNeeded: String,
    val category: String
) {
    PER_APP_PROFILE(
        title = "Profil Per-App (Scale & FPS)",
        shortSummary = "Downscale resolusi GPU & kunci batas FPS per game tanpa ubah sistem global.",
        whyAdbNeeded = "Mengubah skala render per-aplikasi (am compat) dan batas FPS GameManager (cmd game) membutuhkan akses shell UID 2000 (Koneksi Langsung atau Shizuku).",
        category = "Permainan"
    ),
    ART_OPTIMIZER(
        title = "ART Anti-Stutter",
        shortSummary = "Kompilasi profil speed-profile ART agar transisi & frame game lebih mulus.",
        whyAdbNeeded = "Kompilasi runtime ART (cmd package compile) hanya bisa dijalankan melalui akses shell UID 2000.",
        category = "Permainan"
    ),
    CONSOLE_ISOLATION(
        title = "Yonbox Console · Isolasi Penuh",
        shortSummary = "Kunci tombol Home & Recents, bekukan app latar, blokir notifikasi 4-lapis, fokus jaringan & Sidekick Floating Window.",
        whyAdbNeeded = "Membekukan aplikasi lain (pm suspend), mengunci panel notifikasi/Home, dan jendela freeform membutuhkan akses shell UID 2000. Tanpa ADB, Console Lite tetap bisa dipakai.",
        category = "Console"
    ),
    ULTRA_BATTERY(
        title = "Hemat Baterai Ultra",
        shortSummary = "Bekukan aplikasi pilihan dengan Buka 5 Menit otomatis, Aggressive Doze & matikan scan sensor.",
        whyAdbNeeded = "Membekukan aplikasi (pm suspend) dan memaksa Aggressive Doze membutuhkan akses shell UID 2000.",
        category = "Sistem"
    ),
    SYSTEM_REFRESH_PERF(
        title = "Kunci Refresh Rate & Mode Performa",
        shortSummary = "Kunci Hz layar global (60/90/120Hz) serta aktifkan Mode Adem atau Booster.",
        whyAdbNeeded = "Mengunci batas refresh rate sistem dan mengatur mode thermal/fixed-performance Android membutuhkan akses shell UID 2000.",
        category = "Sistem"
    ),
    FAST_ANIMATIONS(
        title = "Animasi Sistem 0.5×",
        shortSummary = "Percepat seluruh skala animasi jendela & transisi UI Android.",
        whyAdbNeeded = "Mengubah skala animasi global (window/transition/animator_duration_scale) membutuhkan akses shell UID 2000.",
        category = "Sistem"
    ),
    CLEAN_BACKGROUND_RAM(
        title = "Bersihkan RAM & Cache Sistem",
        shortSummary = "Tutup proses aplikasi latar (sesuai whitelist) dan bersihkan cache sistem.",
        whyAdbNeeded = "Menghentikan aplikasi latar lintas paket (am force-stop / kill-all) dan memangkas cache sistem membutuhkan akses shell UID 2000.",
        category = "Sistem"
    )
}

data class StandardFeatureInfo(
    val title: String,
    val summary: String
)

object FeatureAccess {

    fun isPremiumUnlocked(backend: ActiveBackend): Boolean = backend != ActiveBackend.NONE

    val standardFeatures: List<StandardFeatureInfo> = listOf(
        StandardFeatureInfo(
            title = "Overlay Monitor FPS & Suhu",
            summary = "HUD melayang ringan di pojok layar untuk pantau FPS/Hz, suhu baterai, daya (W), dan RAM saat main game."
        ),
        StandardFeatureInfo(
            title = "Yonbox Console Lite",
            summary = "Rak game layar penuh landscape, backdrop adaptif, telemetri live & peluncur game cepat."
        ),
        StandardFeatureInfo(
            title = "Kontrol Layar & Audio Game",
            summary = "Focus DND, kunci & preset kecerahan, timeout layar (hingga 30m), volume media, dan senyapkan dering/getar."
        ),
        StandardFeatureInfo(
            title = "Telemetri & Info Hardware Live",
            summary = "Pantau suhu baterai, arus/daya (mA & W), RAM tersedia, Hz layar, ping/jitter & thermal headroom."
        ),
        StandardFeatureInfo(
            title = "Shortcut Sistem & Info App",
            summary = "Akses cepat 1-ketuk ke pengaturan Refresh Rate, Opsi Pengembang, dan Info App/Cache tiap game."
        )
    )

    val premiumFeatures: List<PremiumFeature> = PremiumFeature.entries
}
