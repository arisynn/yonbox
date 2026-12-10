package id.yonbox.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.yonbox.app.domain.FeatureAccess
import id.yonbox.app.domain.PremiumFeature
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.ui.theme.YonboxColors

@Composable
fun PremiumBadge(
    unlocked: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (unlocked && compact) return
    val bg = if (unlocked) {
        YonboxColors.Emerald.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (unlocked) {
        YonboxColors.Emerald
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = if (compact) 6.dp else 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = if (unlocked) YonboxIcons.Check else YonboxIcons.Lock,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(if (compact) 10.dp else 11.dp)
        )
        Text(
            text = if (unlocked) "ADB Aktif" else "Butuh ADB",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun StandardBadge(
    text: String = "Tanpa ADB",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun PremiumUnlockSheetContent(
    highlightedFeature: PremiumFeature?,
    activeBackend: ActiveBackend,
    onConnectAdb: () -> Unit,
    onDismiss: () -> Unit
) {
    val unlocked = FeatureAccess.isPremiumUnlocked(activeBackend)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (unlocked) YonboxColors.Emerald.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (unlocked) YonboxIcons.Check else YonboxIcons.Connection,
                    contentDescription = null,
                    tint = if (unlocked) YonboxColors.Emerald else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (unlocked) "Akses Sistem Aktif" else "Memerlukan Akses ADB",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (unlocked) {
                        "Terhubung via ${activeBackend.label} (UID 2000)"
                    } else {
                        "Fitur lokal langsung jalan; kontrol sistem butuh Koneksi Langsung atau Shizuku."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unlocked) YonboxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Focused explanation when triggered by tapping a specific ADB-required feature
        if (highlightedFeature != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (unlocked) YonboxIcons.Unlock else YonboxIcons.Lock,
                            contentDescription = null,
                            tint = if (unlocked) YonboxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = highlightedFeature.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = highlightedFeature.whyAdbNeeded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Local (No-ADB) Section
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Fitur Lokal",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    StandardBadge("Tanpa ADB")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FeatureAccess.standardFeatures.forEach { item ->
                    FeatureRowItem(
                        title = item.title,
                        subtitle = item.summary,
                        isUnlocked = true
                    )
                }
            }
        }

        // System / ADB (UID 2000) Section
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Kontrol Sistem (UID 2000)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    PremiumBadge(unlocked = unlocked)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FeatureAccess.premiumFeatures.forEach { feat ->
                    FeatureRowItem(
                        title = feat.title,
                        subtitle = feat.shortSummary,
                        isUnlocked = unlocked,
                        accentWhenLocked = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Action CTA
        if (!unlocked) {
            Button(
                onClick = onConnectAdb,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Icon(YonboxIcons.Connection, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Buka Tab Koneksi")
            }
        } else {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(YonboxIcons.Check, contentDescription = null, modifier = Modifier.size(17.dp), tint = YonboxColors.Emerald)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tutup")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun FeatureRowItem(
    title: String,
    subtitle: String,
    isUnlocked: Boolean,
    accentWhenLocked: Color = YonboxColors.Amber
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(
            imageVector = if (isUnlocked) YonboxIcons.Check else YonboxIcons.Lock,
            contentDescription = null,
            tint = if (isUnlocked) YonboxColors.Emerald else accentWhenLocked,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
