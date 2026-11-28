package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BacktestRecordEntity
import com.example.domain.model.BacktestConfig
import com.example.domain.model.BacktestSplitSummary
import com.example.domain.model.BacktestTrade
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.Timeframe
import com.example.ui.BacktestUiState
import com.example.ui.components.EquityCurveChart
import com.example.ui.components.PhaseBadge
import com.example.ui.components.formatPct
import com.example.ui.components.formatPriceUsd
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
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
import java.util.Locale

@Composable
fun BacktestScreen(
    config: BacktestConfig,
    backtestState: BacktestUiState,
    availableAssets: List<CryptoScanResult>,
    backtestHistory: List<BacktestRecordEntity>,
    onUpdateConfig: ((BacktestConfig) -> BacktestConfig) -> Unit,
    onRunBacktest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val assetOptions = (listOf("BTC", "ETH", "SOL") + availableAssets.map { it.baseAsset }).distinct().take(12)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Science,
                contentDescription = "Backtest hors échantillon",
                tint = EmeraldImpulse,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = "Backtest Réaliste & Hors Échantillon",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Entrée bougie suivante • Frais + Spread + Slippage • Zéro fuite de données",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Asset chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Actif testé (données réelles)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        assetOptions.forEach { sym ->
                            val selected = config.baseAsset.equals(sym, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateConfig { it.copy(baseAsset = sym) } },
                                modifier = Modifier.testTag("bt_asset_$sym"),
                                label = { Text(sym, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianSurface,
                                    labelColor = TextSecondary,
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldImpulse
                                )
                            )
                        }
                    }
                }
            }

            // Parameters card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface, RoundedCornerShape(14.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Paramètres d'exécution réalistes", style = MaterialTheme.typography.titleSmall, color = TextPrimary)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Timeframe.entries.forEach { tf ->
                            val sel = config.timeframe == tf
                            FilterChip(
                                selected = sel,
                                onClick = { onUpdateConfig { it.copy(timeframe = tf) } },
                                modifier = Modifier.testTag("bt_tf_${tf.label}"),
                                label = { Text(tf.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianSurfaceElevated,
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldImpulse
                                )
                            )
                        }
                    }

                    ParamSlider(
                        label = "Frais par ordre",
                        valueText = String.format(Locale.US, "%.2f%%", config.feePerSidePct),
                        value = config.feePerSidePct.toFloat(),
                        range = 0.0f..0.35f,
                        onValueChange = { v -> onUpdateConfig { it.copy(feePerSidePct = v.toDouble()) } }
                    )
                    ParamSlider(
                        label = "Spread estimé",
                        valueText = String.format(Locale.US, "%.2f%%", config.spreadPct),
                        value = config.spreadPct.toFloat(),
                        range = 0.0f..0.40f,
                        onValueChange = { v -> onUpdateConfig { it.copy(spreadPct = v.toDouble()) } }
                    )
                    ParamSlider(
                        label = "Slippage par ordre",
                        valueText = String.format(Locale.US, "%.2f%%", config.slippagePct),
                        value = config.slippagePct.toFloat(),
                        range = 0.0f..0.40f,
                        onValueChange = { v -> onUpdateConfig { it.copy(slippagePct = v.toDouble()) } }
                    )
                    ParamSlider(
                        label = "Score minimum signal",
                        valueText = "${config.minScoreThreshold.toInt()}/100",
                        value = config.minScoreThreshold.toFloat(),
                        range = 45f..85f,
                        onValueChange = { v -> onUpdateConfig { it.copy(minScoreThreshold = v.toDouble()) } }
                    )

                    Button(
                        onClick = onRunBacktest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_backtest_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldImpulse, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = "Lancer le backtest")
                        Text("Lancer le Backtest Historique", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }

            // Results area
            when (backtestState) {
                is BacktestUiState.Idle -> {
                    item {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Text(
                                text = "Sélectionnez un actif et cliquez sur Lancer le Backtest pour évaluer les signaux sur bougies réelles (3h, 6h, 24h) avec validation hors échantillon.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is BacktestUiState.Running -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = EmeraldImpulse)
                                Text(
                                    text = "Téléchargement de l'historique OHLCV et simulation sans fuite...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                is BacktestUiState.Error -> {
                    item {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoseDanger.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = backtestState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = RoseDanger,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                is BacktestUiState.Ready -> {
                    val res = backtestState.result
                    item {
                        Text(
                            text = "Source : ${res.sourceExchange?.displayName ?: "N/A"} • ${res.totalCandles} bougies ${res.config.timeframe.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanData
                        )
                    }

                    res.missingDataMessage?.let { msg ->
                        item {
                            Surface(
                                color = AmberContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item {
                        EquityCurveChart(curve = res.equityCurve)
                    }

                    item {
                        SplitSummaryCard(summary = res.outOfSample, highlightAccent = VioletAi)
                    }

                    item {
                        SplitSummaryCard(summary = res.inSample, highlightAccent = CyanData)
                    }

                    if (res.trades.isNotEmpty()) {
                        item {
                            Text(
                                text = "Journal des entrées simulées (${res.trades.size} trades)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        items(res.trades.reversed().take(25)) { trade ->
                            TradeLogRow(trade = trade)
                        }
                    }
                }
            }

            if (backtestHistory.isNotEmpty()) {
                item {
                    Text(
                        text = "Historique des backtests sauvegardés",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                }
                items(backtestHistory.take(8)) { rec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianSurface, RoundedCornerShape(10.dp))
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${rec.baseAsset} (${rec.timeframeLabel})", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text("${rec.tradeCount} trades • ${formatTimestampShort(rec.executedAtMs)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "OOS ${formatPct(rec.oosNetReturnPct)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (rec.oosNetReturnPct >= 0) EmeraldImpulse else RoseDanger
                            )
                            Text(
                                text = String.format(Locale.US, "WR %.0f%% • DD %.1f%%", rec.oosWinRatePct, rec.oosMaxDrawdownPct),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ParamSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = EmeraldImpulse)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = EmeraldImpulse,
                activeTrackColor = EmeraldImpulse,
                inactiveTrackColor = ObsidianSurfaceElevated
            )
        )
    }
}

@Composable
private fun SplitSummaryCard(
    summary: BacktestSplitSummary,
    highlightAccent: androidx.compose.ui.graphics.Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(14.dp))
            .border(1.dp, highlightAccent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(summary.label, style = MaterialTheme.typography.titleSmall, color = highlightAccent)
            Text("${summary.tradeCount} trades • ${summary.candleCount} bougies", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("Rendement net", formatPct(summary.netReturnPct), Modifier.weight(1f), if (summary.netReturnPct >= 0) EmeraldImpulse else RoseDanger)
            StatBox("Réussite", String.format(Locale.US, "%.1f%%", summary.winRatePct), Modifier.weight(1f), CyanData)
            StatBox("Drawdown max", String.format(Locale.US, "%.2f%%", summary.maxDrawdownPct), Modifier.weight(1f), RoseDanger)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("Moy. 3h", formatPct(summary.avg3hPct), Modifier.weight(1f), if (summary.avg3hPct >= 0) EmeraldImpulse else RoseDanger)
            StatBox("Moy. 6h", formatPct(summary.avg6hPct), Modifier.weight(1f), if (summary.avg6hPct >= 0) EmeraldImpulse else RoseDanger)
            StatBox("Moy. 24h", formatPct(summary.avg24hPct), Modifier.weight(1f), if (summary.avg24hPct >= 0) EmeraldImpulse else RoseDanger)
        }
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color
) {
    Column(
        modifier = modifier
            .background(ObsidianSurfaceElevated, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun TradeLogRow(trade: BacktestTrade) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(10.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseBadge(phase = trade.phaseAtSignal)
                Text(
                    text = if (trade.isOutOfSample) "OOS" else "IS",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (trade.isOutOfSample) VioletAi else CyanData
                )
                Text(
                    text = "Score ${trade.scoreAtSignal.toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Text(
                text = formatPct(trade.netReturn24hPct ?: 0.0),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if ((trade.netReturn24hPct ?: 0.0) >= 0.0) EmeraldImpulse else RoseDanger
            )
        }
        Text(
            text = "Entrée (bougie suiv.) ${formatTimestampShort(trade.entryTimestampMs)} @ ${formatPriceUsd(trade.entryPrice)}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Text(
            text = "3h : ${trade.netReturn3hPct?.let { formatPct(it) } ?: "N/A"} • 6h : ${trade.netReturn6hPct?.let { formatPct(it) } ?: "N/A"} • 24h : ${trade.netReturn24hPct?.let { formatPct(it) } ?: "N/A"}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}
