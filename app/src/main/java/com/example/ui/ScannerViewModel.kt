package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiEngine
import com.example.data.ai.IsabelleAiRepository
import com.example.data.ai.IsabelleAnalysisRequest
import com.example.data.ai.IsabellePromptMode
import com.example.data.ai.IsabelleResponse
import com.example.data.ai.MultiEngineIsabelleAiRepository
import com.example.data.local.AlertRuleEntity
import com.example.data.local.AppDatabase
import com.example.data.local.BacktestRecordEntity
import com.example.data.local.DetectionHistoryEntity
import com.example.data.local.ScannerLocalRepository
import com.example.data.repository.FullMarketScanSnapshot
import com.example.data.repository.ScannerRepository
import com.example.domain.model.BacktestConfig
import com.example.domain.model.BacktestResult
import com.example.domain.model.CryptoScanResult
import com.example.domain.model.SignalPhase
import com.example.domain.model.Timeframe
import com.example.util.AlertNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ScannerFilter(val label: String) {
    ALL("Tous"),
    PRE_COINBASE("Hors Coinbase"),
    PRE_IMPULSION("Pré-impulsion"),
    SETUP("Setup"),
    BREAKOUT("Breakout"),
    ACCUMULATION("Accumulation"),
    TROP_TARD("Trop tard")
}

sealed interface ScannerUiState {
    data object Loading : ScannerUiState
    data class Ready(val snapshot: FullMarketScanSnapshot) : ScannerUiState
    data class Error(val message: String) : ScannerUiState
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Success(val response: IsabelleResponse) : AiUiState
    data class Error(val message: String) : AiUiState
}

sealed interface BacktestUiState {
    data object Idle : BacktestUiState
    data object Running : BacktestUiState
    data class Ready(val result: BacktestResult) : BacktestUiState
    data class Error(val message: String) : BacktestUiState
}

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val scannerRepository = ScannerRepository()
    private val localRepository = ScannerLocalRepository(AppDatabase.getInstance(application))
    private val aiRepository: IsabelleAiRepository = MultiEngineIsabelleAiRepository()

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Loading)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _autoRefreshEnabled = MutableStateFlow(false)
    val autoRefreshEnabled: StateFlow<Boolean> = _autoRefreshEnabled.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(ScannerFilter.ALL)
    val selectedFilter: StateFlow<ScannerFilter> = _selectedFilter.asStateFlow()

    private val _selectedAssetSymbol = MutableStateFlow<String?>(null)
    val selectedAssetSymbol: StateFlow<String?> = _selectedAssetSymbol.asStateFlow()

    private val _selectedEngine = MutableStateFlow(
        when {
            aiRepository.isGroqConfigured() -> AiEngine.GROQ
            aiRepository.isOpenAiConfigured() -> AiEngine.OPENAI
            else -> AiEngine.GEMINI_DEMO
        }
    )
    val selectedEngine: StateFlow<AiEngine> = _selectedEngine.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _backtestConfig = MutableStateFlow(BacktestConfig(baseAsset = "ETH"))
    val backtestConfig: StateFlow<BacktestConfig> = _backtestConfig.asStateFlow()

    private val _backtestState = MutableStateFlow<BacktestUiState>(BacktestUiState.Idle)
    val backtestState: StateFlow<BacktestUiState> = _backtestState.asStateFlow()

    val alertRules: StateFlow<List<AlertRuleEntity>> = localRepository.alertRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detectionHistory: StateFlow<List<DetectionHistoryEntity>> = localRepository.detectionHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backtestHistory: StateFlow<List<BacktestRecordEntity>> = localRepository.backtestHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openAiConfigured: Boolean get() = aiRepository.isOpenAiConfigured()
    val groqConfigured: Boolean get() = aiRepository.isGroqConfigured()

    private var autoScanJob: Job? = null

    init {
        viewModelScope.launch {
            localRepository.ensureDefaultRulesIfEmpty()
        }
        refreshMarketScan()
    }

    fun refreshMarketScan(forceCustomSymbol: String? = null) {
        viewModelScope.launch {
            val hadData = _scannerState.value is ScannerUiState.Ready
            if (!hadData) _scannerState.value = ScannerUiState.Loading
            _isRefreshing.value = true
            try {
                val query = forceCustomSymbol ?: _searchQuery.value.takeIf { it.isNotBlank() }
                val snapshot = scannerRepository.runFullMarketScan(customSymbolQuery = query)
                if (snapshot.globalError != null && snapshot.results.isEmpty()) {
                    _scannerState.value = ScannerUiState.Error(snapshot.globalError)
                } else {
                    _scannerState.value = ScannerUiState.Ready(snapshot)
                    if (_selectedAssetSymbol.value == null && snapshot.results.isNotEmpty()) {
                        val first = snapshot.results.first()
                        _selectedAssetSymbol.value = first.baseAsset
                        _backtestConfig.update { it.copy(baseAsset = first.baseAsset) }
                    }
                    val triggered = localRepository.recordMatchingDetections(snapshot.results)
                    if (triggered.isNotEmpty()) {
                        AlertNotifier.notifyDetections(getApplication(), triggered)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!hadData) {
                    _scannerState.value = ScannerUiState.Error(
                        e.localizedMessage ?: "Erreur lors de la collecte multi-plateformes."
                    )
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun toggleAutoRefresh(enabled: Boolean) {
        _autoRefreshEnabled.value = enabled
        autoScanJob?.cancel()
        if (enabled) {
            autoScanJob = viewModelScope.launch {
                while (isActive) {
                    delay(45_000L)
                    if (!_isRefreshing.value) {
                        refreshMarketScan()
                    }
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: ScannerFilter) {
        _selectedFilter.value = filter
    }

    fun selectAsset(baseAsset: String) {
        _selectedAssetSymbol.value = baseAsset
        _backtestConfig.update { it.copy(baseAsset = baseAsset) }
    }

    fun currentScanResults(): List<CryptoScanResult> {
        return (_scannerState.value as? ScannerUiState.Ready)?.snapshot?.results.orEmpty()
    }

    fun getAssetBySymbol(symbol: String): CryptoScanResult? {
        return currentScanResults().firstOrNull { it.baseAsset.equals(symbol, ignoreCase = true) }
    }

    fun setAiEngine(engine: AiEngine) {
        _selectedEngine.value = engine
    }

    fun runIsabelleAnalysis(
        mode: IsabellePromptMode,
        customQuestion: String = "",
        focusSymbol: String? = null
    ) {
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val ready = _scannerState.value as? ScannerUiState.Ready
                val assets = ready?.snapshot?.results.orEmpty()
                val focused = (focusSymbol ?: _selectedAssetSymbol.value)?.let { sym ->
                    assets.firstOrNull { it.baseAsset.equals(sym, ignoreCase = true) }
                } ?: assets.firstOrNull()

                val latestBt = (_backtestState.value as? BacktestUiState.Ready)?.result
                val response = aiRepository.analyze(
                    IsabelleAnalysisRequest(
                        engine = _selectedEngine.value,
                        mode = mode,
                        customQuestion = customQuestion,
                        focusedAsset = focused,
                        topAssets = assets,
                        exchangeStatuses = ready?.snapshot?.exchangeStatuses.orEmpty(),
                        latestBacktest = latestBt
                    )
                )
                _aiState.value = AiUiState.Success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "Erreur ISABELLE AI.")
            }
        }
    }

    fun updateBacktestConfig(transform: (BacktestConfig) -> BacktestConfig) {
        _backtestConfig.update(transform)
    }

    fun runBacktest(customAsset: String? = null) {
        viewModelScope.launch {
            if (customAsset != null) {
                _backtestConfig.update { it.copy(baseAsset = customAsset) }
            }
            val cfg = _backtestConfig.value
            _backtestState.value = BacktestUiState.Running
            try {
                val ready = _scannerState.value as? ScannerUiState.Ready
                val existing = ready?.snapshot?.results?.firstOrNull {
                    it.baseAsset.equals(cfg.baseAsset, ignoreCase = true)
                }
                val btcMap = if (ready != null) {
                    mapOf(
                        Timeframe.M15 to ready.snapshot.btcCandles15m,
                        Timeframe.H1 to ready.snapshot.btcCandles1h,
                        Timeframe.H4 to ready.snapshot.btcCandles4h
                    )
                } else emptyMap()

                val result = scannerRepository.runHistoricalBacktest(cfg, existing, btcMap)
                _backtestState.value = BacktestUiState.Ready(result)
                localRepository.saveBacktestResult(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backtestState.value = BacktestUiState.Error(
                    e.localizedMessage ?: "Échec du backtest sur données réelles."
                )
            }
        }
    }

    fun addAlertRule(
        name: String,
        assetFilter: String,
        minScore: Double,
        targetPhase: String,
        minRvol: Double,
        onlyPreCoinbase: Boolean
    ) {
        viewModelScope.launch {
            localRepository.addRule(
                AlertRuleEntity(
                    name = name.trim().ifBlank { "Règle Score >= ${minScore.toInt()}" },
                    baseAssetFilter = assetFilter.trim().uppercase(),
                    minScore = minScore,
                    targetPhase = targetPhase,
                    minRvol = minRvol,
                    onlyPreCoinbase = onlyPreCoinbase,
                    notificationsEnabled = true,
                    isActive = true
                )
            )
        }
    }

    fun toggleAlertRule(id: Int, active: Boolean) {
        viewModelScope.launch {
            localRepository.toggleRule(id, active)
        }
    }

    fun deleteAlertRule(id: Int) {
        viewModelScope.launch {
            localRepository.deleteRule(id)
        }
    }

    fun clearDetectionHistory() {
        viewModelScope.launch {
            localRepository.clearHistory()
        }
    }

    fun filteredResults(snapshot: FullMarketScanSnapshot): List<CryptoScanResult> {
        val q = _searchQuery.value.trim().uppercase()
        val filter = _selectedFilter.value
        return snapshot.results.filter { item ->
            val qMatch = q.isBlank() || item.baseAsset.contains(q)
            val fMatch = when (filter) {
                ScannerFilter.ALL -> true
                ScannerFilter.PRE_COINBASE -> item.preCoinbaseOpportunity
                ScannerFilter.PRE_IMPULSION -> item.phase == SignalPhase.PRE_IMPULSION
                ScannerFilter.SETUP -> item.phase == SignalPhase.SETUP
                ScannerFilter.BREAKOUT -> item.phase == SignalPhase.BREAKOUT
                ScannerFilter.ACCUMULATION -> item.phase == SignalPhase.ACCUMULATION
                ScannerFilter.TROP_TARD -> item.phase == SignalPhase.TROP_TARD
            }
            qMatch && fMatch
        }
    }
}
