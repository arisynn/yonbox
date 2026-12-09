package id.yonbox.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.yonbox.app.BuildConfig
import id.yonbox.app.ui.UpdateUiState
import id.yonbox.app.ui.YonboxViewModel
import id.yonbox.app.ui.components.YonboxAnimatedLogo
import id.yonbox.app.ui.components.YonboxIcons
import id.yonbox.app.ui.components.YonboxWordmark
import id.yonbox.app.ui.theme.YonboxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutSheetContent(vm: YonboxViewModel) {
    val context = LocalContext.current
    val updateState by vm.updateState.collectAsState()
    val caps = vm.capabilities

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand Hero
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            YonboxAnimatedLogo(size = 72.dp, isActive = true, showContainerBg = true)
            Spacer(modifier = Modifier.height(12.dp))
            YonboxWordmark(height = 24.dp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalBadge(text = "v${BuildConfig.VERSION_NAME}", highlighted = true)
                if (BuildConfig.IS_BETA) {
                    MinimalBadge(text = "Beta")
                } else {
                    MinimalBadge(text = "Official", isSuccess = true)
                }
            }
        }

        // Pengembang & Dukungan Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pengembang & Dukungan", style = MaterialTheme.typography.labelLarge)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(YonboxIcons.User, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pengembang", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Karisyono", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { openUrl("https://www.instagram.com/kryn.yon") }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(YonboxIcons.Instagram, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Instagram", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("@kryn.yon", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                    }
                    Icon(YonboxIcons.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { openUrl("mailto:yonbox.assist@outlook.co.id?subject=Yonbox%20Support%20v${BuildConfig.VERSION_NAME}") }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(YonboxIcons.Mail, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kontak Bantuan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("yonbox.assist@outlook.co.id", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                    }
                    Icon(YonboxIcons.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Button(
                    onClick = { openUrl("https://saweria.co/Karisyono") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(YonboxIcons.Heart, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dukung di Saweria")
                }
            }
        }

        // Pembaruan Aplikasi
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(YonboxIcons.Update, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pembaruan Aplikasi", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = when (val s = updateState) {
                            UpdateUiState.Checking -> "Memeriksa GitHub Releases..."
                            is UpdateUiState.UpToDate -> s.note
                            is UpdateUiState.ForceUpdateRequired -> "Tersedia ${s.info.versionTag}"
                            UpdateUiState.Idle -> "Otomatis dari GitHub Releases"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { vm.checkForUpdates(force = true, silent = false) },
                    enabled = updateState !is UpdateUiState.Checking,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cek", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Keamanan & Anti-Ban (moved cleanly here from Home)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(YonboxIcons.NonRoot, contentDescription = null, modifier = Modifier.size(18.dp), tint = YonboxColors.Emerald)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keamanan & API Sistem", style = MaterialTheme.typography.labelLarge)
                }
                Text(
                    text = "Yonbox bekerja melalui API resmi sistem Android (GameManager, PlatformCompat Downscale, ART speed-profile, DisplayManager, dan Notification DND). Aplikasi tidak pernah memodifikasi file game, OBB, APK, maupun memori proses game. Meski non-invasif di sisi klien, kebijakan aplikasi eksternal tetap mengikuti aturan masing-masing penerbit game.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Info Perangkat (Tanda tangan SHA-256 hanya tampil di kanal Beta, disembunyikan otomatis di v official)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(YonboxIcons.PerApp, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (BuildConfig.IS_BETA) "Info Beta & Perangkat" else "Perangkat & Kompatibilitas",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (BuildConfig.IS_BETA) {
                    Text(
                        text = "SHA-256: ${vm.signingSha256.take(35)}...",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${caps.deviceLabel} · ${caps.hardwareTier.label} (${caps.totalRamGb.toInt()} GB RAM)\n${caps.oem.displayName} · Android ${caps.androidRelease} · ${caps.supportedRefreshRates.joinToString("/") { "${it}Hz" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MinimalBadge("Scale & FPS", isSuccess = caps.supportsPerAppDownscale)
                    MinimalBadge("Koneksi Langsung", isSuccess = caps.supportsWirelessPairing)
                    MinimalBadge("ART & Cleaner", isSuccess = true)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
