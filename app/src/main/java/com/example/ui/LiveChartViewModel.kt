package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.CandleChartDataService
import com.example.domain.CandleBar
import com.example.domain.ChartCatalog
import com.example.domain.ChartInstrument
import com.example.domain.ChartTimeframe
import com.example.domain.IndicatorSettings
import com.example.domain.LiveChartUiState
import com.example.domain.TechnicalIndicatorEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Dedicated ViewModel managing real-time OHLCV candlestick streaming, timeframe switching,
 * indicator parameter tuning, and live RSI / MACD / Supertrend computation.
 */
class LiveChartViewModel(
    private val service: CandleChartDataService = CandleChartDataService()
) : ViewModel() {

    private val _uiState = MutableStateFlow(LiveChartUiState())
    val uiState: StateFlow<LiveChartUiState> = _uiState.asStateFlow()

    private val candleCache = mutableMapOf<String, Pair<List<CandleBar>, String>>()
    private var pollingJob: Job? = null
    private var isScreenVisible = false
    private var isFrozen = false

    fun setScreenActive(active: Boolean) {
        isScreenVisible = active
        if (active) {
            restartPolling()
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    fun setFrozen(frozen: Boolean) {
        isFrozen = frozen
        if (frozen) {
            pollingJob?.cancel()
            pollingJob = null
        } else if (isScreenVisible) {
            restartPolling()
        }
    }

    fun selectInstrumentById(id: String) {
        val next = ChartCatalog.byId(id)
        val current = _uiState.value
        if (next.id == current.instrument.id) {
            if (current.bundle == null && !current.isLoading) {
                refreshNow()
            }
            return
        }
        val cached = candleCache[cacheKey(next.id, current.timeframe)]
        val cachedBundle = cached?.let { TechnicalIndicatorEngine.analyze(it.first, current.settings) }
        _uiState.value = current.copy(
            instrument = next,
            bundle = cachedBundle,
            isLoading = cachedBundle == null,
            errorMessage = null,
            sourceLabel = if (cached != null) "CACHED · ${cached.second}" else "CONNECTING",
            isLive = false
        )
        if (isScreenVisible && !isFrozen) {
            restartPolling()
        } else {
            refreshNow()
        }
    }

    fun selectTimeframe(timeframe: ChartTimeframe) {
        val current = _uiState.value
        if (timeframe == current.timeframe) return
        val cached = candleCache[cacheKey(current.instrument.id, timeframe)]
        val cachedBundle = cached?.let { TechnicalIndicatorEngine.analyze(it.first, current.settings) }
        _uiState.value = current.copy(
            timeframe = timeframe,
            bundle = cachedBundle,
            isLoading = cachedBundle == null,
            errorMessage = null,
            sourceLabel = if (cached != null) "CACHED · ${cached.second}" else "CONNECTING",
            isLive = false
        )
        if (isScreenVisible && !isFrozen) {
            restartPolling()
        } else {
            refreshNow()
        }
    }

    fun updateSettings(transform: (IndicatorSettings) -> IndicatorSettings) {
        val current = _uiState.value
        val nextSettings = transform(current.settings).let { s ->
            val safeFast = s.macdFast.coerceIn(4, 30)
            val safeSlow = s.macdSlow.coerceIn(safeFast + 2, 60)
            s.copy(
                rsiPeriod = s.rsiPeriod.coerceIn(5, 30),
                macdFast = safeFast,
                macdSlow = safeSlow,
                macdSignal = s.macdSignal.coerceIn(3, 20),
                supertrendPeriod = s.supertrendPeriod.coerceIn(5, 25),
                supertrendMultiplier = s.supertrendMultiplier.coerceIn(1.0, 6.0)
            )
        }
        val recomputed = current.bundle?.candles?.takeIf { it.isNotEmpty() }?.let {
            TechnicalIndicatorEngine.analyze(it, nextSettings)
        }
        _uiState.value = current.copy(settings = nextSettings, bundle = recomputed)
    }

    fun refreshNow() {
        viewModelScope.launch {
            fetchAndUpdate(forceShowLoading = _uiState.value.bundle == null)
        }
    }

    private fun restartPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive && isScreenVisible && !isFrozen) {
                fetchAndUpdate(forceShowLoading = _uiState.value.bundle == null)
                val waitMs = _uiState.value.timeframe.refreshIntervalMs
                delay(waitMs)
            }
        }
    }

    private suspend fun fetchAndUpdate(forceShowLoading: Boolean) {
        val snapshot = _uiState.value
        val inst: ChartInstrument = snapshot.instrument
        val tf: ChartTimeframe = snapshot.timeframe
        val key = cacheKey(inst.id, tf)

        _uiState.value = snapshot.copy(
            isLoading = forceShowLoading,
            isRefreshing = true,
            errorMessage = if (forceShowLoading) null else snapshot.errorMessage
        )

        try {
            val result = service.fetchCandles(inst, tf, limit = 120)
            // Ignore stale responses if the user switched instrument/timeframe mid-flight
            val latest = _uiState.value
            if (latest.instrument.id != inst.id || latest.timeframe != tf) return

            if (result.isLive && result.candles.isNotEmpty()) {
                candleCache[key] = result.candles to result.source
                val bundle = TechnicalIndicatorEngine.analyze(result.candles, latest.settings)
                _uiState.value = latest.copy(
                    bundle = bundle,
                    isLoading = false,
                    isRefreshing = false,
                    isLive = true,
                    sourceLabel = "LIVE · ${result.source}",
                    errorMessage = null,
                    lastSyncMs = System.currentTimeMillis()
                )
            } else {
                val fallback = candleCache[key]
                val fallbackBundle = fallback?.let { TechnicalIndicatorEngine.analyze(it.first, latest.settings) }
                    ?: latest.bundle
                _uiState.value = latest.copy(
                    bundle = fallbackBundle,
                    isLoading = false,
                    isRefreshing = false,
                    isLive = false,
                    sourceLabel = if (fallback != null) "CACHED · ${fallback.second}" else "OFFLINE",
                    errorMessage = result.error ?: "Unable to load live candles for ${inst.symbol}."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val latest = _uiState.value
            if (latest.instrument.id == inst.id && latest.timeframe == tf) {
                _uiState.value = latest.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isLive = false,
                    sourceLabel = if (latest.bundle != null) "CACHED" else "OFFLINE",
                    errorMessage = "Feed error: ${e.message ?: "network issue"}"
                )
            }
        }
    }

    private fun cacheKey(id: String, tf: ChartTimeframe): String = "$id|${tf.name}"

    override fun onCleared() {
        pollingJob?.cancel()
        super.onCleared()
    }
}
