package com.example.domain.model

enum class ExchangeId(val displayName: String, val shortCode: String) {
    BINANCE("Binance", "BNB"),
    COINBASE("Coinbase", "CB"),
    KRAKEN("Kraken", "KRK"),
    OKX("OKX", "OKX"),
    BYBIT("Bybit", "BYB"),
    KUCOIN("KuCoin", "KCS")
}

enum class Timeframe(val label: String, val minutes: Int) {
    M15("15m", 15),
    H1("1h", 60),
    H4("4h", 240)
}

enum class SignalPhase(val label: String, val shortLabel: String) {
    ACCUMULATION("ACCUMULATION", "ACCUM."),
    PRE_IMPULSION("PRÉ-IMPULSION", "PRÉ-IMP."),
    SETUP("SETUP", "SETUP"),
    BREAKOUT("BREAKOUT", "BREAKOUT"),
    TROP_TARD("TROP TARD", "TROP TARD")
}

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class ExchangeTickerSnapshot(
    val exchange: ExchangeId,
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val lastPrice: Double,
    val bidPrice: Double?,
    val askPrice: Double?,
    val change24hPct: Double,
    val quoteVolume24hUsd: Double
)

data class ExchangeFeedStatus(
    val exchange: ExchangeId,
    val isOnline: Boolean,
    val pairCount: Int,
    val latencyMs: Long,
    val errorMessage: String? = null
)

data class TimeframeMetrics(
    val timeframe: Timeframe,
    val candleCount: Int,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val ema20: Double,
    val ema50: Double,
    val adx14: Double,
    val plusDi: Double,
    val minusDi: Double,
    val supertrendBullish: Boolean,
    val atr14: Double,
    val atrPct: Double,
    val bollingerUpper: Double,
    val bollingerLower: Double,
    val bollingerWidthPct: Double,
    val keltnerUpper: Double,
    val keltnerLower: Double,
    val isSqueeze: Boolean,
    val rvol: Double,
    val obvSlopePct: Double,
    val adlSlopePct: Double,
    val relativeStrengthVsBtcPct: Double,
    val relativeStrengthVsMarketPct: Double,
    val priceChangePct: Double,
    val isMissing: Boolean = false,
    val missingReason: String? = null
)

data class ScoreBreakdown(
    val relativeStrengthScore: Double, // max 30
    val accumulationObvScore: Double,  // max 20
    val compressionAtrScore: Double,   // max 15
    val momentumScore: Double,         // max 15
    val trendScore: Double,            // max 10
    val rvolScore: Double,             // max 10
    val totalScore: Double             // max 100 (composite technical score, NOT probability)
)

data class CryptoScanResult(
    val baseAsset: String,
    val displayPair: String,
    val priceUsd: Double,
    val change24hPct: Double,
    val totalVolume24hUsd: Double,
    val availableExchanges: Set<ExchangeId>,
    val exchangePrices: Map<ExchangeId, Double>,
    val isOnCoinbase: Boolean,
    val preCoinbaseOpportunity: Boolean,
    val observedSpreadPct: Double?,
    val candleSourceExchange: ExchangeId?,
    val timeframeMetrics: Map<Timeframe, TimeframeMetrics>,
    val scoreBreakdown: ScoreBreakdown,
    val phase: SignalPhase,
    val reasons: List<String>,
    val falseSignalRisks: List<String>,
    val contradictions: List<String>,
    val candles15m: List<Candle>,
    val candles1h: List<Candle>,
    val candles4h: List<Candle>,
    val scannedAtMs: Long
)

data class BacktestConfig(
    val baseAsset: String,
    val timeframe: Timeframe = Timeframe.H1,
    val feePerSidePct: Double = 0.10,
    val spreadPct: Double = 0.06,
    val slippagePct: Double = 0.08,
    val minScoreThreshold: Double = 60.0,
    val inSampleRatio: Double = 0.65
)

data class BacktestTrade(
    val signalTimestampMs: Long,
    val entryTimestampMs: Long,
    val exitTimestampMs: Long,
    val entryPrice: Double,
    val exitPrice24h: Double,
    val scoreAtSignal: Double,
    val phaseAtSignal: SignalPhase,
    val netReturn3hPct: Double?,
    val netReturn6hPct: Double?,
    val netReturn24hPct: Double?,
    val isOutOfSample: Boolean
)

data class BacktestSplitSummary(
    val label: String,
    val candleCount: Int,
    val tradeCount: Int,
    val winRatePct: Double,
    val netReturnPct: Double,
    val maxDrawdownPct: Double,
    val avg3hPct: Double,
    val avg6hPct: Double,
    val avg24hPct: Double,
    val profitFactor: Double
)

data class BacktestResult(
    val config: BacktestConfig,
    val sourceExchange: ExchangeId?,
    val totalCandles: Int,
    val inSample: BacktestSplitSummary,
    val outOfSample: BacktestSplitSummary,
    val equityCurve: List<Double>,
    val trades: List<BacktestTrade>,
    val missingDataMessage: String? = null
)
