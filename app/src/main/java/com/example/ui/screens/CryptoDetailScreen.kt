package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.Timeframe
import com.example.ui.components.CandlestickIndicatorChart
import com.example.ui.components.PhaseBadge
import com.example.ui.components.ScoreGaugePill
import com.example.ui.components.WeightedScoreBars
import com.example.ui.components.formatPct
import com.example.ui.components.formatPriceUsd
import com.example.ui.components.formatVolumeUsd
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
import com.example.ui.theme.VioletContainer
import java.util.Locale

@Composable
fun CryptoDetailScreen(
    asset: CryptoScanResult,
    onBack: () -> Unit,
    onAnalyzeWithIsabelle: (CryptoScanResult) -> Unit,
    onRunBacktest: (CryptoScanResult) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTf by remember { mutableStateOf(Timeframe.H1) }
    val activeCandles = when (selectedTf) {
        Timeframe.M15 -> asset.candles15m
        Timeframe.H1 -> asset.candles1h
        Timeframe.H4 -> asset.candles4h
    }
    val activeMetrics = asset.timeframeMetrics[selectedTf]

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retour au scanner",
                        tint = TextPrimary
                    )
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = asset.displayPair,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                        PhaseBadge(phase = asset.phase)
                    }
                    Text(
                        text = "${formatPriceUsd(asset.priceUsd)} (${formatPct(asset.change24hPct)} 24h) • Source bougies : ${asset.candleSourceExchange?.displayName ?: "N/A"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            ScoreGaugePill(score = asset.scoreBreakdown.totalScore)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Action buttons (Isabelle AI & Backtest)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onAnalyzeWithIsabelle(asset) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_analyze_ai_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VioletContainer,
                            contentColor = VioletAi
                        ),
                        border = BorderStroke(1.dp, VioletAi.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Analyser avec Isabelle AI",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Isabelle AI", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = { onRunBacktest(asset) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_backtest_button"),
                        border = BorderStroke(1.dp, EmeraldImpulse.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldImpulse)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "Backtester l'actif",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Backtest OOS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Timeframe selector + Candlestick chart
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    Timeframe.entries.forEachIndexed { index, tf ->
                        SegmentedButton(
                            selected = selectedTf == tf,
                            onClick = { selectedTf = tf },
                            modifier = Modifier.testTag("tf_segment_${tf.label}"),
                            shape = SegmentedButtonDefaults.itemShape(index, Timeframe.entries.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = EmeraldContainer,
                                activeContentColor = EmeraldImpulse,
                                inactiveContainerColor = ObsidianSurface,
                                inactiveContentColor = TextSecondary
                            )
                        ) {
                            Text(tf.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            item {
                CandlestickIndicatorChart(candles = activeCandles)
            }

            // Indicator matrix for selected timeframe
            item {
                if (activeMetrics == null || activeMetrics.isMissing) {
                    Surface(
                        color = AmberContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = activeMetrics?.missingReason ?: "Indicateurs manquants sur ${selectedTf.label}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianSurface, RoundedCornerShape(14.dp))
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Indicateurs ${selectedTf.label} (${activeMetrics.candleCount} bougies)",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile("RSI (14)", String.format(Locale.US, "%.1f", activeMetrics.rsi14), Modifier.weight(1f))
                            MetricTile("ADX (14)", String.format(Locale.US, "%.1f", activeMetrics.adx14), Modifier.weight(1f))
                            MetricTile("RVOL", String.format(Locale.US, "%.2fx", activeMetrics.rvol), Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile("RS vs BTC", formatPct(activeMetrics.relativeStrengthVsBtcPct), Modifier.weight(1f))
                            MetricTile("OBV Pente", formatPct(activeMetrics.obvSlopePct), Modifier.weight(1f))
                            MetricTile(
                                "Squeeze",
                                if (activeMetrics.isSqueeze) "ACTIF" else "Inactif",
                                Modifier.weight(1f),
                                accent = if (activeMetrics.isSqueeze) EmeraldImpulse else TextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                "Supertrend",
                                if (activeMetrics.supertrendBullish) "HAUSSIER" else "BAISSIER",
                                Modifier.weight(1f),
                                accent = if (activeMetrics.supertrendBullish) EmeraldImpulse else RoseDanger
                            )
                            MetricTile("ATR %", String.format(Locale.US, "%.2f%%", activeMetrics.atrPct), Modifier.weight(1f))
                            MetricTile("BB Largeur", String.format(Locale.US, "%.2f%%", activeMetrics.bollingerWidthPct), Modifier.weight(1f))
                        }
                    }
                }
            }

            // Score Breakdown
            item {
                WeightedScoreBars(breakdown = asset.scoreBreakdown)
            }

            // Reasons
            item {
                AnalysisBulletCard(
                    title = "Justification du classement : ${asset.phase.label}",
                    items = asset.reasons,
                    icon = Icons.Outlined.CheckCircle,
                    accent = EmeraldImpulse
                )
            }

            // False signal risks
            item {
                AnalysisBulletCard(
                    title = "Risques de faux signaux",
                    items = asset.falseSignalRisks,
                    icon = Icons.Outlined.WarningAmber,
                    accent = AmberWarning
                )
            }

            // Contradictions
            if (asset.contradictions.isNotEmpty()) {
                item {
                    AnalysisBulletCard(
                        title = "Contradictions multi-timeframes détectées",
                        items = asset.contradictions,
                        icon = Icons.Outlined.ReportProblem,
                        accent = RoseDanger
                    )
                }
            }

            // Multi-exchange price & Coinbase availability matrix
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface, RoundedCornerShape(14.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Couverture Multi-Plateformes",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (asset.preCoinbaseOpportunity) "Absent de Coinbase" else "Listé Coinbase",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (asset.preCoinbaseOpportunity) VioletAi else CyanData
                        )
                    }
                    Text(
                        text = "Volume 24h agrégé : ${formatVolumeUsd(asset.totalVolume24hUsd)} • Spread observé : ${
                            asset.observedSpreadPct?.let { String.format(Locale.US, "%.3f%%", it) } ?: "N/A"
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    asset.exchangePrices.forEach { (ex, px) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianSurfaceElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(ex.displayName, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text(formatPriceUsd(px), style = MaterialTheme.typography.labelMedium, color = EmeraldImpulse)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = TextPrimary
) {
    Column(
        modifier = modifier
            .background(ObsidianSurfaceElevated, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
    }
}

@Composable
private fun AnalysisBulletCard(
    title: String,
    items: List<String>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(14.dp))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
        items.forEach { line ->
            Text(
                text = "• $line",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
