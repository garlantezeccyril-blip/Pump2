package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.Timeframe
import com.example.ui.ScannerFilter
import com.example.ui.ScannerUiState
import com.example.ui.components.ExchangeStatusStrip
import com.example.ui.components.PhaseBadge
import com.example.ui.components.ScoreGaugePill
import com.example.ui.components.formatPct
import com.example.ui.components.formatPriceUsd
import com.example.ui.components.formatTimestampShort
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
fun ScannerScreen(
    scannerState: ScannerUiState,
    isRefreshing: Boolean,
    autoRefreshEnabled: Boolean,
    searchQuery: String,
    selectedFilter: ScannerFilter,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (ScannerFilter) -> Unit,
    onRefreshClick: () -> Unit,
    onAutoRefreshToggle: (Boolean) -> Unit,
    onAssetClick: (CryptoScanResult) -> Unit,
    filterResults: (com.example.data.repository.FullMarketScanSnapshot) -> List<CryptoScanResult>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Radar,
                        contentDescription = "Scanner multi-plateformes",
                        tint = EmeraldImpulse,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Scanner Multi-Plateformes",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.disclaimer_analysis_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (autoRefreshEnabled) EmeraldImpulse else TextMuted
                    )
                    Switch(
                        checked = autoRefreshEnabled,
                        onCheckedChange = onAutoRefreshToggle,
                        modifier = Modifier.testTag("auto_refresh_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = EmeraldImpulse
                        )
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    enabled = !isRefreshing,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("refresh_scan_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = EmeraldImpulse,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualiser le scanner",
                            tint = EmeraldImpulse
                        )
                    }
                }
            }
        }

        when (scannerState) {
            is ScannerUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = EmeraldImpulse)
                        Text(
                            text = "Collecte en direct sur Binance, Coinbase, Kraken, OKX, Bybit et KuCoin...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Calcul multi-timeframes 15m / 1h / 4h en cours",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                    }
                }
            }

            is ScannerUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Erreur réseau",
                            tint = RoseDanger,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = scannerState.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                        Button(
                            onClick = onRefreshClick,
                            modifier = Modifier.testTag("retry_scan_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldImpulse, contentColor = ObsidianBg)
                        ) {
                            Text("Réessayer la collecte")
                        }
                    }
                }
            }

            is ScannerUiState.Ready -> {
                val snap = scannerState.snapshot
                val filtered = filterResults(snap)
                val failedExchanges = snap.exchangeStatuses.filter { !it.isOnline }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        ExchangeStatusStrip(statuses = snap.exchangeStatuses)
                    }

                    if (failedExchanges.isNotEmpty()) {
                        item {
                            Surface(
                                color = AmberContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = "Alerte flux plateforme",
                                        tint = AmberWarning,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = failedExchanges.joinToString(" • ") {
                                            "${it.exchange.displayName} : ${it.errorMessage ?: "erreur"}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Market summary strip
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryKpiCard(
                                label = "Paires détectées",
                                value = "${snap.totalDiscoveredPairs}",
                                accent = CyanData,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryKpiCard(
                                label = "Hors Coinbase",
                                value = "${snap.preCoinbaseCount}",
                                accent = VioletAi,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryKpiCard(
                                label = "Médiane 24h",
                                value = formatPct(snap.marketMedian24hChangePct),
                                accent = if (snap.marketMedian24hChangePct >= 0) EmeraldImpulse else RoseDanger,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Search + live symbol query
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_search_input"),
                            placeholder = {
                                Text(
                                    "Rechercher un ticker (ex: SOL, SUI, TAO)...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Rechercher",
                                    tint = TextSecondary
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = onRefreshClick,
                                        modifier = Modifier.testTag("search_live_symbol_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bolt,
                                            contentDescription = "Scanner ce ticker en direct",
                                            tint = EmeraldImpulse
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onRefreshClick() }),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianSurface,
                                unfocusedContainerColor = ObsidianSurface,
                                focusedBorderColor = EmeraldImpulse,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                    }

                    // Filter chips
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScannerFilter.entries.forEach { filter ->
                                val selected = selectedFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { onFilterChange(filter) },
                                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                                    label = {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = ObsidianSurface,
                                        labelColor = TextSecondary,
                                        selectedContainerColor = EmeraldContainer,
                                        selectedLabelColor = EmeraldImpulse
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = ObsidianBorder,
                                        selectedBorderColor = EmeraldImpulse
                                    )
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Classement (${filtered.size} actifs analysés)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "MàJ ${formatTimestampShort(snap.scannedAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Aucune crypto ne correspond aux filtres actuels.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = "Astuce : tapez un ticker et appuyez sur l'éclair pour forcer son scan multi-plateformes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = filtered,
                            key = { _, item -> item.baseAsset }
                        ) { index, item ->
                            CryptoScanCard(
                                rank = index + 1,
                                item = item,
                                onClick = { onAssetClick(item) }
                            )
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SummaryKpiCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(ObsidianSurface, RoundedCornerShape(12.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun CryptoScanCard(
    rank: Int,
    item: CryptoScanResult,
    onClick: () -> Unit
) {
    val h1 = item.timeframeMetrics[Timeframe.H1]
    val rsBtc = h1?.relativeStrengthVsBtcPct ?: 0.0
    val rvol = h1?.rvol ?: 1.0
    val isSqueeze = item.timeframeMetrics.values.any { !it.isMissing && it.isSqueeze }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("crypto_card_${item.baseAsset}")
            .clickable(onClick = onClick),
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (item.preCoinbaseOpportunity) VioletAi.copy(alpha = 0.45f) else ObsidianBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.baseAsset,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            PhaseBadge(phase = item.phase)
                        }
                        Text(
                            text = "${formatPriceUsd(item.priceUsd)} • Vol ${formatVolumeUsd(item.totalVolume24hUsd)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    ScoreGaugePill(score = item.scoreBreakdown.totalScore)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = formatPct(item.change24hPct) + " (24h)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.change24hPct >= 0) EmeraldImpulse else RoseDanger
                    )
                }
            }

            // Badges row: Pre-Coinbase, Squeeze, RS vs BTC, RVOL, Exchanges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.preCoinbaseOpportunity) {
                    MiniTagChip("Hors Coinbase", VioletAi, VioletContainer)
                } else if (item.isOnCoinbase) {
                    MiniTagChip("Coinbase OK", CyanData, ObsidianSurfaceElevated)
                }
                if (isSqueeze) {
                    MiniTagChip("Squeeze BB/KC", EmeraldImpulse, EmeraldContainer)
                }
                MiniTagChip(
                    text = "RS/BTC ${formatPct(rsBtc)}",
                    fg = if (rsBtc >= 0) EmeraldImpulse else RoseDanger,
                    bg = ObsidianSurfaceElevated
                )
                MiniTagChip(
                    text = String.format(Locale.US, "RVOL %.2fx", rvol),
                    fg = if (rvol >= 1.3) AmberWarning else TextSecondary,
                    bg = ObsidianSurfaceElevated
                )
                MiniTagChip(
                    text = "${item.availableExchanges.size}/6 Exch.",
                    fg = TextSecondary,
                    bg = ObsidianSurfaceElevated
                )
            }

            // Key quantitative reason
            Text(
                text = item.reasons.firstOrNull().orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniTagChip(
    text: String,
    fg: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}
