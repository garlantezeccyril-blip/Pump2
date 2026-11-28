package com.example.data.network

import com.example.domain.model.Candle
import com.example.domain.model.ExchangeFeedStatus
import com.example.domain.model.ExchangeId
import com.example.domain.model.ExchangeTickerSnapshot
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class MultiExchangeTickerResponse(
    val snapshotsByExchange: Map<ExchangeId, List<ExchangeTickerSnapshot>>,
    val statuses: List<ExchangeFeedStatus>,
    val coinbaseListedBases: Set<String>
)

class ExchangeMarketClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val excludedStableAndLev = setOf(
        "USDT", "USDC", "FDUSD", "TUSD", "USDP", "DAI", "BUSD", "PYUSD", "EUR", "EURC", "USDE", "USD1"
    )

    private fun isExcludedBase(base: String): Boolean {
        if (base in excludedStableAndLev) return true
        return base.endsWith("UP") || base.endsWith("DOWN") || base.endsWith("BULL") || base.endsWith("BEAR")
    }

    private fun normalizeBase(raw: String): String {
        return when (val up = raw.uppercase().trim()) {
            "XBT", "XXBT" -> "BTC"
            "XDG", "XXDG" -> "DOGE"
            "XETH" -> "ETH"
            "XXRP" -> "XRP"
            "XLTC" -> "LTC"
            "XXLM" -> "XLM"
            "XETC" -> "ETC"
            "XZEC" -> "ZEC"
            "XXMR" -> "XMR"
            else -> up
        }
    }

    private fun executeGet(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "IsabellePulse-Android/1.0")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} (${resp.message.ifBlank { "Erreur API" }})")
            }
            return body
        }
    }

    suspend fun fetchAllExchangeTickers(): MultiExchangeTickerResponse = coroutineScope {
        val binanceDeferred = async(Dispatchers.IO) { fetchBinanceTickers() }
        val coinbaseDeferred = async(Dispatchers.IO) { fetchCoinbaseTickers() }
        val krakenDeferred = async(Dispatchers.IO) { fetchKrakenTickers() }
        val okxDeferred = async(Dispatchers.IO) { fetchOkxTickers() }
        val bybitDeferred = async(Dispatchers.IO) { fetchBybitTickers() }
        val kucoinDeferred = async(Dispatchers.IO) { fetchKucoinTickers() }

        val results = listOf(
            binanceDeferred.await(),
            coinbaseDeferred.await(),
            krakenDeferred.await(),
            okxDeferred.await(),
            bybitDeferred.await(),
            kucoinDeferred.await()
        )

        val map = results.associate { it.status.exchange to it.tickers }
        val statuses = results.map { it.status }
        val coinbaseBases = results.firstOrNull { it.status.exchange == ExchangeId.COINBASE }
            ?.tickers?.map { it.baseAsset }?.toSet().orEmpty()

        MultiExchangeTickerResponse(
            snapshotsByExchange = map,
            statuses = statuses,
            coinbaseListedBases = coinbaseBases
        )
    }

    private data class SingleExchangeResult(
        val status: ExchangeFeedStatus,
        val tickers: List<ExchangeTickerSnapshot>
    )

    private fun fetchBinanceTickers(): SingleExchangeResult {
        val start = System.currentTimeMillis()
        return try {
            val raw = executeGet("https://api.binance.com/api/v3/ticker/24hr")
            val arr = JSONArray(raw)
            val list = ArrayList<ExchangeTickerSnapshot>(400)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val symbol = obj.optString("symbol")
                if (!symbol.endsWith("USDT")) continue
                val base = normalizeBase(symbol.removeSuffix("USDT"))
                if (isExcludedBase(base)) continue
                val last = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val bid = obj.optString("bidPrice").toDoubleOrNull()?.takeIf { it > 0.0 }
                val ask = obj.optString("askPrice").toDoubleOrNull()?.takeIf { it > 0.0 }
                val chg = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0
                val vol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0
                list.add(
                    ExchangeTickerSnapshot(
                        exchange = ExchangeId.BINANCE,
                        symbol = symbol,
                        baseAsset = base,
                        quoteAsset = "USDT",
                        lastPrice = last,
                        bidPrice = bid,
                        askPrice = ask,
                        change24hPct = chg,
                        quoteVolume24hUsd = vol
                    )
                )
            }
            SingleExchangeResult(
                ExchangeFeedStatus(ExchangeId.BINANCE, true, list.size, System.currentTimeMillis() - start),
                list
            )
        } catch (e: Exception) {
            SingleExchangeResult(
                ExchangeFeedStatus(
                    ExchangeId.BINANCE,
                    false,
                    0,
                    System.currentTimeMillis() - start,
                    e.message ?: "Indisponible"
                ),
                emptyList()
            )
        }
    }

    private fun fetchCoinbaseTickers(): SingleExchangeResult {
        val start = System.currentTimeMillis()
        return try {
            val raw = executeGet("https://api.coinbase.com/api/v3/brokerage/market/products?product_type=SPOT&limit=500")
            val json = JSONObject(raw)
            val products = json.optJSONArray("products") ?: JSONArray()
            val seen = HashSet<String>()
            val list = ArrayList<ExchangeTickerSnapshot>(300)
            for (i in 0 until products.length()) {
                val obj = products.getJSONObject(i)
                val quote = obj.optString("quote_currency_id").uppercase()
                if (quote != "USD" && quote != "USDC" && quote != "USDT") continue
                val base = normalizeBase(obj.optString("base_currency_id"))
                if (isExcludedBase(base)) continue
                val price = obj.optString("price").toDoubleOrNull() ?: 0.0
                if (price <= 0.0) continue
                // Keep USD primary if duplicated across USD/USDC
                if (!seen.add(base) && quote != "USD") continue
                val chg = obj.optString("price_percentage_change_24h").toDoubleOrNull() ?: 0.0
                val baseVol = obj.optString("volume_24h").toDoubleOrNull() ?: 0.0
                val quoteVol = baseVol * price
                list.add(
                    ExchangeTickerSnapshot(
                        exchange = ExchangeId.COINBASE,
                        symbol = obj.optString("product_id"),
                        baseAsset = base,
                        quoteAsset = quote,
                        lastPrice = price,
                        bidPrice = null,
                        askPrice = null,
                        change24hPct = chg,
                        quoteVolume24hUsd = quoteVol
                    )
                )
            }
            SingleExchangeResult(
                ExchangeFeedStatus(ExchangeId.COINBASE, true, list.size, System.currentTimeMillis() - start),
                list
            )
        } catch (e: Exception) {
            // Fallback to Exchange public /products for exact listing check
            try {
                val raw = executeGet("https://api.exchange.coinbase.com/products")
                val arr = JSONArray(raw)
                val seen = HashSet<String>()
                val list = ArrayList<ExchangeTickerSnapshot>(250)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val quote = obj.optString("quote_currency").uppercase()
                    val status = obj.optString("status")
                    if (status != "online" || (quote != "USD" && quote != "USDC")) continue
                    val base = normalizeBase(obj.optString("base_currency"))
                    if (isExcludedBase(base) || !seen.add(base)) continue
                    list.add(
                        ExchangeTickerSnapshot(
                            exchange = ExchangeId.COINBASE,
                            symbol = obj.optString("id"),
                            baseAsset = base,
                            quoteAsset = quote,
                            lastPrice = 0.0,
                            bidPrice = null,
                            askPrice = null,
                            change24hPct = 0.0,
                            quoteVolume24hUsd = 0.0
                        )
                    )
                }
                SingleExchangeResult(
                    ExchangeFeedStatus(ExchangeId.COINBASE, true, list.size, System.currentTimeMillis() - start),
                    list
                )
            } catch (e2: Exception) {
                SingleExchangeResult(
                    ExchangeFeedStatus(
                        ExchangeId.COINBASE,
                        false,
                        0,
                        System.currentTimeMillis() - start,
                        e2.message ?: e.message ?: "Indisponible"
                    ),
                    emptyList()
                )
            }
        }
    }

    private fun fetchKrakenTickers(): SingleExchangeResult {
        val start = System.currentTimeMillis()
        return try {
            val pairsRaw = executeGet("https://api.kraken.com/0/public/AssetPairs")
            val pairsJson = JSONObject(pairsRaw).optJSONObject("result") ?: JSONObject()
            val pairToBase = HashMap<String, String>()
            val keys = pairsJson.keys()
            while (keys.hasNext()) {
                val pairKey = keys.next()
                val info = pairsJson.optJSONObject(pairKey) ?: continue
                val wsname = info.optString("wsname")
                if (!wsname.endsWith("/USD") && !wsname.endsWith("/USDT")) continue
                val baseRaw = wsname.substringBefore("/")
                val base = normalizeBase(baseRaw)
                if (!isExcludedBase(base)) {
                    pairToBase[pairKey] = base
                }
            }

            val tickerRaw = executeGet("https://api.kraken.com/0/public/Ticker")
            val tickerResult = JSONObject(tickerRaw).optJSONObject("result") ?: JSONObject()
            val list = ArrayList<ExchangeTickerSnapshot>(250)
            val seen = HashSet<String>()
            val tKeys = tickerResult.keys()
            while (tKeys.hasNext()) {
                val pairKey = tKeys.next()
                val base = pairToBase[pairKey] ?: continue
                if (!seen.add(base)) continue
                val obj = tickerResult.optJSONObject(pairKey) ?: continue
                val cArr = obj.optJSONArray("c")
                val aArr = obj.optJSONArray("a")
                val bArr = obj.optJSONArray("b")
                val vArr = obj.optJSONArray("v")
                val last = cArr?.optString(0)?.toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val open = obj.optString("o").toDoubleOrNull() ?: last
                val chg = if (open > 0.0) ((last - open) / open) * 100.0 else 0.0
                val ask = aArr?.optString(0)?.toDoubleOrNull()
                val bid = bArr?.optString(0)?.toDoubleOrNull()
                val volBase24 = vArr?.optString(1)?.toDoubleOrNull() ?: 0.0
                list.add(
                    ExchangeTickerSnapshot(
                        exchange = ExchangeId.KRAKEN,
                        symbol = pairKey,
                        baseAsset = base,
                        quoteAsset = "USD",
                        lastPrice = last,
                        bidPrice = bid,
                        askPrice = ask,
                        change24hPct = chg,
                        quoteVolume24hUsd = volBase24 * last
                    )
                )
            }
            SingleExchangeResult(
                ExchangeFeedStatus(ExchangeId.KRAKEN, true, list.size, System.currentTimeMillis() - start),
                list
            )
        } catch (e: Exception) {
            SingleExchangeResult(
                ExchangeFeedStatus(
                    ExchangeId.KRAKEN,
                    false,
                    0,
                    System.currentTimeMillis() - start,
                    e.message ?: "Indisponible"
                ),
                emptyList()
            )
        }
    }

    private fun fetchOkxTickers(): SingleExchangeResult {
        val start = System.currentTimeMillis()
        return try {
            val raw = executeGet("https://www.okx.com/api/v5/market/tickers?instType=SPOT")
            val json = JSONObject(raw)
            val arr = json.optJSONArray("data") ?: JSONArray()
            val list = ArrayList<ExchangeTickerSnapshot>(350)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val instId = obj.optString("instId")
                if (!instId.endsWith("-USDT")) continue
                val base = normalizeBase(instId.removeSuffix("-USDT"))
                if (isExcludedBase(base)) continue
                val last = obj.optString("last").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val open24 = obj.optString("open24h").toDoubleOrNull() ?: last
                val chg = if (open24 > 0.0) ((last - open24) / open24) * 100.0 else 0.0
                val bid = obj.optString("bidPx").toDoubleOrNull()?.takeIf { it > 0.0 }
                val ask = obj.optString("askPx").toDoubleOrNull()?.takeIf { it > 0.0 }
                val vol = obj.optString("volCcy24h").toDoubleOrNull() ?: 0.0
                list.add(
                    ExchangeTickerSnapshot(
                        exchange = ExchangeId.OKX,
                        symbol = instId,
                        baseAsset = base,
                        quoteAsset = "USDT",
                        lastPrice = last,
                        bidPrice = bid,
                        askPrice = ask,
                        change24hPct = chg,
                        quoteVolume24hUsd = vol
                    )
                )
            }
            SingleExchangeResult(
                ExchangeFeedStatus(ExchangeId.OKX, true, list.size, System.currentTimeMillis() - start),
                list
            )
        } catch (e: Exception) {
            SingleExchangeResult(
                ExchangeFeedStatus(
                    ExchangeId.OKX,
                    false,
                    0,
                    System.currentTimeMillis() - start,
                    e.message ?: "Indisponible"
                ),
                emptyList()
            )
        }
    }

    private fun fetchBybitTickers(): SingleExchangeResult {
        val start = System.currentTimeMillis()
        return try {
            val raw = executeGet("https://api.bybit.com/v5/market/tickers?category=spot")
            val json = JSONObject(raw)
            val arr = json.optJSONObject("result")?.optJSONArray("list") ?: JSONArray()
            val list = ArrayList<ExchangeTickerSnapshot>(400)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val symbol = obj.optString("symbol")
                if (!symbol.endsWith("USDT")) continue
                val base = normalizeBase(symbol.removeSuffix("USDT"))
                if (isExcludedBase(base)) continue
                val last = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val bid = obj.optString("bid1Price").toDoubleOrNull()?.takeIf { it > 0.0 }
                val ask = obj.optString("ask1Price").toDoubleOrNull()?.takeIf { it > 0.0 }
                val chg = (obj.optString("price24hPcnt").toDoubleOrNull() ?: 0.0) * 100.0
                val vol = obj.optString("turnover24h").toDoubleOrNull() ?: 0.0
                list.add(
                    ExchangeTickerSnapshot(
                        exchange = ExchangeId.BYBIT,
                        symbol = symbol,
                        baseAsset = base,
                        quoteAsset = "USDT",
                        lastPrice = last,
                        bidPrice = bid,
                        askPrice = ask,
                        change24hPct = chg,
                        quoteVolume24hUsd = vol
                    )
                )
            }
            SingleExchangeResult(
                ExchangeFeedStatus(ExchangeId.BYBIT, true, list.size, System.currentTimeMillis() - start),
                list
            )
        } catch (e: Exception) {
            SingleExchangeResult(
                ExchangeFeedStatus(
                    ExchangeId.BYBIT,
                    false,
                    0,
                    System.currentTimeMillis() - start,
                    e.message ?: "Indisponible"
                ),
                emptyList()
            )
        }
    }

    private fun fetchKucoinTickers(): SingleExchangeResult {
        val start = System.currentTimeMillis()
        return try {
            val raw = executeGet("https://api.kucoin.com/api/v1/market/allTickers")
            val json = JSONObject(raw)
            val arr = json.optJSONObject("data")?.optJSONArray("ticker") ?: JSONArray()
            val list = ArrayList<ExchangeTickerSnapshot>(400)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val symbol = obj.optString("symbol")
                if (!symbol.endsWith("-USDT")) continue
                val base = normalizeBase(symbol.removeSuffix("-USDT"))
                if (isExcludedBase(base)) continue
                val last = obj.optString("last").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val bid = obj.optString("buy").toDoubleOrNull()?.takeIf { it > 0.0 }
                val ask = obj.optString("sell").toDoubleOrNull()?.takeIf { it > 0.0 }
                val chg = (obj.optString("changeRate").toDoubleOrNull() ?: 0.0) * 100.0
                val vol = obj.optString("volValue").toDoubleOrNull() ?: 0.0
                list.add(
                    ExchangeTickerSnapshot(
                        exchange = ExchangeId.KUCOIN,
                        symbol = symbol,
                        baseAsset = base,
                        quoteAsset = "USDT",
                        lastPrice = last,
                        bidPrice = bid,
                        askPrice = ask,
                        change24hPct = chg,
                        quoteVolume24hUsd = vol
                    )
                )
            }
            SingleExchangeResult(
                ExchangeFeedStatus(ExchangeId.KUCOIN, true, list.size, System.currentTimeMillis() - start),
                list
            )
        } catch (e: Exception) {
            SingleExchangeResult(
                ExchangeFeedStatus(
                    ExchangeId.KUCOIN,
                    false,
                    0,
                    System.currentTimeMillis() - start,
                    e.message ?: "Indisponible"
                ),
                emptyList()
            )
        }
    }

    /**
     * Fetches real OHLCV candles from the highest-priority available exchange for the asset.
     */
    suspend fun fetchCandlesWithFallback(
        baseAsset: String,
        timeframe: Timeframe,
        limit: Int = 160,
        preferredExchanges: List<ExchangeId>,
        krakenPairSymbol: String? = null
    ): Pair<ExchangeId?, List<Candle>> = withContext(Dispatchers.IO) {
        val ordered = (preferredExchanges + listOf(
            ExchangeId.OKX,
            ExchangeId.BYBIT,
            ExchangeId.KUCOIN,
            ExchangeId.BINANCE,
            ExchangeId.COINBASE,
            ExchangeId.KRAKEN
        )).distinct()

        for (ex in ordered) {
            val candles = when (ex) {
                ExchangeId.BINANCE -> runCatching { fetchBinanceCandles(baseAsset, timeframe, limit) }.getOrNull()
                ExchangeId.OKX -> runCatching { fetchOkxCandles(baseAsset, timeframe, limit) }.getOrNull()
                ExchangeId.BYBIT -> runCatching { fetchBybitCandles(baseAsset, timeframe, limit) }.getOrNull()
                ExchangeId.KUCOIN -> runCatching { fetchKucoinCandles(baseAsset, timeframe, limit) }.getOrNull()
                ExchangeId.COINBASE -> runCatching { fetchCoinbaseCandles(baseAsset, timeframe) }.getOrNull()
                ExchangeId.KRAKEN -> {
                    val pair = krakenPairSymbol ?: if (baseAsset == "BTC") "XBTUSD" else "${baseAsset}USD"
                    runCatching { fetchKrakenCandles(pair, timeframe) }.getOrNull()
                }
            }
            if (!candles.isNullOrEmpty() && candles.size >= 40) {
                return@withContext ex to candles.sortedBy { it.timestampMs }
            }
        }
        null to emptyList()
    }

    private fun fetchBinanceCandles(base: String, tf: Timeframe, limit: Int): List<Candle> {
        val interval = when (tf) {
            Timeframe.M15 -> "15m"
            Timeframe.H1 -> "1h"
            Timeframe.H4 -> "4h"
        }
        val raw = executeGet("https://api.binance.com/api/v3/klines?symbol=${base}USDT&interval=$interval&limit=${limit.coerceAtMost(500)}")
        val arr = JSONArray(raw)
        val out = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val k = arr.getJSONArray(i)
            out.add(
                Candle(
                    timestampMs = k.getLong(0),
                    open = k.getString(1).toDouble(),
                    high = k.getString(2).toDouble(),
                    low = k.getString(3).toDouble(),
                    close = k.getString(4).toDouble(),
                    volume = k.getString(5).toDouble()
                )
            )
        }
        return out
    }

    private fun fetchOkxCandles(base: String, tf: Timeframe, limit: Int): List<Candle> {
        val bar = when (tf) {
            Timeframe.M15 -> "15m"
            Timeframe.H1 -> "1H"
            Timeframe.H4 -> "4H"
        }
        val raw = executeGet("https://www.okx.com/api/v5/market/candles?instId=${base}-USDT&bar=$bar&limit=${limit.coerceAtMost(300)}")
        val arr = JSONObject(raw).optJSONArray("data") ?: return emptyList()
        val out = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val k = arr.getJSONArray(i)
            out.add(
                Candle(
                    timestampMs = k.getString(0).toLong(),
                    open = k.getString(1).toDouble(),
                    high = k.getString(2).toDouble(),
                    low = k.getString(3).toDouble(),
                    close = k.getString(4).toDouble(),
                    volume = k.getString(5).toDouble()
                )
            )
        }
        return out.sortedBy { it.timestampMs }
    }

    private fun fetchBybitCandles(base: String, tf: Timeframe, limit: Int): List<Candle> {
        val interval = when (tf) {
            Timeframe.M15 -> "15"
            Timeframe.H1 -> "60"
            Timeframe.H4 -> "240"
        }
        val raw = executeGet("https://api.bybit.com/v5/market/kline?category=spot&symbol=${base}USDT&interval=$interval&limit=${limit.coerceAtMost(300)}")
        val arr = JSONObject(raw).optJSONObject("result")?.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val k = arr.getJSONArray(i)
            out.add(
                Candle(
                    timestampMs = k.getString(0).toLong(),
                    open = k.getString(1).toDouble(),
                    high = k.getString(2).toDouble(),
                    low = k.getString(3).toDouble(),
                    close = k.getString(4).toDouble(),
                    volume = k.getString(5).toDouble()
                )
            )
        }
        return out.sortedBy { it.timestampMs }
    }

    private fun fetchKucoinCandles(base: String, tf: Timeframe, limit: Int): List<Candle> {
        val type = when (tf) {
            Timeframe.M15 -> "15min"
            Timeframe.H1 -> "1hour"
            Timeframe.H4 -> "4hour"
        }
        val nowSec = System.currentTimeMillis() / 1000L
        val startSec = nowSec - (tf.minutes * 60L * limit)
        val raw = executeGet("https://api.kucoin.com/api/v1/market/candles?type=$type&symbol=${base}-USDT&startAt=$startSec&endAt=$nowSec")
        val arr = JSONObject(raw).optJSONArray("data") ?: return emptyList()
        val out = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val k = arr.getJSONArray(i)
            // KuCoin order: [timeSec, open, close, high, low, volume, turnover]
            out.add(
                Candle(
                    timestampMs = k.getString(0).toLong() * 1000L,
                    open = k.getString(1).toDouble(),
                    high = k.getString(3).toDouble(),
                    low = k.getString(4).toDouble(),
                    close = k.getString(2).toDouble(),
                    volume = k.getString(5).toDouble()
                )
            )
        }
        return out.sortedBy { it.timestampMs }
    }

    private fun fetchCoinbaseCandles(base: String, tf: Timeframe): List<Candle> {
        val granularity = if (tf == Timeframe.M15) 900 else 3600
        val raw = executeGet("https://api.exchange.coinbase.com/products/${base}-USD/candles?granularity=$granularity")
        val arr = JSONArray(raw)
        val out = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val k = arr.getJSONArray(i)
            // Coinbase: [timeSec, low, high, open, close, volume]
            out.add(
                Candle(
                    timestampMs = k.getLong(0) * 1000L,
                    open = k.getDouble(3),
                    high = k.getDouble(2),
                    low = k.getDouble(1),
                    close = k.getDouble(4),
                    volume = k.getDouble(5)
                )
            )
        }
        val sorted = out.sortedBy { it.timestampMs }
        if (tf != Timeframe.H4) return sorted
        // Aggregate 1h -> 4h buckets aligned on 4-hour UTC epochs
        return sorted.groupBy { it.timestampMs / (4L * 3600_000L) }
            .toSortedMap()
            .values
            .mapNotNull { group ->
                if (group.isEmpty()) null else Candle(
                    timestampMs = group.first().timestampMs,
                    open = group.first().open,
                    high = group.maxOf { it.high },
                    low = group.minOf { it.low },
                    close = group.last().close,
                    volume = group.sumOf { it.volume }
                )
            }
    }

    private fun fetchKrakenCandles(pair: String, tf: Timeframe): List<Candle> {
        val interval = when (tf) {
            Timeframe.M15 -> 15
            Timeframe.H1 -> 60
            Timeframe.H4 -> 240
        }
        val raw = executeGet("https://api.kraken.com/0/public/OHLC?pair=$pair&interval=$interval")
        val result = JSONObject(raw).optJSONObject("result") ?: return emptyList()
        val keys = result.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key == "last") continue
            val arr = result.optJSONArray(key) ?: continue
            val out = ArrayList<Candle>(arr.length())
            for (i in 0 until arr.length()) {
                val k = arr.getJSONArray(i)
                out.add(
                    Candle(
                        timestampMs = k.getLong(0) * 1000L,
                        open = k.getString(1).toDouble(),
                        high = k.getString(2).toDouble(),
                        low = k.getString(3).toDouble(),
                        close = k.getString(4).toDouble(),
                        volume = k.getString(6).toDouble()
                    )
                )
            }
            return out.sortedBy { it.timestampMs }
        }
        return emptyList()
    }
}
