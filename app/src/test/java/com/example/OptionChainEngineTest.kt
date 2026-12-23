package com.example

import com.example.domain.AlchemistQuantEngine
import com.example.domain.ChainSideMode
import com.example.domain.ChainSortMode
import com.example.domain.DeltaBandFilter
import com.example.domain.IvBandFilter
import com.example.domain.Moneyness
import com.example.domain.OiBuildup
import com.example.domain.OptionChainEngine
import com.example.domain.OptionChainFilter
import com.example.domain.OptionSide
import com.example.domain.StrikeRangeFilter
import com.example.domain.UnderlyingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class OptionChainEngineTest {

    @Test
    fun classifyBuildup_mapsAllFourQuadrantsAndNeutral() {
        assertEquals(OiBuildup.LONG_BUILDUP, OptionChainEngine.classifyBuildup(4.2, 12.5))
        assertEquals(OiBuildup.SHORT_COVERING, OptionChainEngine.classifyBuildup(5.0, -8.4))
        assertEquals(OiBuildup.SHORT_BUILDUP, OptionChainEngine.classifyBuildup(-3.8, 15.0))
        assertEquals(OiBuildup.LONG_UNWINDING, OptionChainEngine.classifyBuildup(-6.2, -10.1))
        assertEquals(OiBuildup.NEUTRAL, OptionChainEngine.classifyBuildup(0.2, 0.5))
    }

    @Test
    fun computeMaxPain_findsExactMinimumPayoutStrike() {
        // Strikes 24000, 24100, 24200 with heavy balanced OI centered at 24100
        val strikeOi = listOf(
            Triple(24000, 100L, 500L), // If expiry=24000: PE writers owe (100*500 + 200*100)=70000
            Triple(24100, 500L, 500L), // If expiry=24100: CE owes 100*100=10000, PE owes 100*100=10000 -> 20000 (MIN!)
            Triple(24200, 500L, 100L)  // If expiry=24200: CE owes (200*100 + 100*500)=70000
        )
        val (maxPain, payouts) = OptionChainEngine.computeMaxPain(strikeOi)
        assertEquals(24100, maxPain)
        assertEquals(20000.0, payouts[24100] ?: 0.0, 0.01)
        assertEquals(70000.0, payouts[24000] ?: 0.0, 0.01)
        assertEquals(70000.0, payouts[24200] ?: 0.0, 0.01)
    }

    @Test
    fun buildLiveChain_producesConsistentWallsPcrAndMaxPain() {
        val snap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        val chain = OptionChainEngine.buildLiveChain(snap, strikesEachSide = 5)

        assertEquals(11, chain.rows.size)
        assertEquals(1, chain.rows.count { it.isAtm })
        assertEquals(1, chain.rows.count { it.isMaxPain })
        assertEquals(1, chain.rows.count { it.isCallWall })
        assertEquals(1, chain.rows.count { it.isPutWall })
        assertTrue(chain.pcrOi > 0.4 && chain.pcrOi < 2.2)
        assertTrue(chain.pcrVolume > 0.3 && chain.pcrVolume < 2.5)
        assertTrue(chain.totalCallOi > 0L && chain.totalPutOi > 0L)
        assertTrue(chain.callWallStrike >= chain.putWallStrike)
        assertTrue(chain.rows.any { it.strike == chain.maxPainStrike })
    }

    @Test
    fun formatCompactOi_formatsIndianLakhsAndCrores() {
        assertEquals("2.45Cr", OptionChainEngine.formatCompactOi(24_500_000L))
        assertEquals("18.4L", OptionChainEngine.formatCompactOi(1_840_000L))
        assertEquals("45.0K", OptionChainEngine.formatCompactOi(45_000L))
    }

    @Test
    fun solveImpliedVolatility_recoversInputVolatilityForCallAndPut() {
        val targetIv = 16.5
        val callTheo = OptionChainEngine.calculateTheoreticalOption(
            spot = 24800.0,
            strike = 24800.0,
            daysToExpiry = 5.0,
            ivPercent = targetIv,
            isCall = true
        )
        val solvedCallIv = OptionChainEngine.solveImpliedVolatility(
            marketPrice = callTheo.price,
            spot = 24800.0,
            strike = 24800.0,
            daysToExpiry = 5.0,
            isCall = true
        )
        assertEquals(targetIv, solvedCallIv, 0.3)

        val putTheo = OptionChainEngine.calculateTheoreticalOption(
            spot = 24800.0,
            strike = 24600.0,
            daysToExpiry = 7.0,
            ivPercent = 19.2,
            isCall = false
        )
        val solvedPutIv = OptionChainEngine.solveImpliedVolatility(
            marketPrice = putTheo.price,
            spot = 24800.0,
            strike = 24600.0,
            daysToExpiry = 7.0,
            isCall = false
        )
        assertEquals(19.2, solvedPutIv, 0.4)
        assertTrue(callTheo.greeks.delta in 0.45..0.60)
        assertTrue(putTheo.greeks.delta in -0.45..-0.10)
        assertTrue(callTheo.greeks.gamma > 0.0)
        assertTrue(callTheo.greeks.theta < 0.0)
        assertTrue(callTheo.greeks.vega > 0.0)
    }

    @Test
    fun filterAndSortRows_filtersByStrikeRangeDeltaIvAndMoneyness() {
        val snap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        val chain = OptionChainEngine.buildLiveChain(snap, strikesEachSide = 10)
        assertEquals(21, chain.rows.size)

        val near3 = OptionChainEngine.filterAndSortRows(chain, OptionChainFilter(rangeFilter = StrikeRangeFilter.NEAR_3))
        assertEquals(7, near3.size)

        val itmCalls = OptionChainEngine.filterAndSortRows(chain, OptionChainFilter(rangeFilter = StrikeRangeFilter.ITM_CALLS))
        assertTrue(itmCalls.all { it.strike <= chain.atmStrike })
        assertTrue(itmCalls.all { it.call.moneyness == Moneyness.ITM || it.call.moneyness == Moneyness.ATM })

        val wallsOnly = OptionChainEngine.filterAndSortRows(chain, OptionChainFilter(rangeFilter = StrikeRangeFilter.WALLS))
        assertTrue(wallsOnly.isNotEmpty() && wallsOnly.all { it.isAtm || it.isMaxPain || it.isCallWall || it.isPutWall })

        val bounded = OptionChainEngine.filterAndSortRows(
            chain,
            OptionChainFilter(minStrike = chain.atmStrike - 100, maxStrike = chain.atmStrike + 100)
        )
        assertTrue(bounded.all { it.strike in (chain.atmStrike - 100)..(chain.atmStrike + 100) })

        val deltaFiltered = OptionChainEngine.filterAndSortRows(
            chain,
            OptionChainFilter(deltaBand = DeltaBandFilter.ATM_SCALP, sideMode = ChainSideMode.CALLS_ONLY)
        )
        assertTrue(deltaFiltered.all { abs(it.call.delta) in 0.40..0.65 })

        val ivSorted = OptionChainEngine.filterAndSortRows(
            chain,
            OptionChainFilter(ivBand = IvBandFilter.ANY, sortMode = ChainSortMode.IV)
        )
        assertTrue(ivSorted.first().let { (it.call.iv + it.put.iv) / 2.0 } >= ivSorted.last().let { (it.call.iv + it.put.iv) / 2.0 })
    }

    @Test
    fun computeIvSkewAndTradeSuggestion_produceValidMetricsAndOrder() {
        val snap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.BANKNIFTY]!!
        val chain = OptionChainEngine.buildLiveChain(snap, strikesEachSide = 8)
        val skew = OptionChainEngine.computeIvSkewMetrics(chain)

        assertTrue(skew.avgAtmIv > 8.0)
        assertTrue(skew.maxIv >= skew.minIv)
        assertTrue(skew.putCallSkew25d > -5.0)

        val atmRow = chain.rows.first { it.isAtm }
        val order = OptionChainEngine.buildTradeSuggestionFromLeg(chain, atmRow.call, OptionSide.BUY)
        assertTrue(order.contractSymbol.contains("BANKNIFTY"))
        assertTrue(order.contractSymbol.endsWith("CE"))
        assertTrue(order.stopLoss < order.entryPrice)
        assertTrue(order.targetPrice > order.entryPrice)
    }
}
