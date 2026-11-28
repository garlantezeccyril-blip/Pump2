package com.example.data.repository

import com.example.data.network.ExchangeMarketClient
import com.example.domain.engine.BacktestEngine
import com.example.domain.engine.TechnicalEngine
import com.example.domain.model.BacktestConfig
import com.example.domain.model.BacktestResult
import com.example.domain.model.Candle
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.ExchangeFeedStatus
import com.example.domain.model.ExchangeId
import com.example.domain.model.ExchangeTickerSnapshot
import com.example.domain.model.Timeframe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.abs

data class FullMarketScanSnapshot(
    val exchangeStatuses: List<ExchangeFeedStatus>,
    val results: List<CryptoScanResult>,
    val btcCandles15m: List<Candle>,
    val btcCandles1h: List<Candle>,
    val btcCandles4h: List<Candle>,
    val marketMedian24hChangePct: Double,
    val totalDiscoveredPairs: Int,
    val preCoinbaseCount: Int,
    val scannedAtMs: Long,
    val globalError: String? = null
)

class ScannerRepository(
    private val marketClient: ExchangeMarketClient = ExchangeMarketClient()
) {

    suspend fun runFullMarketScan(
        customSymbolQuery: String? = null,
        maxCandidates: Int = 24
    ): FullMarketScanSnapshot = coroutineScope {
        val multi = marketClient.fetchAllExchangeTickers()
        val onlineExchanges = multi.statuses.filter { it.isOnline }.map { it.exchange }

        if (onlineExchanges.isEmpty()) {
            return@coroutineScope FullMarketScanSnapshot(
                exchangeStatuses = multi.statuses,
                results = emptyList(),
                btcCandles15m = emptyList(),
                btcCandles1h = emptyList(),
                btcCandles4h = emptyList(),
                marketMedian24hChangePct = 0.0,
                totalDiscoveredPairs = 0,
                preCoinbaseCount = 0,
                scannedAtMs = System.currentTimeMillis(),
                globalError = "Aucune des 6 plateformes n'a répondu. Vérifiez la connexion réseau."
            )
        }

        // Aggregate all snapshots by canonical baseAsset
        val byBase = HashMap<String, MutableList<ExchangeTickerSnapshot>>()
        multi.snapshotsByExchange.values.flatten().forEach { snap ->
            if (snap.lastPrice > 0.0 || snap.exchange == ExchangeId.COINBASE) {
                byBase.getOrPut(snap.baseAsset) { mutableListOf() }.add(snap)
            }
        }

        // Compute market median 24h change for relative strength benchmark
        val all24hChanges = byBase.values
            .mapNotNull { list -> list.firstOrNull { it.lastPrice > 0.0 }?.change24hPct }
            .sorted()
        val marketMedian24h = if (all24hChanges.isNotEmpty()) {
            all24hChanges[all24hChanges.size / 2]
        } else 0.0

        // Fetch BTC benchmark candles across 15m, 1h, 4h in parallel
        val btcExchanges = byBase["BTC"]?.map { it.exchange } ?: onlineExchanges
        val btc15mDef = async { marketClient.fetchCandlesWithFallback("BTC", Timeframe.M15, 140, btcExchanges) }
        val btc1hDef = async { marketClient.fetchCandlesWithFallback("BTC", Timeframe.H1, 160, btcExchanges) }
        val btc4hDef = async { marketClient.fetchCandlesWithFallback("BTC", Timeframe.H4, 140, btcExchanges) }

        val btc15m = btc15mDef.await().second
        val btc1h = btc1hDef.await().second
        val btc4h = btc4hDef.await().second

        val btcMedReturn15m = windowReturn(btc15m, 12)
        val btcMedReturn1h = windowReturn(btc1h, 12)
        val btcMedReturn4h = windowReturn(btc4h, 6)

        // Rank candidate assets with real liquidity and early positive momentum / multi-exchange presence
        data class CandidateSummary(
            val baseAsset: String,
            val snapshots: List<ExchangeTickerSnapshot>,
            val maxVol: Double,
            val avgChange: Double,
            val isOnCoinbase: Boolean,
            val heuristicPriority: Double
        )

        val queryUpper = customSymbolQuery?.trim()?.uppercase()?.takeIf { it.isNotBlank() }

        val candidates = byBase.entries.mapNotNull { (base, snaps) ->
            if (base == "BTC") return@mapNotNull null
            val priced = snaps.filter { it.lastPrice > 0.0 }
            if (priced.isEmpty()) return@mapNotNull null
            val maxVol = priced.maxOf { it.quoteVolume24hUsd }
            val avgChg = priced.map { it.change24hPct }.average()
            val isOnCb = base in multi.coinbaseListedBases
            val exCount = snaps.map { it.exchange }.distinct().size
            // Prioritize liquid pairs showing constructive relative strength (-2%..+25%) + Pre-Coinbase gems
            val matchesQuery = queryUpper != null && base.contains(queryUpper)
            if (!matchesQuery && maxVol < 150_000.0 && exCount < 2) return@mapNotNull null
            val preImpulseBoost = if (avgChg in 0.5..18.0) 15.0 else if (avgChg > -2.0 && avgChg < 0.5) 8.0 else 2.0
            val cbBoost = if (!isOnCb && exCount >= 2) 10.0 else 0.0
            val volBoost = kotlin.math.ln(maxVol.coerceAtLeast(1000.0))
            val priority = (if (matchesQuery) 1000.0 else 0.0) + preImpulseBoost + cbBoost + volBoost + (exCount * 2.5)
            CandidateSummary(base, snaps, maxVol, avgChg, isOnCb, priority)
        }
            .sortedByDescending { it.heuristicPriority }
            .take(maxCandidates)

        val semaphore = Semaphore(6)
        val scanResults = candidates.map { cand ->
            async {
                semaphore.withPermit {
                    analyzeCandidate(
                        baseAsset = cand.baseAsset,
                        snapshots = cand.snapshots,
                        isOnCoinbase = cand.isOnCoinbase,
                        btc15m = btc15m,
                        btc1h = btc1h,
                        btc4h = btc4h,
                        marketMedian15m = btcMedReturn15m + (marketMedian24h * 0.12),
                        marketMedian1h = btcMedReturn1h + (marketMedian24h * 0.45),
                        marketMedian4h = btcMedReturn4h + marketMedian24h
                    )
                }
            }
        }.awaitAll()
            .filterNotNull()
            .sortedByDescending { it.scoreBreakdown.totalScore }

        FullMarketScanSnapshot(
            exchangeStatuses = multi.statuses,
            results = scanResults,
            btcCandles15m = btc15m,
            btcCandles1h = btc1h,
            btcCandles4h = btc4h,
            marketMedian24hChangePct = marketMedian24h,
            totalDiscoveredPairs = byBase.size,
            preCoinbaseCount = scanResults.count { it.preCoinbaseOpportunity },
            scannedAtMs = System.currentTimeMillis()
        )
    }

    private suspend fun analyzeCandidate(
        baseAsset: String,
        snapshots: List<ExchangeTickerSnapshot>,
        isOnCoinbase: Boolean,
        btc15m: List<Candle>,
        btc1h: List<Candle>,
        btc4h: List<Candle>,
        marketMedian15m: Double,
        marketMedian1h: Double,
        marketMedian4h: Double
    ): CryptoScanResult? = coroutineScope {
        val priced = snapshots.filter { it.lastPrice > 0.0 }
        if (priced.isEmpty()) return@coroutineScope null

        val preferred = priced
            .sortedByDescending { it.quoteVolume24hUsd }
            .map { it.exchange }
        val krakenSymbol = snapshots.firstOrNull { it.exchange == ExchangeId.KRAKEN }?.symbol

        val c15Def = async { marketClient.fetchCandlesWithFallback(baseAsset, Timeframe.M15, 130, preferred, krakenSymbol) }
        val c1hDef = async { marketClient.fetchCandlesWithFallback(baseAsset, Timeframe.H1, 160, preferred, krakenSymbol) }
        val c4hDef = async { marketClient.fetchCandlesWithFallback(baseAsset, Timeframe.H4, 130, preferred, krakenSymbol) }

        val (src15, candles15) = c15Def.await()
        val (src1h, candles1h) = c1hDef.await()
        val (src4h, candles4h) = c4hDef.await()

        val sourceExchange = src1h ?: src15 ?: src4h

        val m15 = TechnicalEngine.computeTimeframeMetrics(Timeframe.M15, candles15, btc15m, marketMedian15m)
        val m1h = TechnicalEngine.computeTimeframeMetrics(Timeframe.H1, candles1h, btc1h, marketMedian1h)
        val m4h = TechnicalEngine.computeTimeframeMetrics(Timeframe.H4, candles4h, btc4h, marketMedian4h)

        val metricsMap = mapOf(
            Timeframe.M15 to m15,
            Timeframe.H1 to m1h,
            Timeframe.H4 to m4h
        )

        val exchangePrices = priced.associate { it.exchange to it.lastPrice }
        val avgPrice = priced.map { it.lastPrice }.average()
        val minP = priced.minOf { it.lastPrice }
        val maxP = priced.maxOf { it.lastPrice }
        val crossSpread = if (priced.size >= 2 && minP > 0.0) ((maxP - minP) / minP) * 100.0 else {
            // Fall back to bid-ask spread if available
            priced.firstOrNull { it.bidPrice != null && it.askPrice != null && it.bidPrice > 0.0 }?.let {
                ((it.askPrice!! - it.bidPrice!!) / it.bidPrice) * 100.0
            }
        }

        val availableExchanges = snapshots.map { it.exchange }.toSet()
        val eval = TechnicalEngine.evaluateAsset(
            metricsByTf = metricsMap,
            observedSpreadPct = crossSpread,
            isOnCoinbase = isOnCoinbase,
            availableExchangesCount = availableExchanges.size
        )

        val totalVol = priced.sumOf { it.quoteVolume24hUsd }
        val avgChange24h = priced.map { it.change24hPct }.average()
        val preCoinbase = !isOnCoinbase && availableExchanges.size >= 2

        CryptoScanResult(
            baseAsset = baseAsset,
            displayPair = "$baseAsset/USDT",
            priceUsd = avgPrice,
            change24hPct = avgChange24h,
            totalVolume24hUsd = totalVol,
            availableExchanges = availableExchanges,
            exchangePrices = exchangePrices,
            isOnCoinbase = isOnCoinbase,
            preCoinbaseOpportunity = preCoinbase,
            observedSpreadPct = crossSpread,
            candleSourceExchange = sourceExchange,
            timeframeMetrics = metricsMap,
            scoreBreakdown = eval.scoreBreakdown,
            phase = eval.phase,
            reasons = eval.reasons,
            falseSignalRisks = eval.falseSignalRisks,
            contradictions = eval.contradictions,
            candles15m = candles15,
            candles1h = candles1h,
            candles4h = candles4h,
            scannedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun runHistoricalBacktest(
        config: BacktestConfig,
        existingScan: CryptoScanResult?,
        btcCandlesByTf: Map<Timeframe, List<Candle>>
    ): BacktestResult {
        val preferred = existingScan?.availableExchanges?.toList() ?: listOf(
            ExchangeId.OKX, ExchangeId.BYBIT, ExchangeId.KUCOIN, ExchangeId.BINANCE, ExchangeId.COINBASE, ExchangeId.KRAKEN
        )
        val (src, candles) = marketClient.fetchCandlesWithFallback(
            baseAsset = config.baseAsset,
            timeframe = config.timeframe,
            limit = 300,
            preferredExchanges = preferred
        )
        val btcCandles = btcCandlesByTf[config.timeframe].orEmpty().ifEmpty {
            marketClient.fetchCandlesWithFallback("BTC", config.timeframe, 300, preferred).second
        }
        return BacktestEngine.runBacktest(
            config = config,
            candles = candles,
            btcCandles = btcCandles,
            sourceExchange = src
        )
    }

    private fun windowReturn(candles: List<Candle>, bars: Int): Double {
        if (candles.size <= bars) return 0.0
        val old = candles[candles.size - 1 - bars].close
        val now = candles.last().close
        return if (old > 0.0) ((now - old) / old) * 100.0 else 0.0
    }
}
