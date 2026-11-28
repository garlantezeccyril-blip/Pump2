package com.example.data.ai

import com.example.BuildConfig
import com.example.domain.model.BacktestResult
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.ExchangeFeedStatus
import com.example.domain.model.SignalPhase
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AiEngine(val displayName: String, val modelBadge: String) {
    GEMINI_DEMO("Gemini", "Mode démo (Firebase requis)"),
    OPENAI("OpenAI", "gpt-4o-mini"),
    GROQ("Groq", "llama-3.3-70b-versatile"),
    MULTI_COMPARE("Multi-Moteurs", "Comparaison Cloud")
}

enum class IsabellePromptMode(val label: String) {
    OPPORTUNITIES("Meilleures opportunités"),
    ANALYZE_ASSET("Analyser l'actif"),
    COMPARE_TOP("Comparer le Top 3"),
    CONTRADICTIONS("Détecter contradictions"),
    CUSTOM("Question libre")
}

data class IsabelleAnalysisRequest(
    val engine: AiEngine,
    val mode: IsabellePromptMode,
    val customQuestion: String,
    val focusedAsset: CryptoScanResult?,
    val topAssets: List<CryptoScanResult>,
    val exchangeStatuses: List<ExchangeFeedStatus>,
    val latestBacktest: BacktestResult?
)

data class EngineOutputCard(
    val engineName: String,
    val isDemoPlaceholder: Boolean,
    val isMissingCredentials: Boolean,
    val content: String,
    val errorMessage: String? = null
)

data class IsabelleResponse(
    val mode: IsabellePromptMode,
    val outputs: List<EngineOutputCard>,
    val generatedAtMs: Long = System.currentTimeMillis()
)

interface IsabelleAiRepository {
    fun isOpenAiConfigured(): Boolean
    fun isGroqConfigured(): Boolean
    suspend fun analyze(request: IsabelleAnalysisRequest): IsabelleResponse
}

class MultiEngineIsabelleAiRepository : IsabelleAiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    override fun isOpenAiConfigured(): Boolean {
        val key = BuildConfig.OPENAI_API_KEY.trim()
        return key.isNotBlank() && !key.startsWith("YOUR_") && !key.startsWith("MY_")
    }

    override fun isGroqConfigured(): Boolean {
        val key = BuildConfig.GROQ_API_KEY.trim()
        return key.isNotBlank() && !key.startsWith("YOUR_") && !key.startsWith("MY_")
    }

    override suspend fun analyze(request: IsabelleAnalysisRequest): IsabelleResponse = coroutineScope {
        val groundedDataContext = buildGroundedMarketContext(request)
        val instructionPrompt = buildInstructionPrompt(request, groundedDataContext)

        val cards = when (request.engine) {
            AiEngine.GEMINI_DEMO -> listOf(runGeminiDemoPlaceholder(request))
            AiEngine.OPENAI -> listOf(runOpenAi(instructionPrompt))
            AiEngine.GROQ -> listOf(runGroq(instructionPrompt))
            AiEngine.MULTI_COMPARE -> {
                val gDef = async { runGeminiDemoPlaceholder(request) }
                val oDef = async { runOpenAi(instructionPrompt) }
                val qDef = async { runGroq(instructionPrompt) }
                listOf(gDef.await(), oDef.await(), qDef.await())
            }
        }

        IsabelleResponse(mode = request.mode, outputs = cards)
    }

    private fun runGeminiDemoPlaceholder(request: IsabelleAnalysisRequest): EngineOutputCard {
        val top = request.topAssets.take(5)
        if (top.isEmpty()) {
            return EngineOutputCard(
                engineName = "Gemini (Mode Démonstration)",
                isDemoPlaceholder = true,
                isMissingCredentials = false,
                content = "Aucune donnée de marché scannée disponible pour générer l'analyse d'exemple. Lancez d'abord un scan multi-plateformes."
            )
        }

        val text = buildString {
            appendLine("[RÉPONSE D'EXEMPLE — GEMINI NON CONNECTÉ]")
            appendLine()
            when (request.mode) {
                IsabellePromptMode.ANALYZE_ASSET -> {
                    val asset = request.focusedAsset ?: top.first()
                    appendLine("Synthèse quantitative sur ${asset.displayPair} :")
                    appendLine("• Prix observé : $${formatPrice(asset.priceUsd)} (24h : ${fmtPct(asset.change24hPct)})")
                    appendLine("• Score technique composite : ${String.format(Locale.US, "%.1f", asset.scoreBreakdown.totalScore)}/100 — Phase : ${asset.phase.label}")
                    appendLine("• Couverture : ${asset.availableExchanges.joinToString(", ") { it.displayName }} | Coinbase : ${if (asset.isOnCoinbase) "Listé" else "Absent (Pré-listing potentiel)"}")
                    appendLine()
                    appendLine("Arguments techniques mesurés :")
                    asset.reasons.forEach { appendLine("  - $it") }
                    appendLine()
                    appendLine("Risques de faux signaux :")
                    asset.falseSignalRisks.forEach { appendLine("  - $it") }
                    if (asset.contradictions.isNotEmpty()) {
                        appendLine()
                        appendLine("Contradictions détectées :")
                        asset.contradictions.forEach { appendLine("  - $it") }
                    }
                }
                IsabellePromptMode.COMPARE_TOP -> {
                    val cmp = top.take(3)
                    appendLine("Comparatif réel des ${cmp.size} premiers actifs du scanner :")
                    cmp.forEachIndexed { idx, item ->
                        val h1 = item.timeframeMetrics[Timeframe.H1]
                        appendLine("${idx + 1}. ${item.baseAsset} — Score ${String.format(Locale.US, "%.1f", item.scoreBreakdown.totalScore)}/100 (${item.phase.label})")
                        appendLine("   RS vs BTC (1h) : ${fmtPct(h1?.relativeStrengthVsBtcPct ?: 0.0)} | RVOL : ${String.format(Locale.US, "%.2fx", h1?.rvol ?: 0.0)} | Squeeze : ${if (h1?.isSqueeze == true) "Actif" else "Non"}")
                    }
                }
                IsabellePromptMode.CONTRADICTIONS -> {
                    val withContradictions = top.filter { it.contradictions.isNotEmpty() }
                    appendLine("Audit des contradictions multi-timeframes (15m / 1h / 4h) :")
                    if (withContradictions.isEmpty()) {
                        appendLine("• Aucune divergence critique relevée dans le Top 5 actuel.")
                    } else {
                        withContradictions.forEach { item ->
                            appendLine("• ${item.baseAsset} (${item.phase.label}) :")
                            item.contradictions.forEach { c -> appendLine("   - $c") }
                        }
                    }
                }
                else -> {
                    val earlyStage = top.filter {
                        it.phase == SignalPhase.PRE_IMPULSION || it.phase == SignalPhase.SETUP || it.phase == SignalPhase.ACCUMULATION
                    }
                    appendLine("Opportunités détectées avant extension (données réelles du scan) :")
                    (if (earlyStage.isNotEmpty()) earlyStage else top).take(3).forEachIndexed { i, item ->
                        appendLine("${i + 1}. ${item.baseAsset} — ${item.phase.label} (${String.format(Locale.US, "%.1f", item.scoreBreakdown.totalScore)}/100)")
                        appendLine("   ${item.reasons.firstOrNull().orEmpty()}")
                        if (item.preCoinbaseOpportunity) {
                            appendLine("   Signal multi-plateformes : absent de Coinbase.")
                        }
                    }
                    request.latestBacktest?.let { bt ->
                        appendLine()
                        appendLine("Dernier backtest (${bt.config.baseAsset} ${bt.config.timeframe.label}) : Hors échantillon ${fmtPct(bt.outOfSample.netReturnPct)} (${bt.outOfSample.tradeCount} trades, Drawdown ${String.format(Locale.US, "%.2f%%", bt.outOfSample.maxDrawdownPct)}).")
                    }
                }
            }
        }

        return EngineOutputCard(
            engineName = "Gemini (Exemple local)",
            isDemoPlaceholder = true,
            isMissingCredentials = false,
            content = text.trim()
        )
    }

    private suspend fun runOpenAi(prompt: String): EngineOutputCard {
        if (!isOpenAiConfigured()) {
            return EngineOutputCard(
                engineName = "OpenAI (gpt-4o-mini)",
                isDemoPlaceholder = false,
                isMissingCredentials = true,
                content = "Clé OPENAI_API_KEY absente ou non configurée. Ajoutez OPENAI_API_KEY dans le panneau Secrets d'AI Studio pour activer le moteur cloud OpenAI."
            )
        }
        return callOpenAiCompatibleEndpoint(
            engineName = "OpenAI (gpt-4o-mini)",
            url = "https://api.openai.com/v1/chat/completions",
            apiKey = BuildConfig.OPENAI_API_KEY.trim(),
            model = "gpt-4o-mini",
            userPrompt = prompt
        )
    }

    private suspend fun runGroq(prompt: String): EngineOutputCard {
        if (!isGroqConfigured()) {
            return EngineOutputCard(
                engineName = "Groq (Llama 3.3 70B)",
                isDemoPlaceholder = false,
                isMissingCredentials = true,
                content = "Clé GROQ_API_KEY absente ou non configurée. Ajoutez GROQ_API_KEY dans le panneau Secrets d'AI Studio pour activer le moteur cloud Groq."
            )
        }
        return callOpenAiCompatibleEndpoint(
            engineName = "Groq (Llama 3.3 70B)",
            url = "https://api.groq.com/openai/v1/chat/completions",
            apiKey = BuildConfig.GROQ_API_KEY.trim(),
            model = "llama-3.3-70b-versatile",
            userPrompt = prompt
        )
    }

    private suspend fun callOpenAiCompatibleEndpoint(
        engineName: String,
        url: String,
        apiKey: String,
        model: String,
        userPrompt: String
    ): EngineOutputCard = withContext(Dispatchers.IO) {
        try {
            withTimeout(45_000L) {
                val payload = JSONObject().apply {
                    put("model", model)
                    put("temperature", 0.15)
                    put(
                        "messages",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("role", "system")
                                    put(
                                        "content",
                                        "Tu es ISABELLE AI, analyste quantitatif crypto francophone. Règles strictes : n'invente JAMAIS de prix, d'indicateurs, de volumes ou de performances absents du JSON fourni. Indique toujours les limites, contradictions 15m/1h/4h et risques de faux signaux. Rappelle que le score sur 100 est un indice technique, pas une probabilité. Aucun conseil financier ni trading automatique."
                                    )
                                }
                            )
                            put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put("content", userPrompt)
                                }
                            )
                        }
                    )
                }

                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $apiKey")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val errMsg = "Erreur HTTP ${resp.code} : ${bodyStr.take(220)}"
                        return@withTimeout EngineOutputCard(
                            engineName = engineName,
                            isDemoPlaceholder = false,
                            isMissingCredentials = false,
                            content = "",
                            errorMessage = errMsg
                        )
                    }
                    val content = JSONObject(bodyStr)
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                    if (content.isBlank()) {
                        EngineOutputCard(
                            engineName = engineName,
                            isDemoPlaceholder = false,
                            isMissingCredentials = false,
                            content = "",
                            errorMessage = "Réponse vide renvoyée par $engineName."
                        )
                    } else {
                        EngineOutputCard(
                            engineName = engineName,
                            isDemoPlaceholder = false,
                            isMissingCredentials = false,
                            content = content.trim()
                        )
                    }
                }
            }
        } catch (e: Exception) {
            EngineOutputCard(
                engineName = engineName,
                isDemoPlaceholder = false,
                isMissingCredentials = false,
                content = "",
                errorMessage = e.localizedMessage ?: "Échec de requête vers $engineName."
            )
        }
    }

    private fun buildInstructionPrompt(
        request: IsabelleAnalysisRequest,
        contextJson: String
    ): String {
        val task = when (request.mode) {
            IsabellePromptMode.OPPORTUNITIES ->
                "Identifie les meilleures configurations pré-impulsion ou setup dans les données réelles ci-dessous, en expliquant pourquoi et les risques de faux signaux."
            IsabellePromptMode.ANALYZE_ASSET ->
                "Analyse en détail l'actif ciblé (${request.focusedAsset?.baseAsset ?: "principal"}) à travers 15m, 1h et 4h : structure, squeeze, OBV, RVOL, contradictions et risques."
            IsabellePromptMode.COMPARE_TOP ->
                "Compare objectivement les 3 à 5 premières cryptos du classement sur la base de leurs scores, force relative vs BTC, RVOL, squeeze et présence Coinbase."
            IsabellePromptMode.CONTRADICTIONS ->
                "Liste toutes les contradictions techniques entre 15m, 1h et 4h (tendance, OBV, momentum, spread) et indique les pièges à éviter."
            IsabellePromptMode.CUSTOM ->
                request.customQuestion.ifBlank { "Analyse l'état actuel du scanner crypto." }
        }
        return "$task\n\nDONNÉES RÉELLES DU SCANNER (NE RIEN INVENTER EN DEHORS DE CE BLOC) :\n$contextJson"
    }

    private fun buildGroundedMarketContext(request: IsabelleAnalysisRequest): String {
        val root = JSONObject()
        root.put(
            "exchanges",
            JSONArray().apply {
                request.exchangeStatuses.forEach { st ->
                    put(
                        JSONObject().apply {
                            put("name", st.exchange.displayName)
                            put("online", st.isOnline)
                            put("pairs", st.pairCount)
                            if (st.errorMessage != null) put("error", st.errorMessage)
                        }
                    )
                }
            }
        )
        val targets = (listOfNotNull(request.focusedAsset) + request.topAssets.take(6))
            .distinctBy { it.baseAsset }
        root.put(
            "assets",
            JSONArray().apply {
                targets.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("symbol", item.baseAsset)
                            put("priceUsd", item.priceUsd)
                            put("change24hPct", item.change24hPct)
                            put("volume24hUsd", item.totalVolume24hUsd)
                            put("score100", item.scoreBreakdown.totalScore)
                            put("phase", item.phase.label)
                            put("isOnCoinbase", item.isOnCoinbase)
                            put("preCoinbaseOpportunity", item.preCoinbaseOpportunity)
                            put("exchanges", item.availableExchanges.joinToString(",") { it.displayName })
                            item.observedSpreadPct?.let { put("spreadPct", it) }
                            put("contradictions", JSONArray(item.contradictions))
                            put("risks", JSONArray(item.falseSignalRisks))
                            val tfObj = JSONObject()
                            item.timeframeMetrics.forEach { (tf, m) ->
                                tfObj.put(
                                    tf.label,
                                    JSONObject().apply {
                                        put("missing", m.isMissing)
                                        if (!m.isMissing) {
                                            put("rsi14", m.rsi14)
                                            put("macdHist", m.macdHistogram)
                                            put("adx14", m.adx14)
                                            put("supertrendBull", m.supertrendBullish)
                                            put("squeeze", m.isSqueeze)
                                            put("rvol", m.rvol)
                                            put("obvSlopePct", m.obvSlopePct)
                                            put("rsVsBtcPct", m.relativeStrengthVsBtcPct)
                                        }
                                    }
                                )
                            }
                            put("timeframes", tfObj)
                        }
                    )
                }
            }
        )
        request.latestBacktest?.let { bt ->
            root.put(
                "latestBacktest",
                JSONObject().apply {
                    put("asset", bt.config.baseAsset)
                    put("timeframe", bt.config.timeframe.label)
                    put("inSampleNetPct", bt.inSample.netReturnPct)
                    put("oosNetPct", bt.outOfSample.netReturnPct)
                    put("oosWinRatePct", bt.outOfSample.winRatePct)
                    put("oosMaxDrawdownPct", bt.outOfSample.maxDrawdownPct)
                    put("oosAvg3hPct", bt.outOfSample.avg3hPct)
                    put("oosAvg6hPct", bt.outOfSample.avg6hPct)
                    put("oosAvg24hPct", bt.outOfSample.avg24hPct)
                }
            )
        }
        return root.toString()
    }

    private fun formatPrice(p: Double): String = when {
        p >= 1000.0 -> String.format(Locale.US, "%,.2f", p)
        p >= 1.0 -> String.format(Locale.US, "%.4f", p)
        else -> String.format(Locale.US, "%.6f", p)
    }

    private fun fmtPct(v: Double): String = String.format(Locale.US, "%+.2f%%", v)
}
