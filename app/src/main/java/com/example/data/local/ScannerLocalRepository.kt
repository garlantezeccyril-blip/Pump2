package com.example.data.local

import com.example.domain.model.BacktestResult
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.Timeframe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class ScannerLocalRepository(private val db: AppDatabase) {

    val alertRules: Flow<List<AlertRuleEntity>> = db.alertRuleDao().observeAllRules()
    val detectionHistory: Flow<List<DetectionHistoryEntity>> = db.detectionHistoryDao().observeHistory()
    val backtestHistory: Flow<List<BacktestRecordEntity>> = db.backtestRecordDao().observeBacktests()

    suspend fun ensureDefaultRulesIfEmpty() {
        if (db.alertRuleDao().countRules() == 0) {
            db.alertRuleDao().upsertRule(
                AlertRuleEntity(
                    name = "Pré-impulsion Squeeze >= 68",
                    baseAssetFilter = "",
                    minScore = 68.0,
                    targetPhase = "PRE_IMPULSION",
                    minRvol = 1.2,
                    onlyPreCoinbase = false,
                    notificationsEnabled = true,
                    isActive = true
                )
            )
            db.alertRuleDao().upsertRule(
                AlertRuleEntity(
                    name = "Pré-Coinbase Force >= 65",
                    baseAssetFilter = "",
                    minScore = 65.0,
                    targetPhase = "ALL",
                    minRvol = 1.1,
                    onlyPreCoinbase = true,
                    notificationsEnabled = true,
                    isActive = true
                )
            )
        }
    }

    suspend fun addRule(rule: AlertRuleEntity) {
        db.alertRuleDao().upsertRule(rule)
    }

    suspend fun toggleRule(id: Int, active: Boolean) {
        db.alertRuleDao().setRuleActive(id, active)
    }

    suspend fun deleteRule(id: Int) {
        db.alertRuleDao().deleteRule(id)
    }

    suspend fun clearHistory() {
        db.detectionHistoryDao().clearHistory()
    }

    suspend fun recordMatchingDetections(scanResults: List<CryptoScanResult>): List<DetectionHistoryEntity> {
        val activeRules = db.alertRuleDao().observeAllRules().first().filter { it.isActive }
        if (activeRules.isEmpty() || scanResults.isEmpty()) return emptyList()

        val recentExisting = db.detectionHistoryDao().observeHistory().first()
        val now = System.currentTimeMillis()
        val cooldownMs = 20 * 60_000L

        val triggered = mutableListOf<DetectionHistoryEntity>()
        for (item in scanResults) {
            val h1Rvol = item.timeframeMetrics[Timeframe.H1]?.rvol ?: item.timeframeMetrics.values.maxOfOrNull { it.rvol } ?: 0.0
            val matchedRule = activeRules.firstOrNull { rule ->
                val assetOk = rule.baseAssetFilter.isBlank() ||
                    item.baseAsset.equals(rule.baseAssetFilter.trim(), ignoreCase = true)
                val scoreOk = item.scoreBreakdown.totalScore >= rule.minScore
                val phaseOk = rule.targetPhase == "ALL" || item.phase.name == rule.targetPhase
                val rvolOk = h1Rvol >= rule.minRvol
                val cbOk = !rule.onlyPreCoinbase || item.preCoinbaseOpportunity
                assetOk && scoreOk && phaseOk && rvolOk && cbOk
            }

            if (matchedRule != null) {
                val alreadyLoggedRecently = recentExisting.any {
                    it.baseAsset == item.baseAsset &&
                        it.phase == item.phase.label &&
                        (now - it.detectedAtMs) < cooldownMs
                }
                if (!alreadyLoggedRecently) {
                    triggered.add(
                        DetectionHistoryEntity(
                            baseAsset = item.baseAsset,
                            displayPair = item.displayPair,
                            priceUsd = item.priceUsd,
                            change24hPct = item.change24hPct,
                            scoreTotal = item.scoreBreakdown.totalScore,
                            phase = item.phase.label,
                            isOnCoinbase = item.isOnCoinbase,
                            availableExchangesCsv = item.availableExchanges.joinToString(", ") { it.displayName },
                            matchedRuleName = matchedRule.name,
                            reasonsSummary = item.reasons.take(2).joinToString(" | "),
                            falseRisksSummary = item.falseSignalRisks.firstOrNull() ?: "Aucun risque majeur signalé",
                            detectedAtMs = now
                        )
                    )
                }
            }
        }

        if (triggered.isNotEmpty()) {
            db.detectionHistoryDao().insertDetections(triggered)
        }
        return triggered
    }

    suspend fun saveBacktestResult(result: BacktestResult) {
        if (result.missingDataMessage != null && result.trades.isEmpty()) return
        db.backtestRecordDao().insertBacktest(
            BacktestRecordEntity(
                baseAsset = result.config.baseAsset,
                timeframeLabel = result.config.timeframe.label,
                candleCount = result.totalCandles,
                feePct = result.config.feePerSidePct,
                spreadPct = result.config.spreadPct,
                slippagePct = result.config.slippagePct,
                oosNetReturnPct = result.outOfSample.netReturnPct,
                oosWinRatePct = result.outOfSample.winRatePct,
                oosMaxDrawdownPct = result.outOfSample.maxDrawdownPct,
                tradeCount = result.trades.size
            )
        )
    }
}
