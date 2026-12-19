package com.example

import com.example.domain.AlchemistQuantEngine
import com.example.domain.OiBuildup
import com.example.domain.OptionChainEngine
import com.example.domain.UnderlyingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
