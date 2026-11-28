package com.example

import com.example.domain.engine.BacktestEngine
import com.example.domain.engine.TechnicalEngine
import com.example.domain.model.BacktestConfig
import com.example.domain.model.Candle
import com.example.domain.model.ExchangeId
import com.example.domain.model.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class TechnicalAndBacktestUnitTest {

    private fun generateSyntheticSeries(
        count: Int,
        startPrice: Double,
        driftPerBar: Double,
        volBase: Double,
        squeezeTail: Boolean = false
    ): List<Candle> {
        val out = ArrayList<Candle>(count)
        var price = startPrice
        val startTs = 1_700_000_000_000L
        for (i in 0 until count) {
            val wave = sin(i * 0.25) * (if (squeezeTail && i > count - 25) 0.15 else 1.2)
            val open = price
            val close = (price * (1.0 + driftPerBar / 100.0)) + wave
            val spread = if (squeezeTail && i > count - 25) 0.3 else 1.5
            val high = maxOf(open, close) + spread
            val low = minOf(open, close) - spread
            val vol = if (i > count - 4) volBase * 2.1 else volBase
            out.add(
                Candle(
                    timestampMs = startTs + i * 3_600_000L,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol
                )
            )
            price = close
        }
        return out
    }

    @Test
    fun technicalEngine_computesBoundedWeightedScoreAndMetrics() {
        val asset1h = generateSyntheticSeries(120, 100.0, 0.35, 10_000.0, squeezeTail = true)
        val btc1h = generateSyntheticSeries(120, 50_000.0, 0.05, 500_000.0)

        val metrics1h = TechnicalEngine.computeTimeframeMetrics(
            timeframe = Timeframe.H1,
            candles = asset1h,
            btcCandles = btc1h,
            marketMedianReturnPct = 0.5
        )
        assertTrue(!metrics1h.isMissing)
        assertTrue(metrics1h.rvol > 1.3)
        assertTrue(metrics1h.relativeStrengthVsBtcPct > 0.0)

        val eval = TechnicalEngine.evaluateAsset(
            metricsByTf = mapOf(Timeframe.H1 to metrics1h),
            observedSpreadPct = 0.08,
            isOnCoinbase = false,
            availableExchangesCount = 4
        )
        val bd = eval.scoreBreakdown
        val sum = bd.relativeStrengthScore + bd.accumulationObvScore +
            bd.compressionAtrScore + bd.momentumScore + bd.trendScore + bd.rvolScore
        assertEquals(bd.totalScore, sum, 0.001)
        assertTrue(bd.totalScore in 0.0..100.0)
        assertTrue(eval.reasons.isNotEmpty())
    }

    @Test
    fun backtestEngine_enforcesNextCandleEntryAndOutOfSampleSplit() {
        val candles = generateSyntheticSeries(220, 50.0, 0.28, 8_000.0, squeezeTail = false)
        val btc = generateSyntheticSeries(220, 40_000.0, 0.04, 400_000.0, squeezeTail = false)

        val result = BacktestEngine.runBacktest(
            config = BacktestConfig(
                baseAsset = "TEST",
                timeframe = Timeframe.H1,
                feePerSidePct = 0.10,
                spreadPct = 0.06,
                slippagePct = 0.08,
                minScoreThreshold = 50.0,
                inSampleRatio = 0.65
            ),
            candles = candles,
            btcCandles = btc,
            sourceExchange = ExchangeId.OKX
        )

        assertEquals(220, result.totalCandles)
        assertTrue(result.inSample.candleCount > 0)
        assertTrue(result.outOfSample.candleCount > 0)
        // Verify next-candle entry timestamp is strictly after signal timestamp
        result.trades.forEach { t ->
            assertTrue(t.entryTimestampMs > t.signalTimestampMs)
            assertTrue(t.exitTimestampMs > t.entryTimestampMs)
        }
    }
}
