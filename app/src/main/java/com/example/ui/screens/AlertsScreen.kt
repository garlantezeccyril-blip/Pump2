package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AlertRuleEntity
import com.example.data.local.DetectionHistoryEntity
import com.example.domain.model.SignalPhase
import com.example.ui.components.formatPct
import com.example.ui.components.formatPriceUsd
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.CyanData
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldImpulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAi
import com.example.util.AlertNotifier
import java.util.Locale

@Composable
fun AlertsScreen(
    rules: List<AlertRuleEntity>,
    history: List<DetectionHistoryEntity>,
    onAddRule: (name: String, assetFilter: String, minScore: Double, targetPhase: String, minRvol: Double, onlyPreCoinbase: Boolean) -> Unit,
    onToggleRule: (Int, Boolean) -> Unit,
    onDeleteRule: (Int) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var notifGranted by remember { mutableStateOf(AlertNotifier.hasNotificationPermission(context)) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    var ruleName by remember { mutableStateOf("") }
    var assetFilter by remember { mutableStateOf("") }
    var minScore by remember { mutableFloatStateOf(68f) }
    var minRvol by remember { mutableFloatStateOf(1.2f) }
    var selectedPhase by remember { mutableStateOf("ALL") }
    var onlyPreCoinbase by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = "Alertes personnalisables",
                    tint = EmeraldImpulse,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Alertes & Historique",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Règles locales persistées et journal des détections",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                OutlinedButton(
                    onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.testTag("enable_notifications_button"),
                    border = BorderStroke(1.dp, EmeraldImpulse.copy(alpha = 0.6f))
                ) {
                    Text("Activer Notifs", style = MaterialTheme.typography.labelSmall, color = EmeraldImpulse)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Create Alert Rule Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface, RoundedCornerShape(14.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Nouvelle alerte personnalisée", style = MaterialTheme.typography.titleSmall, color = TextPrimary)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ruleName,
                            onValueChange = { ruleName = it },
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("alert_name_input"),
                            label = { Text("Nom de la règle", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldImpulse,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                        OutlinedTextField(
                            value = assetFilter,
                            onValueChange = { assetFilter = it },
                            modifier = Modifier
                                .weight(0.8f)
                                .testTag("alert_asset_input"),
                            label = { Text("Ticker (opt.)", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldImpulse,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Score minimum", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${minScore.toInt()}/100", style = MaterialTheme.typography.labelMedium, color = EmeraldImpulse)
                    }
                    Slider(
                        value = minScore,
                        onValueChange = { minScore = it },
                        valueRange = 40f..90f,
                        colors = SliderDefaults.colors(thumbColor = EmeraldImpulse, activeTrackColor = EmeraldImpulse)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("RVOL minimum", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(String.format(Locale.US, "%.1fx", minRvol), style = MaterialTheme.typography.labelMedium, color = CyanData)
                    }
                    Slider(
                        value = minRvol,
                        onValueChange = { minRvol = it },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(thumbColor = CyanData, activeTrackColor = CyanData)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val phases = listOf("ALL" to "Toutes phases") + SignalPhase.entries.map { it.name to it.shortLabel }
                        phases.forEach { (key, label) ->
                            val sel = selectedPhase == key
                            FilterChip(
                                selected = sel,
                                onClick = { selectedPhase = key },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianSurfaceElevated,
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldImpulse
                                )
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = onlyPreCoinbase,
                            onCheckedChange = { onlyPreCoinbase = it },
                            colors = CheckboxDefaults.colors(checkedColor = VioletAi)
                        )
                        Text(
                            text = "Uniquement les actifs absents de Coinbase",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Button(
                        onClick = {
                            onAddRule(
                                ruleName,
                                assetFilter,
                                minScore.toDouble(),
                                selectedPhase,
                                minRvol.toDouble(),
                                onlyPreCoinbase
                            )
                            ruleName = ""
                            assetFilter = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_alert_rule_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldImpulse, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Ajouter une alerte")
                        Text("Créer l'alerte", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }

            // Active Rules List
            item {
                Text(
                    text = "Règles configurées (${rules.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }

            items(rules, key = { it.id }) { rule ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface, RoundedCornerShape(12.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(rule.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = "Score ≥ ${rule.minScore.toInt()} • RVOL ≥ ${String.format(Locale.US, "%.1fx", rule.minRvol)} • Phase : ${rule.targetPhase}${if (rule.onlyPreCoinbase) " • Hors Coinbase" else ""}${if (rule.baseAssetFilter.isNotBlank()) " • ${rule.baseAssetFilter}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = rule.isActive,
                            onCheckedChange = { onToggleRule(rule.id, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = EmeraldImpulse)
                        )
                        IconButton(
                            onClick = { onDeleteRule(rule.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Supprimer la règle",
                                tint = RoseDanger
                            )
                        }
                    }
                }
            }

            // Detection History Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Historique des détections",
                            tint = CyanData,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Historique des détections (${history.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    if (history.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) {
                            Text("Effacer", style = MaterialTheme.typography.labelMedium, color = RoseDanger)
                        }
                    }
                }
            }

            if (history.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Aucune détection enregistrée pour l'instant. Les signaux correspondant à vos règles actives s'afficheront ici automatiquement lors des scans.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(history, key = { it.id }) { det ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianSurface, RoundedCornerShape(12.dp))
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${det.baseAsset} • ${det.phase} (${det.scoreTotal.toInt()}/100)",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldImpulse
                            )
                            Text(
                                text = formatTimestampShort(det.detectedAtMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Text(
                            text = "${formatPriceUsd(det.priceUsd)} (${formatPct(det.change24hPct)}) • Règle : ${det.matchedRuleName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = det.reasonsSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Risque : ${det.falseRisksSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
