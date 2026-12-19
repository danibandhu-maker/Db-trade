package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.BacktestRunEntity
import com.example.domain.BacktestConfig
import com.example.domain.BacktestEngine
import com.example.domain.BacktestResult
import com.example.domain.HistoricalMarketData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BacktestViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getInstance(application).tradingDao()

    val savedRuns: StateFlow<List<BacktestRunEntity>> = dao.observeBacktestRuns()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _result = MutableStateFlow<BacktestResult?>(null)
    val result: StateFlow<BacktestResult?> = _result.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun runBacktest(config: BacktestConfig, customCsvText: String = "") {
        viewModelScope.launch {
            _isRunning.value = true
            _error.value = null
            try {
                val computed = withContext(Dispatchers.Default) {
                    val (bars, sourceLabel) = if (config.useCustomCsv) {
                        val parsed = HistoricalMarketData.parseCustomCsv(customCsvText)
                        val rows = parsed.getOrElse { throw it }
                        rows to "Custom CSV (${rows.size} rows)"
                    } else {
                        val rows = HistoricalMarketData.getHistoricalBars(
                            underlying = config.underlying,
                            sessions = config.period.sessions
                        )
                        rows to "Sample Historical ${config.underlying.symbol} (${config.period.label})"
                    }
                    BacktestEngine.runBacktest(
                        config = config,
                        bars = bars,
                        dataSourceLabel = sourceLabel
                    )
                }
                _result.value = computed

                dao.insertBacktestRun(
                    BacktestRunEntity(
                        underlying = computed.config.underlying.symbol,
                        strategyId = computed.config.strategy.id,
                        strategyTitle = computed.config.strategy.title,
                        periodLabel = if (computed.config.useCustomCsv) "CSV" else computed.config.period.label,
                        dataSource = computed.dataSourceLabel,
                        fromDate = computed.fromDate,
                        toDate = computed.toDate,
                        startingCapital = computed.config.startingCapital,
                        endingCapital = computed.endingCapital,
                        netPnl = computed.netPnl,
                        totalReturnPct = computed.totalReturnPct,
                        winRatePct = computed.winRatePct,
                        profitFactor = computed.profitFactor,
                        maxDrawdownPct = computed.maxDrawdownPct,
                        sharpeRatio = computed.sharpeRatio,
                        totalTrades = computed.totalTrades,
                        totalCharges = computed.totalCharges
                    )
                )
            } catch (e: Exception) {
                _error.value = e.localizedMessage ?: "Backtest simulation failed."
            } finally {
                _isRunning.value = false
            }
        }
    }

    fun deleteSavedRun(id: Long) {
        viewModelScope.launch {
            dao.deleteBacktestRun(id)
        }
    }

    fun clearError() {
        _error.value = null
    }
}
