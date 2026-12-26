package com.alara.app.navigation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alara.app.R
import com.alara.core.ui.components.AppOutlinedTextField
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.theme.AppIcons

private data class HelpGuideItem(
    val title: String,
    val description: String,
    @DrawableRes val imageRes: Int? = null,
)

private data class HelpTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val items: List<HelpGuideItem>,
    val tip: String? = null,
)

private val HELP_TOPICS = listOf(
    HelpTopic(
        id = "cloud_sync",
        title = "Cloud Sync & Car Sharing",
        subtitle = "Google Drive, OneDrive, WebDAV & shared cars",
        keywords = "cloud sync google drive onedrive webdav share family password encrypt backup view only read only selective garage linked",
        items = listOf(
            HelpGuideItem(
                title = "Connect your cloud & receive shared cars",
                description = "In Settings → Cloud sync, connect Google Drive, OneDrive, or WebDAV to back up Alara/alara-sync.json. Tap + Add under Shared cars from others to link cars from family or friends across any cloud.",
                imageRes = R.drawable.help_cloud_sync,
            ),
            HelpGuideItem(
                title = "Share your own cars from Garage",
                description = "Tap the Share icon on any car you manually added in Garage. Choose View only (no API keys, remote controls hidden) or Full control (keys encrypted with a passphrase). Shared-with-me cars can't be re-shared.",
                imageRes = R.drawable.help_garage_share,
            ),
        ),
        tip = "Optional: tap Password-protect file in Cloud sync to encrypt the whole sync file with AES-256-GCM.",
    ),
    HelpTopic(
        id = "charge_limit",
        title = "Charge Limit & Off-Peak",
        subtitle = "Named presets, AC current & off-peak schedule",
        keywords = "charge limit virtual off-peak schedule timer preset daily trip storage home ac current",
        items = listOf(
            HelpGuideItem(
                title = "Presets & Off-peak charging",
                description = "Pick a preset (Daily 80%, Storage 60%, or Off) and switch Charge schedule to Off-peak only. Newer EVs/PHEVs use the car's native API; older EVs (e.g. CitigoE iV) are managed automatically in the background.",
                imageRes = R.drawable.help_charge_limit,
            ),
        ),
        tip = "Turn on 'Home / Saved places only' in the schedule editor so public chargers away from home are never paused.",
    ),
    HelpTopic(
        id = "dual_tariff",
        title = "EV / ICE Impact & Dual-Tariff",
        subtitle = "Peak/off-peak rates, CO₂ saved & fuel payback",
        keywords = "dual tariff off-peak electricity price cost co2 emissions impact payback petrol diesel eco score",
        items = listOf(
            HelpGuideItem(
                title = "CO₂ savings, payback & dual-tariff rates",
                description = "Open Metrics to see CO₂ saved, tailpipe pollutants avoided, and cost vs petrol/diesel. Tap Default price to enable Dual-tariff with peak/off-peak hours and all-day weekends.",
                imageRes = R.drawable.help_ev_impact,
            ),
        ),
    ),
    HelpTopic(
        id = "widgets_actions",
        title = "Quick Actions & Widgets",
        subtitle = "Reorder buttons and 4×2 / 2×2 home widgets",
        keywords = "widget compact 4x2 2x2 quick actions reorder long press climate aux heat ventilate",
        items = listOf(
            HelpGuideItem(
                title = "Custom Quick Actions & API quota",
                description = "Long-press any Quick Action button on the Car screen to reorder them. Add 4×2 or 2×2 Alara widgets from your home screen — tap › on any widget to cycle cars independently.",
                imageRes = R.drawable.help_quick_actions,
            ),
        ),
    ),
    HelpTopic(
        id = "battery_bg",
        title = "Background Sync & Alerts",
        subtitle = "Smart alerts, adaptive polling & battery settings",
        keywords = "battery unrestricted background sync polling notifications samsung deep sleep workmanager unlocked",
        items = listOf(
            HelpGuideItem(
                title = "Smart alerts & background timing",
                description = "Enable Unlocked car reminder or Battery & charging alerts in Settings. Set Alara to Unrestricted in Android Battery settings so alerts and cloud sync aren't delayed while the screen is off.",
                imageRes = R.drawable.help_smart_alerts,
            ),
        ),
    ),
    HelpTopic(
        id = "live_refresh",
        title = "Live Refresh & API Quota",
        subtitle = "2-minute cloud cache vs double pull-to-refresh",
        keywords = "refresh quota cache pull double api limit rate",
        items = listOf(
            HelpGuideItem(
                title = "1× pull uses fresh cloud data (< 2 min)",
                description = "To save your hourly Škoda API quota, pulling down once reuses fresh data if another family phone refreshed the car in the last 2 minutes.",
            ),
            HelpGuideItem(
                title = "2× pull forces a live Škoda API call",
                description = "Pull down twice within 10 seconds to bypass the cloud cache. Remote commands (Climate, Start/Stop charge) always trigger a live refresh automatically.",
            ),
        ),
    ),
)

@Composable
fun HelpScreenDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        HelpScreen(onBack = onDismiss)
    }
}

@Composable
private fun HelpScreen(onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var zoomedImageRes by remember { mutableStateOf<Int?>(null) }

    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) HELP_TOPICS
        else HELP_TOPICS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q) ||
                it.items.any { item ->
                    item.title.lowercase().contains(q) || item.description.lowercase().contains(q)
                }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        AppIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = scheme.onSurface,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Help & guides",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Visual setup tips & smart features",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            AppOutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search guides…") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { topic ->
                    val expanded = expandedId == topic.id || query.isNotBlank()
                    HelpTopicCard(
                        topic = topic,
                        expanded = expanded,
                        onToggle = {
                            expandedId = if (expandedId == topic.id) null else topic.id
                        },
                        onImageClick = { zoomedImageRes = it },
                        onOpenBatterySettings = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    zoomedImageRes?.let { resId ->
        Dialog(
            onDismissRequest = { zoomedImageRes = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .clickable { zoomedImageRes = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(resId),
                    contentDescription = "Guide screenshot",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp)),
                )
            }
        }
    }
}

@Composable
private fun HelpTopicCard(
    topic: HelpTopic,
    expanded: Boolean,
    onToggle: () -> Unit,
    onImageClick: (Int) -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val icon = when (topic.id) {
                            "cloud_sync" -> AppIcons.CloudSync
                            "battery_bg" -> AppIcons.Notifications
                            "charge_limit" -> AppIcons.EvStation
                            "dual_tariff" -> AppIcons.Speed
                            "widgets_actions" -> AppIcons.Garage
                            else -> AppIcons.Info
                        }
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        topic.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        topic.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Hairline()

                    if (topic.id == "battery_bg") {
                        PollingCadenceStrip()
                    }

                    topic.items.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.imageRes != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = scheme.surface,
                                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onImageClick(item.imageRes) },
                                ) {
                                    Image(
                                        painter = painterResource(item.imageRes),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp)),
                                    )
                                }
                            }
                            Text(
                                item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (topic.tip != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Tip: ${topic.tip}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (topic.id == "battery_bg") {
                        OutlinedButton(
                            onClick = onOpenBatterySettings,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open Android battery settings")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PollingCadenceStrip() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniStat("15 min", "Normal", Modifier.weight(1f))
            Text("→", color = scheme.primary)
            MiniStat("5 min", "Charging", Modifier.weight(1f))
            Text("→", color = scheme.primary)
            MiniStat("2 min", "Near limit", Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
