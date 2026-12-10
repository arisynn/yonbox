package id.yonbox.app.domain

import id.yonbox.app.shell.ActiveBackend

/**
 * Separates Yonbox capabilities into two clear tiers — ZERO monetization:
 * - [STANDARD]: Works immediately out-of-the-box without ADB or Shizuku.
 * - [PREMIUM]: Free advanced system-level controls unlocked automatically once Wireless ADB or Shizuku is connected.
 */
enum class AccessTier(val label: String) {
    STANDARD("Standar"),
    PREMIUM("Premium")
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
        whyAdbNeeded = "Mengubah skala render per-aplikasi (am compat) dan batas FPS GameManager (cmd game) hanya diizinkan oleh Android melalui akses shell ADB atau Shizuku.",
        category = "Permainan"
    ),
    ART_OPTIMIZER(
        title = "ART Anti-Stutter",
        shortSummary = "Kompilasi profil speed-profile ART agar transisi & frame game lebih mulus.",
        whyAdbNeeded = "Perintah kompilasi runtime ART (cmd package compile) merupakan API sistem Android yang membutuhkan izin shell ADB atau Shizuku.",
        category = "Permainan"
    ),
    CONSOLE_ISOLATION(
        title = "Yonbox Console · Isolasi Penuh",
        shortSummary = "Kunci tombol Home & Recents, bekukan app latar, blokir notifikasi 4-lapis, fokus jaringan & Sidekick Floating Window.",
        whyAdbNeeded = "Membekukan aplikasi lain (pm suspend), mengunci panel notifikasi/Home, dan membuka jendela melayang freeform memerlukan izin ADB atau Shizuku. Tanpa ADB, kamu tetap bisa memakai Yonbox Console Lite.",
        category = "Console"
    ),
    ULTRA_BATTERY(
        title = "Hemat Baterai Ultra",
        shortSummary = "Bekukan aplikasi pilihan dengan fitur Buka 5 Menit otomatis, Aggressive Doze & matikan scan sensor.",
        whyAdbNeeded = "Membekukan aplikasi (pm suspend), memaksa Aggressive Doze, dan mencadangkan/mengubah pengaturan radio sistem membutuhkan akses ADB atau Shizuku.",
        category = "Sistem"
    ),
    SYSTEM_REFRESH_PERF(
        title = "Kunci Refresh Rate & Mode Performa",
        shortSummary = "Kunci Hz layar global (60/90/120Hz) serta aktifkan Mode Adem atau Booster Maks.",
        whyAdbNeeded = "Mengunci batas refresh rate sistem dan mengatur mode thermal/fixed-performance Android memerlukan izin shell ADB atau Shizuku.",
        category = "Sistem"
    ),
    FAST_ANIMATIONS(
        title = "Animasi Sistem 0.5×",
        shortSummary = "Percepat seluruh skala animasi jendela & transisi UI Android.",
        whyAdbNeeded = "Mengubah skala animasi global (window/transition/animator_duration_scale) membutuhkan akses pengaturan global melalui ADB atau Shizuku.",
        category = "Sistem"
    ),
    CLEAN_BACKGROUND_RAM(
        title = "Bersihkan RAM & Cache Sistem",
        shortSummary = "Tutup proses aplikasi latar (sesuai whitelist) dan bersihkan cache sistem.",
        whyAdbNeeded = "Menghentikan aplikasi latar lintas paket (am force-stop / kill-all) dan memangkas cache sistem memerlukan izin shell ADB atau Shizuku.",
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
            title = "Yonbox Console Lite",
            summary = "Rak game layar penuh landscape, backdrop adaptif, telemetri live & buka game cepat."
        ),
        StandardFeatureInfo(
            title = "Pustaka & Peluncur Game",
            summary = "Deteksi game otomatis, kelola daftar aplikasi, pencarian & buka game langsung."
        ),
        StandardFeatureInfo(
            title = "Focus DND & Kunci Kecerahan",
            summary = "Redam notifikasi & matikan auto-brightness langsung memakai izin resmi Android."
        ),
        StandardFeatureInfo(
            title = "Telemetri & Diagnostik Live",
            summary = "Pantau suhu baterai, refresh rate layar, ping/jitter jaringan & thermal headroom."
        )
    )

    val premiumFeatures: List<PremiumFeature> = PremiumFeature.entries
}
