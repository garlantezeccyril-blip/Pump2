package com.example.domain.engine

import com.example.domain.model.BacktestConfig
import com.example.domain.model.BacktestResult
import com.example.domain.model.BacktestSplitSummary
import com.example.domain.model.BacktestTrade
import com.example.domain.model.Candle
import com.example.domain.model.ExchangeId
import com.example.domain.model.SignalPhase
import com.example.domain.model.Timeframe
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object BacktestEngine {

    /**
     * Chronological zero-leakage backtest:
     * - Indicators on bar `i` only use candles[0..i] and BTC candles up to candles[i].timestampMs.
     * - Entry executes at OPEN of bar `i + 1` ("entrée à la bougie suivante").
     * - Applies fees (2 sides), spread, and slippage (2 sides).
     * - Splits chronologically into In-Sample and Out-of-Sample.
     */
    fun runBacktest(
        config: BacktestConfig,
        candles: List<Candle>,
        btcCandles: List<Candle>,
        sourceExchange: ExchangeId?
    ): BacktestResult {
        val bars3h = when (config.timeframe) {
            Timeframe.M15 -> 12
            Timeframe.H1 -> 3
            Timeframe.H4 -> 1
        }
        val bars6h = when (config.timeframe) {
            Timeframe.M15 -> 24
            Timeframe.H1 -> 6
            Timeframe.H4 -> 2
        }
        val bars24h = when (config.timeframe) {
            Timeframe.M15 -> 96
            Timeframe.H1 -> 24
            Timeframe.H4 -> 6
        }

        val minRequired = 65 + bars24h
        if (candles.size < minRequired) {
            val emptySummary = { label: String ->
                BacktestSplitSummary(label, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
            }
            return BacktestResult(
                config = config,
                sourceExchange = sourceExchange,
                totalCandles = candles.size,
                inSample = emptySummary("In-Sample"),
                outOfSample = emptySummary("Hors échantillon (OOS)"),
                equityCurve = listOf(100.0),
                trades = emptyList(),
                missingDataMessage = "Historique ${config.timeframe.label} insuffisant (${candles.size} bougies reçues, $minRequired requises pour valider 24h hors échantillon)."
            )
        }

        val splitIndex = (candles.size * config.inSampleRatio).toInt()
            .coerceIn(60, candles.size - bars24h - 5)

        val roundTripFrictionPct =
            (config.feePerSidePct * 2.0) + config.spreadPct + (config.slippagePct * 2.0)
        val entryFrictionMult = 1.0 + (config.feePerSidePct + (config.spreadPct / 2.0) + config.slippagePct) / 100.0
        val exitFrictionMult = 1.0 - (config.feePerSidePct + (config.spreadPct / 2.0) + config.slippagePct) / 100.0

        val allTrades = mutableListOf<BacktestTrade>()
        var nextAllowedSignalIdx = 55
        var btcPointer = 0

        var i = 55
        while (i < candles.size - 2) {
            if (i < nextAllowedSignalIdx) {
                i++
                continue
            }

            val signalCandle = candles[i]
            while (btcPointer < btcCandles.size && btcCandles[btcPointer].timestampMs <= signalCandle.timestampMs) {
                btcPointer++
            }
            val visibleCandles = candles.subList(0, i + 1)
            val visibleBtc = if (btcPointer > 0) btcCandles.subList(0, btcPointer) else emptyList()

            val tfMetrics = TechnicalEngine.computeTimeframeMetrics(
                timeframe = config.timeframe,
                candles = visibleCandles,
                btcCandles = visibleBtc,
                marketMedianReturnPct = 0.0
            )
            val eval = TechnicalEngine.evaluateAsset(
                metricsByTf = mapOf(config.timeframe to tfMetrics),
                observedSpreadPct = config.spreadPct,
                isOnCoinbase = true,
                availableExchangesCount = 1
            )

            val isEligiblePhase = eval.phase == SignalPhase.PRE_IMPULSION ||
                eval.phase == SignalPhase.SETUP ||
                eval.phase == SignalPhase.BREAKOUT

            if (eval.scoreBreakdown.totalScore >= config.minScoreThreshold && isEligiblePhase) {
                val entryIdx = i + 1
                val entryCandle = candles[entryIdx]
                val effectiveEntry = (entryCandle.open.takeIf { it > 0.0 } ?: entryCandle.close) * entryFrictionMult

                fun netReturnAtOffset(offset: Int): Double? {
                    val exitIdx = entryIdx + offset
                    if (exitIdx >= candles.size) return null
                    val exitPrice = candles[exitIdx].close * exitFrictionMult
                    return ((exitPrice - effectiveEntry) / effectiveEntry) * 100.0
                }

                val ret3h = netReturnAtOffset(bars3h)
                val ret6h = netReturnAtOffset(bars6h)
                val ret24h = netReturnAtOffset(bars24h)

                if (ret24h != null) {
                    val exitIdx24 = entryIdx + bars24h
                    val isOos = entryIdx >= splitIndex
                    allTrades.add(
                        BacktestTrade(
                            signalTimestampMs = signalCandle.timestampMs,
                            entryTimestampMs = entryCandle.timestampMs,
                            exitTimestampMs = candles[exitIdx24].timestampMs,
                            entryPrice = effectiveEntry,
                            exitPrice24h = candles[exitIdx24].close * exitFrictionMult,
                            scoreAtSignal = eval.scoreBreakdown.totalScore,
                            phaseAtSignal = eval.phase,
                            netReturn3hPct = ret3h,
                            netReturn6hPct = ret6h,
                            netReturn24hPct = ret24h,
                            isOutOfSample = isOos
                        )
                    )
                    // Non-overlapping positions for honest drawdown & return attribution
                    nextAllowedSignalIdx = exitIdx24
                }
            }
            i++
        }

        val inSampleTrades = allTrades.filter { !it.isOutOfSample }
        val oosTrades = allTrades.filter { it.isOutOfSample }

        val equityCurve = buildEquityCurve(allTrades)

        return BacktestResult(
            config = config,
            sourceExchange = sourceExchange,
            totalCandles = candles.size,
            inSample = summarizeTrades("In-Sample (65%)", splitIndex, inSampleTrades),
            outOfSample = summarizeTrades("Hors échantillon (35%)", candles.size - splitIndex, oosTrades),
            equityCurve = equityCurve,
            trades = allTrades,
            missingDataMessage = if (allTrades.isEmpty()) {
                "Aucun signal n'a dépassé le score ${config.minScoreThreshold.toInt()}/100 sur ces ${candles.size} bougies réelles (frais inclus ${String.format("%.2f", roundTripFrictionPct)}%)."
            } else null
        )
    }

    private fun buildEquityCurve(trades: List<BacktestTrade>): List<Double> {
        val curve = mutableListOf(100.0)
        var equity = 100.0
        for (t in trades) {
            val r = t.netReturn24hPct ?: 0.0
            equity *= (1.0 + r / 100.0)
            curve.add(equity)
        }
        return curve
    }

    private fun summarizeTrades(
        label: String,
        candleCount: Int,
        trades: List<BacktestTrade>
    ): BacktestSplitSummary {
        if (trades.isEmpty()) {
            return BacktestSplitSummary(
                label = label,
                candleCount = candleCount,
                tradeCount = 0,
                winRatePct = 0.0,
                netReturnPct = 0.0,
                maxDrawdownPct = 0.0,
                avg3hPct = 0.0,
                avg6hPct = 0.0,
                avg24hPct = 0.0,
                profitFactor = 0.0
            )
        }

        var equity = 100.0
        var peak = 100.0
        var maxDd = 0.0
        var grossProfit = 0.0
        var grossLoss = 0.0
        var wins = 0

        for (t in trades) {
            val r = t.netReturn24hPct ?: 0.0
            if (r > 0.0) {
                wins++
                grossProfit += r
            } else {
                grossLoss += abs(r)
            }
            equity *= (1.0 + r / 100.0)
            peak = max(peak, equity)
            val dd = ((peak - equity) / peak) * 100.0
            maxDd = max(maxDd, dd)
        }

        val netRet = equity - 100.0
        val winRate = (wins.toDouble() / trades.size) * 100.0
        val avg3h = trades.mapNotNull { it.netReturn3hPct }.average().takeIf { !it.isNaN() } ?: 0.0
        val avg6h = trades.mapNotNull { it.netReturn6hPct }.average().takeIf { !it.isNaN() } ?: 0.0
        val avg24h = trades.mapNotNull { it.netReturn24hPct }.average().takeIf { !it.isNaN() } ?: 0.0
        val pf = if (grossLoss > 1e-6) grossProfit / grossLoss else if (grossProfit > 0) 9.99 else 0.0

        return BacktestSplitSummary(
            label = label,
            candleCount = candleCount,
            tradeCount = trades.size,
            winRatePct = winRate,
            netReturnPct = netRet,
            maxDrawdownPct = maxDd,
            avg3hPct = avg3h,
            avg6hPct = avg6h,
            avg24hPct = avg24h,
            profitFactor = min(pf, 99.9)
        )
    }
}
