package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.ChartInstrument
import com.example.domain.ChartTimeframe
import com.example.domain.IndicatorBundle
import com.example.domain.IndicatorSettings
import com.example.domain.TechnicalIndicatorEngine
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateOutlineSubtle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.github.mikephil.charting.charts.CombinedChart
import com.github.mikephil.charting.charts.CombinedChart.DrawOrder
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.LimitLine
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.components.YAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.CandleData
import com.github.mikephil.charting.data.CandleDataSet
import com.github.mikephil.charting.data.CandleEntry
import com.github.mikephil.charting.data.CombinedData
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet
import com.github.mikephil.charting.listener.ChartTouchListener
import com.github.mikephil.charting.listener.OnChartGestureListener
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import java.util.Locale

/**
 * Shared controller holding weak/direct references so panning or zooming the main candlestick
 * chart smoothly synchronizes the RSI and MACD sub-charts along the X-axis.
 */
class SyncedChartGroup {
    var candleChart: CombinedChart? = null
    var rsiChart: LineChart? = null
    var macdChart: CombinedChart? = null
    private var isSyncing = false

    fun syncFrom(source: com.github.mikephil.charting.charts.BarLineChartBase<*>) {
        if (isSyncing) return
        val srcVals = FloatArray(9)
        source.viewPortHandler.matrixTouch.getValues(srcVals)
        val targets = listOfNotNull(candleChart, rsiChart, macdChart).filter { it !== source }
        isSyncing = true
        try {
            val dstVals = FloatArray(9)
            for (target in targets) {
                target.viewPortHandler.matrixTouch.getValues(dstVals)
                dstVals[android.graphics.Matrix.MSCALE_X] = srcVals[android.graphics.Matrix.MSCALE_X]
                dstVals[android.graphics.Matrix.MTRANS_X] = srcVals[android.graphics.Matrix.MTRANS_X]
                target.viewPortHandler.matrixTouch.setValues(dstVals)
                target.viewPortHandler.refresh(target.viewPortHandler.matrixTouch, target, true)
            }
        } finally {
            isSyncing = false
        }
    }

    fun resetViewport(totalBars: Int, visibleCount: Float = 50f) {
        val lastX = (totalBars - 1).coerceAtLeast(0).toFloat()
        listOfNotNull(candleChart, rsiChart, macdChart).forEach { chart ->
            chart.fitScreen()
            if (totalBars > visibleCount.toInt()) {
                chart.setVisibleXRangeMaximum(totalBars.toFloat())
                chart.setVisibleXRangeMinimum(12f)
                chart.zoom(totalBars / visibleCount, 1f, lastX, 0f, YAxis.AxisDependency.RIGHT)
                chart.moveViewToX((lastX - visibleCount).coerceAtLeast(0f))
            }
            chart.invalidate()
        }
    }
}

private fun loadMonoTypeface(context: Context): Typeface {
    return try {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    } catch (_: Exception) {
        Typeface.MONOSPACE
    }
}

@SuppressLint("ClickableViewAccessibility")
private fun attachScrollFriendlyTouch(view: android.view.View) {
    view.setOnTouchListener { v, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
        }
        false
    }
}

private fun attachGestureSync(
    chart: com.github.mikephil.charting.charts.BarLineChartBase<*>,
    syncGroup: SyncedChartGroup
) {
    chart.onChartGestureListener = object : OnChartGestureListener {
        override fun onChartGestureStart(me: MotionEvent?, lastPerformedGesture: ChartTouchListener.ChartGesture?) {}
        override fun onChartGestureEnd(me: MotionEvent?, lastPerformedGesture: ChartTouchListener.ChartGesture?) {
            syncGroup.syncFrom(chart)
        }
        override fun onChartLongPressed(me: MotionEvent?) {}
        override fun onChartDoubleTapped(me: MotionEvent?) {
            syncGroup.syncFrom(chart)
        }
        override fun onChartSingleTapped(me: MotionEvent?) {}
        override fun onChartFling(me1: MotionEvent?, me2: MotionEvent?, velocityX: Float, velocityY: Float) {
            syncGroup.syncFrom(chart)
        }
        override fun onChartScale(me: MotionEvent?, scaleX: Float, scaleY: Float) {
            syncGroup.syncFrom(chart)
        }
        override fun onChartTranslate(me: MotionEvent?, dX: Float, dY: Float) {
            syncGroup.syncFrom(chart)
        }
    }
}

/**
 * Interactive MPAndroidChart Candlestick Chart with Supertrend flip segments & EMA 20/50 overlays.
 */
@Composable
fun PriceSupertrendCandleChart(
    instrument: ChartInstrument,
    timeframe: ChartTimeframe,
    bundle: IndicatorBundle,
    settings: IndicatorSettings,
    syncGroup: SyncedChartGroup,
    onBarSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val bgInt = ObsidianVoid.toArgb()
    val emeraldInt = EmeraldProfit.toArgb()
    val coralInt = CoralLoss.toArgb()
    val cyanInt = CyanInfo.toArgb()
    val goldInt = AlchemistGold.toArgb()
    val gridInt = SlateOutlineSubtle.toArgb()
    val axisTextInt = TextSecondary.toArgb()
    val mutedInt = TextMuted.toArgb()
    val borderInt = SlateOutline.toArgb()

    val scopeKey = "${instrument.id}|${timeframe.name}"

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val mono = loadMonoTypeface(context)
            CombinedChart(context).apply {
                setBackgroundColor(bgInt)
                description.isEnabled = false
                legend.isEnabled = false
                setNoDataText("Loading live candlesticks…")
                setNoDataTextColor(mutedInt)
                setDrawGridBackground(false)
                setDrawBorders(true)
                setBorderColor(borderInt)
                setBorderWidth(0.75f)
                setPinchZoom(false)
                isDoubleTapToZoomEnabled = true
                isScaleXEnabled = true
                isScaleYEnabled = false
                isDragEnabled = true
                isAutoScaleMinMaxEnabled = true
                isHighlightPerTapEnabled = true
                isHighlightPerDragEnabled = true
                drawOrder = arrayOf(DrawOrder.CANDLE, DrawOrder.LINE)
                setExtraOffsets(4f, 6f, 8f, 6f)

                xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    textColor = axisTextInt
                    textSize = 9.5f
                    typeface = mono
                    setDrawGridLines(true)
                    gridColor = gridInt
                    enableGridDashedLine(6f, 6f, 0f)
                    axisLineColor = borderInt
                    granularity = 1f
                    setLabelCount(5, false)
                }
                axisLeft.isEnabled = false
                axisRight.apply {
                    isEnabled = true
                    textColor = axisTextInt
                    textSize = 9.5f
                    typeface = mono
                    setDrawGridLines(true)
                    gridColor = gridInt
                    enableGridDashedLine(6f, 6f, 0f)
                    axisLineColor = borderInt
                    setLabelCount(6, false)
                }

                attachScrollFriendlyTouch(this)
                attachGestureSync(this, syncGroup)
                setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                    override fun onValueSelected(e: Entry?, h: Highlight?) {
                        val idx = e?.x?.toInt()
                        if (idx != null && idx in bundle.candles.indices) {
                            onBarSelected(idx)
                        }
                    }
                    override fun onNothingSelected() {
                        onBarSelected(null)
                    }
                })
                syncGroup.candleChart = this
            }
        },
        update = { chart ->
            syncGroup.candleChart = chart
            val bars = bundle.candles
            if (bars.isEmpty()) return@AndroidView

            // Rebind selection listener safely with fresh candle bounds
            chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: Entry?, h: Highlight?) {
                    val idx = e?.x?.toInt()
                    if (idx != null && idx in bars.indices) onBarSelected(idx)
                }
                override fun onNothingSelected() = onBarSelected(null)
            })

            chart.xAxis.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val idx = value.toInt()
                    return if (idx in bars.indices) {
                        TechnicalIndicatorEngine.formatAxisTime(bars[idx].timestampMs, timeframe.isIntraday)
                    } else ""
                }
            }
            chart.axisRight.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String =
                    String.format(Locale.US, "%,.${instrument.decimals}f", value.toDouble())
            }

            // Candle dataset
            val candleEntries = bars.mapIndexed { idx, bar ->
                CandleEntry(
                    idx.toFloat(),
                    bar.high.toFloat(),
                    bar.low.toFloat(),
                    bar.open.toFloat(),
                    bar.close.toFloat()
                )
            }
            val candleSet = CandleDataSet(candleEntries, instrument.symbol).apply {
                axisDependency = YAxis.AxisDependency.RIGHT
                shadowColorSameAsCandle = true
                shadowWidth = 1.15f
                decreasingColor = coralInt
                decreasingPaintStyle = Paint.Style.FILL
                increasingColor = emeraldInt
                increasingPaintStyle = Paint.Style.FILL
                neutralColor = mutedInt
                barSpace = 0.16f
                setDrawValues(false)
                isHighlightEnabled = true
                highLightColor = goldInt
                highlightLineWidth = 0.9f
                enableDashedHighlightLine(8f, 6f, 0f)
            }

            val lineSets = mutableListOf<ILineDataSet>()

            // EMA 20 & EMA 50 overlays
            if (settings.showEma) {
                buildContinuousLineSet(bundle.ema20, cyanInt, 1.35f, "EMA20")?.let { lineSets.add(it) }
                buildContinuousLineSet(bundle.ema50, goldInt, 1.35f, "EMA50")?.let { lineSets.add(it) }
            }

            // Supertrend overlay split by regime so there are zero diagonal jumps on flip
            if (settings.showSupertrend) {
                var segStart = 0
                val stList = bundle.supertrend
                while (segStart < stList.size) {
                    val first = stList[segStart]
                    if (first == null) {
                        segStart++
                        continue
                    }
                    val bull = first.isBullish
                    val entries = mutableListOf<Entry>()
                    var i = segStart
                    while (i < stList.size && stList[i] != null && stList[i]!!.isBullish == bull) {
                        entries.add(Entry(i.toFloat(), stList[i]!!.value.toFloat()))
                        i++
                    }
                    if (entries.size >= 2) {
                        lineSets.add(
                            LineDataSet(entries, if (bull) "ST+" else "ST-").apply {
                                axisDependency = YAxis.AxisDependency.RIGHT
                                color = if (bull) emeraldInt else coralInt
                                lineWidth = 2.0f
                                setDrawCircles(false)
                                setDrawValues(false)
                                isHighlightEnabled = false
                                mode = LineDataSet.Mode.LINEAR
                            }
                        )
                    }
                    segStart = i
                }
            }

            val combined = CombinedData()
            combined.setData(CandleData(candleSet))
            if (lineSets.isNotEmpty()) {
                combined.setData(LineData(lineSets))
            }

            chart.data = combined
            chart.xAxis.axisMinimum = -0.7f
            chart.xAxis.axisMaximum = bars.size - 0.3f

            val isNewScope = chart.tag != scopeKey
            chart.notifyDataSetChanged()
            if (isNewScope) {
                chart.tag = scopeKey
                chart.fitScreen()
                val visible = 48f
                if (bars.size > visible.toInt()) {
                    chart.setVisibleXRangeMaximum(bars.size.toFloat())
                    chart.setVisibleXRangeMinimum(12f)
                    chart.zoom(bars.size / visible, 1f, (bars.size - 1).toFloat(), 0f, YAxis.AxisDependency.RIGHT)
                    chart.moveViewToX((bars.size - visible).coerceAtLeast(0f))
                }
            }
            chart.invalidate()
        }
    )
}

/**
 * Interactive MPAndroidChart RSI oscillator pane with Overbought (70), Mid (50), and Oversold (30) lines.
 */
@Composable
fun RsiMpChart(
    instrument: ChartInstrument,
    timeframe: ChartTimeframe,
    bundle: IndicatorBundle,
    syncGroup: SyncedChartGroup,
    onBarSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val bgInt = ObsidianVoid.toArgb()
    val cyanInt = CyanInfo.toArgb()
    val emeraldInt = EmeraldProfit.toArgb()
    val coralInt = CoralLoss.toArgb()
    val gridInt = SlateOutlineSubtle.toArgb()
    val axisTextInt = TextSecondary.toArgb()
    val mutedInt = TextMuted.toArgb()
    val borderInt = SlateOutline.toArgb()
    val goldInt = AlchemistGold.toArgb()

    val scopeKey = "${instrument.id}|${timeframe.name}"

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val mono = loadMonoTypeface(context)
            LineChart(context).apply {
                setBackgroundColor(bgInt)
                description.isEnabled = false
                legend.isEnabled = false
                setNoDataText("Calculating RSI…")
                setNoDataTextColor(mutedInt)
                setDrawBorders(true)
                setBorderColor(borderInt)
                setBorderWidth(0.75f)
                setPinchZoom(false)
                isScaleXEnabled = true
                isScaleYEnabled = false
                isDragEnabled = true
                isHighlightPerTapEnabled = true
                isHighlightPerDragEnabled = true
                setExtraOffsets(4f, 4f, 8f, 4f)

                xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    textColor = axisTextInt
                    textSize = 8.5f
                    typeface = mono
                    setDrawLabels(false)
                    setDrawGridLines(true)
                    gridColor = gridInt
                    enableGridDashedLine(6f, 6f, 0f)
                    axisLineColor = borderInt
                }
                axisLeft.isEnabled = false
                axisRight.apply {
                    isEnabled = true
                    axisMinimum = 0f
                    axisMaximum = 100f
                    textColor = axisTextInt
                    textSize = 9f
                    typeface = mono
                    setLabelCount(4, true)
                    setDrawGridLines(false)
                    axisLineColor = borderInt
                    removeAllLimitLines()
                    addLimitLine(LimitLine(70f, "70").apply {
                        lineColor = coralInt
                        lineWidth = 0.9f
                        enableDashedLine(8f, 6f, 0f)
                        textColor = coralInt
                        textSize = 8f
                        labelPosition = LimitLine.LimitLabelPosition.LEFT_TOP
                    })
                    addLimitLine(LimitLine(50f, "").apply {
                        lineColor = borderInt
                        lineWidth = 0.7f
                        enableDashedLine(6f, 6f, 0f)
                    })
                    addLimitLine(LimitLine(30f, "30").apply {
                        lineColor = emeraldInt
                        lineWidth = 0.9f
                        enableDashedLine(8f, 6f, 0f)
                        textColor = emeraldInt
                        textSize = 8f
                        labelPosition = LimitLine.LimitLabelPosition.LEFT_BOTTOM
                    })
                }

                attachScrollFriendlyTouch(this)
                attachGestureSync(this, syncGroup)
                syncGroup.rsiChart = this
            }
        },
        update = { chart ->
            syncGroup.rsiChart = chart
            val bars = bundle.candles
            chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: Entry?, h: Highlight?) {
                    val idx = e?.x?.toInt()
                    if (idx != null && idx in bars.indices) onBarSelected(idx)
                }
                override fun onNothingSelected() = onBarSelected(null)
            })

            val entries = mutableListOf<Entry>()
            bundle.rsi.forEachIndexed { idx, value ->
                if (value != null) entries.add(Entry(idx.toFloat(), value.toFloat()))
            }
            if (entries.isEmpty()) {
                chart.clear()
                return@AndroidView
            }

            val set = LineDataSet(entries, "RSI").apply {
                axisDependency = YAxis.AxisDependency.RIGHT
                color = cyanInt
                lineWidth = 1.6f
                setDrawCircles(false)
                setDrawValues(false)
                setDrawFilled(true)
                fillColor = cyanInt
                fillAlpha = 32
                highLightColor = goldInt
                highlightLineWidth = 0.9f
                enableDashedHighlightLine(8f, 6f, 0f)
            }
            chart.data = LineData(set)
            chart.xAxis.axisMinimum = -0.7f
            chart.xAxis.axisMaximum = bars.size - 0.3f

            val isNewScope = chart.tag != scopeKey
            chart.notifyDataSetChanged()
            if (isNewScope) {
                chart.tag = scopeKey
                syncGroup.candleChart?.let { syncGroup.syncFrom(it) }
            }
            chart.invalidate()
        }
    )
}

/**
 * Interactive MPAndroidChart MACD oscillator pane combining Histogram bars with MACD & Signal lines.
 */
@Composable
fun MacdMpChart(
    instrument: ChartInstrument,
    timeframe: ChartTimeframe,
    bundle: IndicatorBundle,
    syncGroup: SyncedChartGroup,
    onBarSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val bgInt = ObsidianVoid.toArgb()
    val emeraldInt = EmeraldProfit.copy(alpha = 0.72f).toArgb()
    val coralInt = CoralLoss.copy(alpha = 0.72f).toArgb()
    val cyanInt = CyanInfo.toArgb()
    val goldInt = AlchemistGold.toArgb()
    val gridInt = SlateOutlineSubtle.toArgb()
    val axisTextInt = TextSecondary.toArgb()
    val mutedInt = TextMuted.toArgb()
    val borderInt = SlateOutline.toArgb()

    val scopeKey = "${instrument.id}|${timeframe.name}"

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val mono = loadMonoTypeface(context)
            CombinedChart(context).apply {
                setBackgroundColor(bgInt)
                description.isEnabled = false
                legend.isEnabled = false
                setNoDataText("Calculating MACD…")
                setNoDataTextColor(mutedInt)
                setDrawBorders(true)
                setBorderColor(borderInt)
                setBorderWidth(0.75f)
                setPinchZoom(false)
                isScaleXEnabled = true
                isScaleYEnabled = false
                isDragEnabled = true
                isAutoScaleMinMaxEnabled = true
                isHighlightPerTapEnabled = true
                isHighlightPerDragEnabled = true
                drawOrder = arrayOf(DrawOrder.BAR, DrawOrder.LINE)
                setExtraOffsets(4f, 4f, 8f, 4f)

                xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    textColor = axisTextInt
                    textSize = 9f
                    typeface = mono
                    setDrawGridLines(true)
                    gridColor = gridInt
                    enableGridDashedLine(6f, 6f, 0f)
                    axisLineColor = borderInt
                    granularity = 1f
                    setLabelCount(5, false)
                }
                axisLeft.isEnabled = false
                axisRight.apply {
                    isEnabled = true
                    textColor = axisTextInt
                    textSize = 9f
                    typeface = mono
                    setLabelCount(4, false)
                    setDrawGridLines(false)
                    axisLineColor = borderInt
                    removeAllLimitLines()
                    addLimitLine(LimitLine(0f, "").apply {
                        lineColor = borderInt
                        lineWidth = 0.9f
                    })
                }

                attachScrollFriendlyTouch(this)
                attachGestureSync(this, syncGroup)
                syncGroup.macdChart = this
            }
        },
        update = { chart ->
            syncGroup.macdChart = chart
            val bars = bundle.candles
            chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: Entry?, h: Highlight?) {
                    val idx = e?.x?.toInt()
                    if (idx != null && idx in bars.indices) onBarSelected(idx)
                }
                override fun onNothingSelected() = onBarSelected(null)
            })

            chart.xAxis.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val idx = value.toInt()
                    return if (idx in bars.indices) {
                        TechnicalIndicatorEngine.formatAxisTime(bars[idx].timestampMs, timeframe.isIntraday)
                    } else ""
                }
            }

            val barEntries = mutableListOf<BarEntry>()
            val barColors = mutableListOf<Int>()
            val macdEntries = mutableListOf<Entry>()
            val signalEntries = mutableListOf<Entry>()

            bundle.macd.forEachIndexed { idx, pt ->
                if (pt != null) {
                    val h = pt.histogram.toFloat()
                    barEntries.add(BarEntry(idx.toFloat(), h))
                    barColors.add(if (h >= 0f) emeraldInt else coralInt)
                    macdEntries.add(Entry(idx.toFloat(), pt.macd.toFloat()))
                    signalEntries.add(Entry(idx.toFloat(), pt.signal.toFloat()))
                }
            }

            if (macdEntries.isEmpty()) {
                chart.clear()
                return@AndroidView
            }

            val barSet = BarDataSet(barEntries, "Hist").apply {
                axisDependency = YAxis.AxisDependency.RIGHT
                colors = barColors
                setDrawValues(false)
                isHighlightEnabled = false
            }
            val macdSet = LineDataSet(macdEntries, "MACD").apply {
                axisDependency = YAxis.AxisDependency.RIGHT
                color = cyanInt
                lineWidth = 1.55f
                setDrawCircles(false)
                setDrawValues(false)
                highLightColor = goldInt
                highlightLineWidth = 0.8f
            }
            val sigSet = LineDataSet(signalEntries, "Signal").apply {
                axisDependency = YAxis.AxisDependency.RIGHT
                color = goldInt
                lineWidth = 1.3f
                setDrawCircles(false)
                setDrawValues(false)
                isHighlightEnabled = false
            }

            val combined = CombinedData()
            combined.setData(BarData(barSet).apply { barWidth = 0.55f })
            combined.setData(LineData(macdSet, sigSet))

            chart.data = combined
            chart.xAxis.axisMinimum = -0.7f
            chart.xAxis.axisMaximum = bars.size - 0.3f

            val isNewScope = chart.tag != scopeKey
            chart.notifyDataSetChanged()
            if (isNewScope) {
                chart.tag = scopeKey
                syncGroup.candleChart?.let { syncGroup.syncFrom(it) }
            }
            chart.invalidate()
        }
    )
}

private fun buildContinuousLineSet(
    values: List<Double?>,
    colorInt: Int,
    width: Float,
    label: String
): LineDataSet? {
    val entries = mutableListOf<Entry>()
    values.forEachIndexed { idx, v ->
        if (v != null) entries.add(Entry(idx.toFloat(), v.toFloat()))
    }
    if (entries.size < 2) return null
    return LineDataSet(entries, label).apply {
        axisDependency = YAxis.AxisDependency.RIGHT
        color = colorInt
        lineWidth = width
        setDrawCircles(false)
        setDrawValues(false)
        isHighlightEnabled = false
        mode = LineDataSet.Mode.LINEAR
    }
}
