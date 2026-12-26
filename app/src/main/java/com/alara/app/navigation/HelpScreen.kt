package com.alara.app.navigation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alara.core.ui.components.AppOutlinedTextField
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.theme.AppIcons

private data class HelpTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val steps: List<String>,
    val tip: String? = null,
)

private val HELP_TOPICS = listOf(
    HelpTopic(
        id = "cloud_sync",
        title = "Cloud Sync & Selective Car Sharing",
        subtitle = "Google Drive, OneDrive, WebDAV, View-only & multi-cloud",
        keywords = "cloud sync google drive onedrive webdav share family password encrypt backup view only read only selective garage linked",
        steps = listOf(
            "Connect Google Drive, OneDrive, or WebDAV in Settings → Cloud sync. Alara stores your own garage in a visible Alara/alara-sync.json file.",
            "Share specific cars (owner): Tap the Share icon on any car you manually added in Garage (or Settings → Cloud sync → Share selected cars). Choose View only (no API keys, owner-enforced) or Full control (API keys encrypted with a passphrase). Alara publishes a dedicated Alara/alara-share-<name>.json file and keeps it updated automatically.",
            "Receive shared cars from anyone (multi-cloud): Open Settings → Cloud sync → Shared cars from others → + Add. You can link multiple files from different people across OneDrive (auto-discovered from Shared with me), Google Drive (paste share link), or WebDAV — completely separate from your own cloud backup.",
            "Shared cars are clearly marked in Garage as 'Shared car · View only' or 'Shared car · Full control' and cannot be re-shared. On View-only cars, all remote controls are hidden.",
            "Optional security: Tap 'Password-protect file' to encrypt your entire sync file with AES-256-GCM.",
        ),
        tip = "Computed stats (CO₂, trips, efficiency) are rebuilt automatically from raw history, keeping sync files tiny (~150–400 KB/year).",
    ),
    HelpTopic(
        id = "battery_bg",
        title = "Background Sync & Battery",
        subtitle = "15 / 5 / 2-minute polling & Unrestricted battery",
        keywords = "battery unrestricted background sync polling notifications samsung deep sleep workmanager",
        steps = listOf(
            "Alara refreshes your cars every 15 minutes in the background and automatically pushes updates to your connected cloud.",
            "While a car is actively charging or left unlocked while parked, polling automatically speeds up to every 5 minutes (and every 2 minutes within 5% of a Virtual Charge Limit).",
            "On Samsung and some Android phones, battery optimization can delay background alerts and cloud sync while the screen is off. Set Alara to Unrestricted in Android Battery settings for reliable timing.",
        ),
    ),
    HelpTopic(
        id = "charge_limit",
        title = "Charge Limit & Off-Peak Charging",
        subtitle = "Named presets, car timers & Alara-managed schedules",
        keywords = "charge limit virtual off-peak schedule timer preset daily trip storage home",
        steps = listOf(
            "Create named presets (e.g. Daily 80%, Trip 100%, Storage 60%) inside the Charging card. Tap 'Off' to charge without a cap.",
            "On newer EVs/PHEVs, presets and Off-peak mode use the car's native API directly. On older EVs (e.g. CitigoE iV), Alara manages them automatically in the background using Start/Stop charging.",
            "Enable 'Home / Saved places only' in the Off-peak window editor so public chargers away from your saved places are never paused.",
        ),
    ),
    HelpTopic(
        id = "dual_tariff",
        title = "Dual-Tariff Pricing & EV / ICE Impact",
        subtitle = "Peak/off-peak rates, CO₂ & fuel payback",
        keywords = "dual tariff off-peak electricity price cost co2 emissions impact payback petrol diesel",
        steps = listOf(
            "Open Metrics on an EV/PHEV → tap Default price → enable Dual-tariff to set your peak rate, off-peak rate, off-peak hours, and all-day weekends.",
            "Charging sessions are automatically priced using the matching tariff, tagged 'Off-peak', and your total savings are tracked.",
            "EV Impact compares your electric driving against an equivalent petrol/diesel car; ICE cars show tailpipe CO₂, NOx, PM2.5, and what an EV would cost for the same driving.",
        ),
    ),
    HelpTopic(
        id = "widgets_actions",
        title = "Widgets & Quick Actions",
        subtitle = "4×2 & 2×2 home widgets and custom button order",
        keywords = "widget compact 4x2 2x2 quick actions reorder long press climate aux heat ventilate",
        steps = listOf(
            "Add either the 4×2 'Alara' widget (with quick actions for Climate, Aux heat, Ventilate, Start/Stop charge) or the 2×2 'Alara Compact' widget from your home screen picker.",
            "Each widget remembers its own car — tap the › arrow on a widget to cycle cars independently, and set your default widget climate temperature in Settings.",
            "Long-press any Quick Action button on the Car screen to open the reorder popup and customize your preferred button order.",
        ),
    ),
    HelpTopic(
        id = "live_refresh",
        title = "Live Refresh & API Quota",
        subtitle = "2-minute cloud cache vs double pull-to-refresh",
        keywords = "refresh quota cache pull double api limit rate",
        steps = listOf(
            "To protect your Škoda API hourly quota, Alara checks your cloud sync file first — if another family phone refreshed the car within the last 2 minutes, Alara reuses that fresh data.",
            "Remote commands (Start/Stop charge, Climate, Aux heat) always force a live Škoda API refresh immediately afterward.",
            "Need a live reading right now? Pull down to refresh twice within 10 seconds to bypass the 2-minute cloud cache.",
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
    var expandedId by remember { mutableStateOf<String?>(HELP_TOPICS.first().id) }

    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) HELP_TOPICS
        else HELP_TOPICS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q) ||
                it.steps.any { s -> s.lowercase().contains(q) }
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
                        "Setup tips, sync & smart features",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            AppOutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search topics (e.g. OneDrive, battery, widget)") },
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
                        onOpenBatterySettings = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun HelpTopicCard(
    topic: HelpTopic,
    expanded: Boolean,
    onToggle: () -> Unit,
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
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Hairline()
                    HelpTopicVisual(topic.id)
                    topic.steps.forEachIndexed { idx, step ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier.size(22.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.primary,
                                    )
                                }
                            }
                            Text(
                                step,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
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

/** Crisp theme-matched mini-diagrams using generic demo data (zero personal VINs). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HelpTopicVisual(topicId: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        when (topicId) {
            "cloud_sync" -> Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                MiniBadge("Your phone", scheme.primaryContainer, scheme.onPrimaryContainer)
                Text("⇄", style = MaterialTheme.typography.titleMedium, color = scheme.primary)
                MiniBadge("Alara/alara-sync.json", scheme.surface, scheme.onSurface)
                Text("⇄", style = MaterialTheme.typography.titleMedium, color = scheme.primary)
                MiniBadge("Family", scheme.secondaryContainer, scheme.onSecondaryContainer)
            }

            "battery_bg" -> Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MiniStat("15 min", "Normal")
                Text("→", color = scheme.primary)
                MiniStat("5 min", "Charging")
                Text("→", color = scheme.primary)
                MiniStat("2 min", "Near limit")
            }

            "charge_limit" -> Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniBadge("Daily 80%", scheme.primary, scheme.onPrimary)
                    MiniBadge("Trip 100%", scheme.surface, scheme.onSurfaceVariant)
                    MiniBadge("Off", scheme.surface, scheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniBadge("Immediate", scheme.surface, scheme.onSurfaceVariant)
                    MiniBadge("Off-peak · 22:00–06:00", scheme.primaryContainer, scheme.onPrimaryContainer)
                }
            }

            "dual_tariff" -> Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("22:00–06:00 + Weekends", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                    Text("Off-peak ✓", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                ) {
                    Box(Modifier.weight(0.65f).fillMaxSize().background(scheme.primary))
                    Box(Modifier.weight(0.35f).fillMaxSize().background(scheme.outlineVariant))
                }
            }

            "widgets_actions" -> Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = scheme.surface,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Demo EV · 81%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("4×2 · Quick actions", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = scheme.surface,
                    modifier = Modifier.weight(0.8f),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("81%  ›", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("2×2 Compact", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
            }

            else -> Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MiniStat("1× pull", "Cloud < 2 min")
                Text("·", color = scheme.onSurfaceVariant)
                MiniStat("2× pull", "Force live API")
            }
        }
    }
}

@Composable
private fun MiniBadge(
    text: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
) {
    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MiniStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
