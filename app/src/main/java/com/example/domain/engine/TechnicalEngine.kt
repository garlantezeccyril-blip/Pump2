package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.ScoreBreakdown
import com.example.domain.model.SignalPhase
import com.example.domain.model.Timeframe
import com.example.domain.model.TimeframeMetrics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object TechnicalEngine {

    fun computeTimeframeMetrics(
        timeframe: Timeframe,
        candles: List<Candle>,
        btcCandles: List<Candle>,
        marketMedianReturnPct: Double
    ): TimeframeMetrics {
        if (candles.size < 35) {
            return TimeframeMetrics(
                timeframe = timeframe,
                candleCount = candles.size,
                rsi14 = 50.0,
                macdLine = 0.0,
                macdSignal = 0.0,
                macdHistogram = 0.0,
                ema20 = candles.lastOrNull()?.close ?: 0.0,
                ema50 = candles.lastOrNull()?.close ?: 0.0,
                adx14 = 0.0,
                plusDi = 0.0,
                minusDi = 0.0,
                supertrendBullish = false,
                atr14 = 0.0,
                atrPct = 0.0,
                bollingerUpper = 0.0,
                bollingerLower = 0.0,
                bollingerWidthPct = 0.0,
                keltnerUpper = 0.0,
                keltnerLower = 0.0,
                isSqueeze = false,
                rvol = 1.0,
                obvSlopePct = 0.0,
                adlSlopePct = 0.0,
                relativeStrengthVsBtcPct = 0.0,
                relativeStrengthVsMarketPct = 0.0,
                priceChangePct = 0.0,
                isMissing = true,
                missingReason = "Bougies ${timeframe.label} insuffisantes (${candles.size}/35 min)"
            )
        }

        val closes = candles.map { it.close }
        val lastClose = closes.last().coerceAtLeast(1e-12)

        val ema20Series = emaSeries(closes, 20)
        val ema50Series = emaSeries(closes, 50)
        val ema20 = ema20Series.last()
        val ema50 = ema50Series.last()

        val rsi14 = computeRsi(closes, 14)
        val (macdLine, macdSignal, macdHist) = computeMacd(closes)
        val atrSeries = computeAtrSeries(candles, 14)
        val atr14 = atrSeries.lastOrNull() ?: 0.0
        val atrPct = (atr14 / lastClose) * 100.0

        // Bollinger Bands (20, 2.0)
        val bbWindow = closes.takeLast(20)
        val bbSma = bbWindow.average()
        val bbStd = stdDev(bbWindow, bbSma)
        val bbUpper = bbSma + 2.0 * bbStd
        val bbLower = bbSma - 2.0 * bbStd
        val bbWidthPct = if (bbSma > 0.0) ((bbUpper - bbLower) / bbSma) * 100.0 else 0.0

        // Keltner Channels (20, 1.5 * ATR14)
        val kcUpper = ema20 + 1.5 * atr14
        val kcLower = ema20 - 1.5 * atr14
        val isSqueeze = bbUpper < kcUpper && bbLower > kcLower

        // ADX(14), +DI, -DI
        val (adx14, plusDi, minusDi) = computeAdx(candles, 14)

        // Supertrend(10, 3.0)
        val supertrendBullish = computeSupertrendBullish(candles, period = 10, multiplier = 3.0)

        // Relative Volume (RVOL) over last 20 closed/active bars
        val recentVol = if (candles.size >= 2) {
            max(candles.last().volume, candles[candles.size - 2].volume * 0.9)
        } else {
            candles.last().volume
        }
        val baselineVolWindow = candles.dropLast(1).takeLast(20).map { it.volume }
        val avgVol = baselineVolWindow.average().coerceAtLeast(1e-9)
        val rvol = (recentVol / avgVol).coerceIn(0.0, 25.0)

        // OBV & ADL normalized slopes over recent 16 bars vs prior 16 bars
        val obvSlopePct = computeObvSlopePct(candles)
        val adlSlopePct = computeAdlSlopePct(candles)

        // Lookback return for relative strength (12 bars on 15m=3h, 12 bars on 1h=12h, 6 bars on 4h=24h)
        val lookbackBars = when (timeframe) {
            Timeframe.M15 -> min(12, candles.size - 1)
            Timeframe.H1 -> min(12, candles.size - 1)
            Timeframe.H4 -> min(6, candles.size - 1)
        }
        val assetReturnPct = pctChange(candles[candles.size - 1 - lookbackBars].close, lastClose)

        val btcReturnPct = if (btcCandles.size > lookbackBars) {
            val btcOld = btcCandles[btcCandles.size - 1 - lookbackBars].close
            val btcNow = btcCandles.last().close
            pctChange(btcOld, btcNow)
        } else {
            0.0
        }

        val rsVsBtc = assetReturnPct - btcReturnPct
        val rsVsMarket = assetReturnPct - marketMedianReturnPct

        return TimeframeMetrics(
            timeframe = timeframe,
            candleCount = candles.size,
            rsi14 = rsi14,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHist,
            ema20 = ema20,
            ema50 = ema50,
            adx14 = adx14,
            plusDi = plusDi,
            minusDi = minusDi,
            supertrendBullish = supertrendBullish,
            atr14 = atr14,
            atrPct = atrPct,
            bollingerUpper = bbUpper,
            bollingerLower = bbLower,
            bollingerWidthPct = bbWidthPct,
            keltnerUpper = kcUpper,
            keltnerLower = kcLower,
            isSqueeze = isSqueeze,
            rvol = rvol,
            obvSlopePct = obvSlopePct,
            adlSlopePct = adlSlopePct,
            relativeStrengthVsBtcPct = rsVsBtc,
            relativeStrengthVsMarketPct = rsVsMarket,
            priceChangePct = assetReturnPct,
            isMissing = false
        )
    }

    fun evaluateAsset(
        metricsByTf: Map<Timeframe, TimeframeMetrics>,
        observedSpreadPct: Double?,
        isOnCoinbase: Boolean,
        availableExchangesCount: Int
    ): EvaluationOutput {
        val m15 = metricsByTf[Timeframe.M15]?.takeIf { !it.isMissing }
        val h1 = metricsByTf[Timeframe.H1]?.takeIf { !it.isMissing }
        val h4 = metricsByTf[Timeframe.H4]?.takeIf { !it.isMissing }
        val available = listOfNotNull(m15, h1, h4)

        if (available.isEmpty()) {
            return EvaluationOutput(
                scoreBreakdown = ScoreBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                phase = SignalPhase.ACCUMULATION,
                reasons = listOf("Données OHLCV insuffisantes pour calculer les indicateurs."),
                falseSignalRisks = listOf("Toutes les fenêtres 15m/1h/4h sont indisponibles."),
                contradictions = emptyList()
            )
        }

        // Multi-timeframe weights: 15m (25%), 1h (45%), 4h (30%), normalized to present timeframes
        val tfWeights = buildList {
            if (m15 != null) add(m15 to 0.25)
            if (h1 != null) add(h1 to 0.45)
            if (h4 != null) add(h4 to 0.30)
        }
        val weightSum = tfWeights.sumOf { it.second }.coerceAtLeast(1e-6)

        fun weightedAvg(selector: (TimeframeMetrics) -> Double): Double =
            tfWeights.sumOf { (m, w) -> selector(m) * w } / weightSum

        // 1. Force relative face à BTC et au marché (30%)
        val avgRsBtc = weightedAvg { it.relativeStrengthVsBtcPct }
        val avgRsMarket = weightedAvg { it.relativeStrengthVsMarketPct }
        val combinedRs = (avgRsBtc * 0.65) + (avgRsMarket * 0.35)
        // Sweet spot before overextension: +0.5% to +8% RS scores strongly; mild penalty if already > +18%
        val rsNorm = when {
            combinedRs <= -3.0 -> 0.05
            combinedRs < 0.0 -> 0.20 + ((combinedRs + 3.0) / 3.0) * 0.20
            combinedRs <= 7.5 -> 0.40 + (combinedRs / 7.5) * 0.58
            combinedRs <= 16.0 -> 0.98 - ((combinedRs - 7.5) / 8.5) * 0.16
            else -> 0.72
        }.coerceIn(0.0, 1.0)
        val rsScore = rsNorm * 30.0

        // 2. Accumulation et OBV (20%)
        val avgObvSlope = weightedAvg { it.obvSlopePct }
        val avgAdlSlope = weightedAvg { it.adlSlopePct }
        val accumSignal = (avgObvSlope * 0.65) + (avgAdlSlope * 0.35)
        val accumNorm = ((accumSignal + 4.0) / 14.0).coerceIn(0.0, 1.0)
        val accumScore = accumNorm * 20.0

        // 3. Compression Bollinger/Keltner et ATR (15%)
        val squeezeCount = available.count { it.isSqueeze }
        val avgBbWidth = weightedAvg { it.bollingerWidthPct }
        val avgAtrPct = weightedAvg { it.atrPct }
        val tightnessNorm = (1.0 - ((avgBbWidth - 2.0) / 10.0)).coerceIn(0.0, 1.0)
        val atrSweetNorm = when {
            avgAtrPct < 0.4 -> 0.5
            avgAtrPct <= 2.4 -> 0.95
            avgAtrPct <= 4.5 -> 0.65
            else -> 0.30
        }
        val squeezeBonus = (squeezeCount.toDouble() / available.size.toDouble()) * 0.55
        val compressionNorm = (squeezeBonus + tightnessNorm * 0.30 + atrSweetNorm * 0.15).coerceIn(0.0, 1.0)
        val compressionScore = compressionNorm * 15.0

        // 4. Momentum RSI/MACD (15%)
        val avgRsi = weightedAvg { it.rsi14 }
        val rsiScoreNorm = when {
            avgRsi < 38.0 -> 0.15
            avgRsi in 48.0..68.0 -> 0.92
            avgRsi in 38.0..48.0 -> 0.45 + ((avgRsi - 38.0) / 10.0) * 0.40
            avgRsi in 68.0..76.0 -> 0.92 - ((avgRsi - 68.0) / 8.0) * 0.30
            else -> 0.42 // overheated
        }
        val macdPositiveRatio = available.count { it.macdHistogram > 0.0 }.toDouble() / available.size
        val macdTrendRatio = available.count { it.macdLine > it.macdSignal }.toDouble() / available.size
        val momentumNorm = (rsiScoreNorm * 0.50 + macdPositiveRatio * 0.30 + macdTrendRatio * 0.20).coerceIn(0.0, 1.0)
        val momentumScore = momentumNorm * 15.0

        // 5. Tendance EMA 20/50, ADX et Supertrend (10%)
        val emaAlignRatio = available.count { it.ema20 > it.ema50 }.toDouble() / available.size
        val supertrendRatio = available.count { it.supertrendBullish }.toDouble() / available.size
        val avgAdx = weightedAvg { it.adx14 }
        val diBullRatio = available.count { it.plusDi > it.minusDi }.toDouble() / available.size
        val adxNorm = ((avgAdx - 12.0) / 22.0).coerceIn(0.0, 1.0)
        val trendNorm = (emaAlignRatio * 0.35 + supertrendRatio * 0.30 + adxNorm * 0.20 + diBullRatio * 0.15).coerceIn(0.0, 1.0)
        val trendScore = trendNorm * 10.0

        // 6. Volume relatif RVOL (10%)
        val maxRvol = available.maxOf { it.rvol }
        val avgRvol = weightedAvg { it.rvol }
        val rvolBlend = avgRvol * 0.65 + maxRvol * 0.35
        val rvolNorm = ((rvolBlend - 0.7) / 2.3).coerceIn(0.0, 1.0)
        val rvolScore = rvolNorm * 10.0

        val totalScore = (rsScore + accumScore + compressionScore + momentumScore + trendScore + rvolScore)
            .coerceIn(0.0, 100.0)

        val breakdown = ScoreBreakdown(
            relativeStrengthScore = rsScore,
            accumulationObvScore = accumScore,
            compressionAtrScore = compressionScore,
            momentumScore = momentumScore,
            trendScore = trendScore,
            rvolScore = rvolScore,
            totalScore = totalScore
        )

        val primary = h1 ?: m15 ?: h4!!
        val priceExtensionAboveEma20Pct = if (primary.ema20 > 0.0) {
            ((available.first().let { 0.0 }) + primary.priceChangePct)
        } else 0.0
        val h1Change = h1?.priceChangePct ?: primary.priceChangePct
        val h4Change = h4?.priceChangePct ?: primary.priceChangePct

        // Classification logic
        val phase = when {
            avgRsi >= 75.0 || h1Change >= 11.0 || h4Change >= 18.0 -> SignalPhase.TROP_TARD
            (primary.rvol >= 1.65 && primary.macdHistogram > 0.0 && primary.supertrendBullish && !primary.isSqueeze && primary.rsi14 in 58.0..74.9) ->
                SignalPhase.BREAKOUT
            (totalScore >= 65.0 && emaAlignRatio >= 0.66 && supertrendRatio >= 0.66 && primary.macdLine > primary.macdSignal) ->
                SignalPhase.SETUP
            ((squeezeCount >= 1 || avgBbWidth < 4.5) && avgRsBtc > 0.4 && (avgObvSlope > 1.0 || maxRvol >= 1.25)) ->
                SignalPhase.PRE_IMPULSION
            else -> SignalPhase.ACCUMULATION
        }

        // Quantitative explanations
        val reasons = buildList {
            add(
                String.format(
                    Locale.US,
                    "Force relative vs BTC : %+.2f%% (vs marché %+.2f%%) sur 15m/1h/4h.",
                    avgRsBtc,
                    avgRsMarket
                )
            )
            if (squeezeCount > 0) {
                val squeezeTfs = available.filter { it.isSqueeze }.joinToString(", ") { it.timeframe.label }
                add("Compression Bollinger/Keltner active sur $squeezeTfs (énergie pré-mouvement).")
            } else {
                add(String.format(Locale.US, "Largeur Bollinger moyenne %.2f%% et ATR %.2f%%.", avgBbWidth, avgAtrPct))
            }
            if (avgObvSlope > 0.5 || avgAdlSlope > 0.5) {
                add(String.format(Locale.US, "Flux acheteur : pente OBV %+.1f%% et ADL %+.1f%%.", avgObvSlope, avgAdlSlope))
            }
            add(
                String.format(
                    Locale.US,
                    "Momentum RSI(14) %.1f, MACD hist %+.5f, RVOL max %.2fx.",
                    avgRsi,
                    primary.macdHistogram,
                    maxRvol
                )
            )
            if (!isOnCoinbase && availableExchangesCount >= 2) {
                add("Actif négocié sur $availableExchangesCount plateformes majeures et absent de Coinbase (potentiel pré-listing).")
            }
        }

        // False signal risks
        val risks = buildList {
            if (avgRvol < 1.0) {
                add(String.format(Locale.US, "Volume relatif faible (RVOL %.2fx < 1.0x) : risque de faux départ sans participation.", avgRvol))
            }
            if (observedSpreadPct != null && observedSpreadPct > 0.25) {
                add(String.format(Locale.US, "Spread inter-plateformes élevé (%.2f%%) augmentant le coût d'exécution.", observedSpreadPct))
            }
            if (avgRsi > 72.0) {
                add(String.format(Locale.US, "RSI tendu (%.1f) : risque de repli à court terme ou chasse aux stops.", avgRsi))
            }
            if (h4 != null && !h4.supertrendBullish) {
                add("Tendance 4h encore baissière (Supertrend 4h rouge) : contre-tendance de fond possible.")
            }
            val missingCount = metricsByTf.values.count { it.isMissing }
            if (missingCount > 0) {
                val missingTfs = metricsByTf.values.filter { it.isMissing }.joinToString(", ") { it.timeframe.label }
                add("Données manquantes sur $missingTfs : score basé uniquement sur les unités disponibles.")
            }
            if (isEmpty()) {
                add("Sensibilité au mouvement brusque de BTC : surveiller la corrélation en 15m.")
            }
        }

        // Contradictions
        val contradictions = buildList {
            if (m15 != null && h4 != null && m15.supertrendBullish != h4.supertrendBullish) {
                val dir15 = if (m15.supertrendBullish) "haussier" else "baissier"
                val dir4 = if (h4.supertrendBullish) "haussier" else "baissier"
                add("Divergence 15m ($dir15) vs 4h ($dir4) sur Supertrend.")
            }
            if (h1 != null && h1.priceChangePct > 2.0 && h1.obvSlopePct < -0.5) {
                add("Prix 1h en hausse mais OBV en baisse (${String.format(Locale.US, "%.1f%%", h1.obvSlopePct)}) : divergence volume.")
            }
            if (h1 != null && h1.ema20 > h1.ema50 && h1.macdHistogram < 0.0) {
                add("EMA20 > EMA50 en 1h mais histogramme MACD négatif (essoufflement temporaire).")
            }
            if (avgRsBtc > 1.5 && avgRvol < 0.9) {
                add("Surperformance vs BTC sans accélération de volume (RVOL < 0.9x).")
            }
        }

        return EvaluationOutput(
            scoreBreakdown = breakdown,
            phase = phase,
            reasons = reasons,
            falseSignalRisks = risks,
            contradictions = contradictions
        )
    }

    data class EvaluationOutput(
        val scoreBreakdown: ScoreBreakdown,
        val phase: SignalPhase,
        val reasons: List<String>,
        val falseSignalRisks: List<String>,
        val contradictions: List<String>
    )

    fun emaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1)
        val result = MutableList(values.size) { values[0] }
        var ema = values[0]
        for (i in values.indices) {
            ema = if (i == 0) values[0] else (values[i] * k) + (ema * (1.0 - k))
            result[i] = ema
        }
        return result
    }

    private fun computeRsi(closes: List<Double>, period: Int = 14): Double {
        if (closes.size <= period) return 50.0
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
        }
        if (avgLoss < 1e-12) return if (avgGain > 0.0) 99.0 else 50.0
        val rs = avgGain / avgLoss
        return (100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0)
    }

    private fun computeMacd(closes: List<Double>): Triple<Double, Double, Double> {
        if (closes.size < 26) return Triple(0.0, 0.0, 0.0)
        val ema12 = emaSeries(closes, 12)
        val ema26 = emaSeries(closes, 26)
        val macdSeries = closes.indices.map { ema12[it] - ema26[it] }
        val signalSeries = emaSeries(macdSeries, 9)
        val m = macdSeries.last()
        val s = signalSeries.last()
        return Triple(m, s, m - s)
    }

    private fun computeAtrSeries(candles: List<Candle>, period: Int = 14): List<Double> {
        if (candles.size < 2) return emptyList()
        val tr = MutableList(candles.size) { 0.0 }
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until candles.size) {
            val prevClose = candles[i - 1].close
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - prevClose), abs(candles[i].low - prevClose))
            )
        }
        val atr = MutableList(candles.size) { tr[0] }
        var current = tr.take(min(period, tr.size)).average()
        for (i in candles.indices) {
            current = if (i < period) {
                tr.subList(0, i + 1).average()
            } else {
                ((current * (period - 1)) + tr[i]) / period
            }
            atr[i] = current
        }
        return atr
    }

    private fun computeAdx(candles: List<Candle>, period: Int = 14): Triple<Double, Double, Double> {
        if (candles.size < period * 2) return Triple(15.0, 20.0, 20.0)
        val trList = mutableListOf<Double>()
        val plusDmList = mutableListOf<Double>()
        val minusDmList = mutableListOf<Double>()

        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val upMove = cur.high - prev.high
            val downMove = prev.low - cur.low
            val plusDm = if (upMove > downMove && upMove > 0) upMove else 0.0
            val minusDm = if (downMove > upMove && downMove > 0) downMove else 0.0
            val tr = max(cur.high - cur.low, max(abs(cur.high - prev.close), abs(cur.low - prev.close)))
            trList.add(tr)
            plusDmList.add(plusDm)
            minusDmList.add(minusDm)
        }

        var smoothTr = trList.take(period).sum()
        var smoothPlus = plusDmList.take(period).sum()
        var smoothMinus = minusDmList.take(period).sum()
        val dxValues = mutableListOf<Double>()
        var lastPlusDi = 0.0
        var lastMinusDi = 0.0

        for (i in period until trList.size) {
            smoothTr = smoothTr - (smoothTr / period) + trList[i]
            smoothPlus = smoothPlus - (smoothPlus / period) + plusDmList[i]
            smoothMinus = smoothMinus - (smoothMinus / period) + minusDmList[i]
            if (smoothTr > 1e-12) {
                lastPlusDi = 100.0 * (smoothPlus / smoothTr)
                lastMinusDi = 100.0 * (smoothMinus / smoothTr)
                val diSum = lastPlusDi + lastMinusDi
                if (diSum > 1e-12) {
                    dxValues.add(100.0 * abs(lastPlusDi - lastMinusDi) / diSum)
                }
            }
        }
        val adx = if (dxValues.size >= period) dxValues.takeLast(period).average() else dxValues.average().takeIf { !it.isNaN() } ?: 15.0
        return Triple(adx.coerceIn(0.0, 100.0), lastPlusDi, lastMinusDi)
    }

    private fun computeSupertrendBullish(
        candles: List<Candle>,
        period: Int = 10,
        multiplier: Double = 3.0
    ): Boolean {
        if (candles.size < period + 2) return false
        val atr = computeAtrSeries(candles, period)
        var upperBand = 0.0
        var lowerBand = 0.0
        var bullish = true

        for (i in candles.indices) {
            val hl2 = (candles[i].high + candles[i].low) / 2.0
            val basicUpper = hl2 + multiplier * atr[i]
            val basicLower = hl2 - multiplier * atr[i]

            if (i == 0) {
                upperBand = basicUpper
                lowerBand = basicLower
                continue
            }

            val prevClose = candles[i - 1].close
            upperBand = if (basicUpper < upperBand || prevClose > upperBand) basicUpper else upperBand
            lowerBand = if (basicLower > lowerBand || prevClose < lowerBand) basicLower else lowerBand

            bullish = if (bullish) {
                candles[i].close >= lowerBand
            } else {
                candles[i].close > upperBand
            }
        }
        return bullish
    }

    private fun computeObvSlopePct(candles: List<Candle>): Double {
        if (candles.size < 20) return 0.0
        val obv = MutableList(candles.size) { 0.0 }
        for (i in 1 until candles.size) {
            obv[i] = when {
                candles[i].close > candles[i - 1].close -> obv[i - 1] + candles[i].volume
                candles[i].close < candles[i - 1].close -> obv[i - 1] - candles[i].volume
                else -> obv[i - 1]
            }
        }
        val totalVol = candles.takeLast(20).sumOf { it.volume }.coerceAtLeast(1e-9)
        val delta = obv.last() - obv[obv.size - 13]
        return ((delta / totalVol) * 100.0).coerceIn(-50.0, 50.0)
    }

    private fun computeAdlSlopePct(candles: List<Candle>): Double {
        if (candles.size < 20) return 0.0
        val adl = MutableList(candles.size) { 0.0 }
        for (i in candles.indices) {
            val c = candles[i]
            val range = (c.high - c.low)
            val mfm = if (range > 1e-12) ((c.close - c.low) - (c.high - c.close)) / range else 0.0
            val mfv = mfm * c.volume
            adl[i] = if (i == 0) mfv else adl[i - 1] + mfv
        }
        val totalVol = candles.takeLast(20).sumOf { it.volume }.coerceAtLeast(1e-9)
        val delta = adl.last() - adl[adl.size - 13]
        return ((delta / totalVol) * 100.0).coerceIn(-50.0, 50.0)
    }

    private fun stdDev(values: List<Double>, mean: Double): Double {
        if (values.isEmpty()) return 0.0
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }

    private fun pctChange(oldVal: Double, newVal: Double): Double {
        if (oldVal <= 1e-12) return 0.0
        return ((newVal - oldVal) / oldVal) * 100.0
    }
}
