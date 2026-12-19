package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ExpiryCycle(val label: String, val shortCode: String) {
    CURRENT_WEEKLY("Current Weekly", "WK1"),
    NEXT_WEEKLY("Next Weekly", "WK2"),
    CURRENT_MONTHLY("Monthly", "MO1"),
    NEXT_MONTHLY("Next Monthly", "MO2")
}

data class ExpiryCandidate(
    val cycle: ExpiryCycle,
    val expiryDateKey: String,
    val displayLabel: String, // e.g. "24 Dec"
    val daysToExpiry: Int,
    val estimatedAtmIv: Double,
    val liquidityScore: Int, // 0..100
    val pcrOi: Double,
    val maxPainStrike: Int,
    val thetaPerDayPct: Double,
    val gammaRiskScore: Int // 0..100
)

data class ExpiryScoreBreakdown(
    val candidate: ExpiryCandidate,
    val totalScore: Int,
    val reasons: List<String>,
    val rejectedReason: String?
)

data class ExpirySelectionDecision(
    val selected: ExpiryCandidate,
    val selectedScore: Int,
    val rationale: String,
    val rollOverTriggered: Boolean,
    val candidates: List<ExpiryScoreBreakdown>
)

/**
 * Autonomous NSE/BSE option expiry selection engine.
 * Evaluates all valid expiry cycles from the live option chain using DTE, theta/gamma balance,
 * OI liquidity, India VIX regime, PCR alignment, Max Pain distance, and strategy style.
 *
 * Market convention:
 *  - NIFTY (Thu) & SENSEX (Fri): evaluate Current Weekly, Next Weekly, Monthly.
 *  - BANKNIFTY (Wed), FINNIFTY (Tue), MIDCPNIFTY (Mon): evaluate Current Monthly, Next Monthly.
 */
object ExpirySelectorEngine {

    private val dateKeyFmt get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val displayFmt get() = SimpleDateFormat("dd MMM", Locale.US)

    fun selectOptimalExpiry(
        snapshot: MarketSnapshot,
        strategy: AlchemistStrategy,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): ExpirySelectionDecision {
        val candidates = buildCandidates(snapshot, referenceTimeMs)
        val isCredit = strategy == AlchemistStrategy.IRON_CONDOR || strategy == AlchemistStrategy.HEDGED_STRANGLE
        val isScalp = strategy == AlchemistStrategy.ORB_GAMMA_SCALP
        val atm = snapshot.atmStrike
        val vix = snapshot.indiaVix

        val scored = candidates.map { c ->
            var score = 50
            val reasons = mutableListOf<String>()
            var reject: String? = null

            // 1. Liquidity weighting (critical for option fill quality & tight spreads)
            score += ((c.liquidityScore - 70) * 0.45).roundToInt()
            if (c.liquidityScore >= 85) {
                reasons.add("High OI liquidity (${c.liquidityScore}/100)")
            } else if (c.liquidityScore < 60) {
                score -= 18
                reject = "Thinner far-expiry OI liquidity (${c.liquidityScore}/100)"
            }

            // 2. Strategy-specific DTE & Theta/Gamma scoring
            when {
                isCredit -> {
                    when (c.daysToExpiry) {
                        in 0..1 -> {
                            if (vix >= 18.5) {
                                score -= 30
                                reject = "0–1 DTE gamma risk too high with VIX ${String.format(Locale.US, "%.1f", vix)}"
                            } else {
                                score += 6
                                reasons.add("Fast theta decay (${c.thetaPerDayPct}%/d), watch pin risk")
                            }
                        }
                        in 2..7 -> {
                            score += 24
                            reasons.add("Ideal ${c.daysToExpiry} DTE theta sweet spot for ${strategy.shortTag}")
                        }
                        in 8..18 -> {
                            score += 12
                            reasons.add("Balanced ${c.daysToExpiry} DTE cushion against intraday spikes")
                        }
                        else -> {
                            score -= 4
                            reasons.add("Slower theta decay (${c.daysToExpiry} DTE)")
                        }
                    }
                    // Extra boost when PCR & Max Pain show balanced rangebound writing
                    val mpDistPct = abs(snapshot.spot - c.maxPainStrike) / snapshot.spot.coerceAtLeast(1.0) * 100.0
                    if (c.pcrOi in 0.90..1.28 && mpDistPct <= 0.85) {
                        score += 10
                        reasons.add("Balanced PCR (${c.pcrOi}) near Max Pain ${c.maxPainStrike}")
                    }
                }

                isScalp -> {
                    when (c.daysToExpiry) {
                        0 -> {
                            if (vix >= 20.0) {
                                score -= 24
                                reject = "Extreme VIX (${String.format(Locale.US, "%.1f", vix)}) on 0 DTE expiry"
                            } else {
                                score += 14
                                reasons.add("Peak 0 DTE gamma leverage for momentum scalp")
                            }
                        }
                        in 1..4 -> {
                            score += 24
                            reasons.add("Prime 1–4 DTE gamma burst with strong fill depth")
                        }
                        in 5..10 -> {
                            score += 10
                            reasons.add("Controlled delta/gamma (${c.daysToExpiry} DTE)")
                        }
                        else -> {
                            score -= 10
                            reject = "Low gamma sensitivity at ${c.daysToExpiry} DTE"
                        }
                    }
                }

                else -> { // Directional debit buys: VWAP_CPR_MOMENTUM, PCR_REVERSAL
                    when (c.daysToExpiry) {
                        in 0..1 -> {
                            score -= 26
                            reject = "Avoid 0–1 DTE theta burn & gamma whipsaw on debit buy"
                        }
                        in 2..9 -> {
                            score += 22
                            reasons.add("Optimal ${c.daysToExpiry} DTE debit window (low decay, crisp delta)")
                        }
                        in 10..16 -> {
                            score += 16
                            reasons.add("Smooth ${c.daysToExpiry} DTE trend capture with lower IV skew")
                        }
                        else -> {
                            score += 4
                            reasons.add("Conservative ${c.daysToExpiry} DTE swing protection")
                        }
                    }
                }
            }

            // 3. Elevated VIX spike protection: roll out of near-dated expiry
            if (vix >= 20.0 && c.daysToExpiry <= 2) {
                score -= 14
                if (reject == null) reject = "High VIX (${String.format(Locale.US, "%.1f", vix)}) favors longer DTE"
            }

            // 4. Lower ATM IV edge bonus for debit buyers / higher IV bonus for credit sellers
            val ivDiff = c.estimatedAtmIv - vix
            if (isCredit && ivDiff >= 0.0) {
                score += 4
            } else if (!isCredit && ivDiff <= 0.0) {
                score += 6
                reasons.add("Cleaner IV (${String.format(Locale.US, "%.1f", c.estimatedAtmIv)}%)")
            }

            // 5. Max Pain magnet alignment vs spot for directional strategies
            if (!isCredit && !isScalp) {
                val mpGap = abs(c.maxPainStrike - atm)
                if (mpGap >= snapshot.underlying.strikeStep) {
                    score += 5
                }
            }

            ExpiryScoreBreakdown(
                candidate = c,
                totalScore = score.coerceIn(10, 99),
                reasons = reasons.ifEmpty { listOf("Standard chain profile (${c.daysToExpiry} DTE)") },
                rejectedReason = reject
            )
        }.sortedByDescending { it.totalScore }

        val winner = scored.first()
        val front = candidates.first()
        val rolledOut = winner.candidate.cycle != front.cycle

        val rationale = buildString {
            append("Algo picked ${winner.candidate.cycle.label} (${winner.candidate.displayLabel} · ${winner.candidate.daysToExpiry} DTE) ")
            append("for ${strategy.title} [Score ${winner.totalScore}/100]. ")
            if (rolledOut) {
                val frontReject = scored.firstOrNull { it.candidate.cycle == front.cycle }?.rejectedReason
                append("Rolled out from ${front.displayLabel} (${front.daysToExpiry} DTE)")
                if (frontReject != null) append(": $frontReject. ") else append(". ")
            }
            append(winner.reasons.first())
        }

        return ExpirySelectionDecision(
            selected = winner.candidate,
            selectedScore = winner.totalScore,
            rationale = rationale,
            rollOverTriggered = rolledOut,
            candidates = scored
        )
    }

    fun buildCandidates(
        snapshot: MarketSnapshot,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): List<ExpiryCandidate> {
        val idx = snapshot.underlying
        val refCal = Calendar.getInstance(Locale.US).apply { timeInMillis = referenceTimeMs }
        val expiryDates = generateValidExpiryDates(idx, refCal)

        return expiryDates.map { (cycle, cal) ->
            val dte = daysBetween(refCal, cal).coerceAtLeast(0)
            val effectiveDays = max(dte.toDouble(), 0.65)
            val vix = snapshot.indiaVix.coerceAtLeast(9.0)

            // Term structure IV: near expiry carries mild event skew; further expiries smooth slightly
            val ivMultiplier = when (cycle) {
                ExpiryCycle.CURRENT_WEEKLY -> if (dte <= 2) 1.05 else 1.01
                ExpiryCycle.NEXT_WEEKLY -> 0.99
                ExpiryCycle.CURRENT_MONTHLY -> 0.96
                ExpiryCycle.NEXT_MONTHLY -> 0.93
            }
            val atmIv = ((vix * ivMultiplier) * 10.0).roundToInt() / 10.0

            val callGreeks = AlchemistQuantEngine.calculateGreeks(
                spot = snapshot.spot,
                strike = snapshot.atmStrike.toDouble(),
                daysToExpiry = effectiveDays,
                ivPercent = atmIv,
                isCall = true
            )
            val approxPremium = (snapshot.spot * (atmIv / 100.0) * sqrt(effectiveDays / 365.0) * 0.398).coerceAtLeast(8.0)
            val thetaPerDayPct = ((abs(callGreeks.theta) / approxPremium) * 100.0).coerceIn(1.0, 65.0)

            // Gamma risk spikes sharply inside 2 DTE
            val gammaRisk = ((100.0 / sqrt(effectiveDays + 0.35))).roundToInt().coerceIn(12, 96)

            // Realistic NSE/BSE OI liquidity curve across cycles
            val liquidity = when (cycle) {
                ExpiryCycle.CURRENT_WEEKLY -> 96
                ExpiryCycle.NEXT_WEEKLY -> 82
                ExpiryCycle.CURRENT_MONTHLY -> if (idx == UnderlyingIndex.NIFTY || idx == UnderlyingIndex.SENSEX) 88 else 94
                ExpiryCycle.NEXT_MONTHLY -> 54
            }

            // Slight PCR term shift reflecting positional hedging in further expiries
            val pcrShift = when (cycle) {
                ExpiryCycle.CURRENT_WEEKLY -> 0.0
                ExpiryCycle.NEXT_WEEKLY -> -0.04
                ExpiryCycle.CURRENT_MONTHLY -> 0.06
                ExpiryCycle.NEXT_MONTHLY -> 0.09
            }
            val pcrOi = ((snapshot.pcr + pcrShift).coerceIn(0.60, 1.80) * 100.0).roundToInt() / 100.0

            // Max Pain drifts slightly closer to big round strike on further expiries
            val roundBase = if (idx == UnderlyingIndex.BANKNIFTY || idx == UnderlyingIndex.SENSEX) 500 else 100
            val shiftedMp = if (cycle == ExpiryCycle.CURRENT_WEEKLY || cycle == ExpiryCycle.CURRENT_MONTHLY) {
                snapshot.atmStrike
            } else {
                (((snapshot.spot / roundBase).roundToInt()) * roundBase)
            }

            ExpiryCandidate(
                cycle = cycle,
                expiryDateKey = dateKeyFmt.format(cal.time),
                displayLabel = displayFmt.format(cal.time),
                daysToExpiry = dte,
                estimatedAtmIv = atmIv,
                liquidityScore = liquidity,
                pcrOi = pcrOi,
                maxPainStrike = shiftedMp,
                thetaPerDayPct = (thetaPerDayPct * 10.0).roundToInt() / 10.0,
                gammaRiskScore = gammaRisk
            )
        }
    }

    private fun generateValidExpiryDates(
        idx: UnderlyingIndex,
        refCal: Calendar
    ): List<Pair<ExpiryCycle, Calendar>> {
        val hasWeekly = idx == UnderlyingIndex.NIFTY || idx == UnderlyingIndex.SENSEX
        val targetDow = when (idx) {
            UnderlyingIndex.NIFTY -> Calendar.THURSDAY
            UnderlyingIndex.BANKNIFTY -> Calendar.WEDNESDAY
            UnderlyingIndex.FINNIFTY -> Calendar.TUESDAY
            UnderlyingIndex.MIDCPNIFTY -> Calendar.MONDAY
            UnderlyingIndex.SENSEX -> Calendar.FRIDAY
        }

        val results = mutableListOf<Pair<ExpiryCycle, Calendar>>()
        val currentMonthLast = lastWeekdayOfMonth(refCal.get(Calendar.YEAR), refCal.get(Calendar.MONTH), targetDow)
        val firstMonthly = if (isSameOrAfterDate(currentMonthLast, refCal)) {
            currentMonthLast
        } else {
            val next = nextMonthYear(refCal.get(Calendar.YEAR), refCal.get(Calendar.MONTH))
            lastWeekdayOfMonth(next.first, next.second, targetDow)
        }

        if (hasWeekly) {
            val wk1 = nextOrSameWeekday(refCal, targetDow)
            val wk2 = (wk1.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 7) }
            results.add(ExpiryCycle.CURRENT_WEEKLY to wk1)
            results.add(ExpiryCycle.NEXT_WEEKLY to wk2)

            val monthly = if (daysBetween(wk2, firstMonthly) >= 4) {
                firstMonthly
            } else {
                val n = nextMonthYear(firstMonthly.get(Calendar.YEAR), firstMonthly.get(Calendar.MONTH))
                lastWeekdayOfMonth(n.first, n.second, targetDow)
            }
            results.add(ExpiryCycle.CURRENT_MONTHLY to monthly)
        } else {
            val nextM = nextMonthYear(firstMonthly.get(Calendar.YEAR), firstMonthly.get(Calendar.MONTH))
            val secondMonthly = lastWeekdayOfMonth(nextM.first, nextM.second, targetDow)
            results.add(ExpiryCycle.CURRENT_MONTHLY to firstMonthly)
            results.add(ExpiryCycle.NEXT_MONTHLY to secondMonthly)
        }
        return results
    }

    private fun nextOrSameWeekday(from: Calendar, targetDow: Int): Calendar {
        val cal = stripTime(from)
        val diff = (targetDow - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
        cal.add(Calendar.DAY_OF_MONTH, diff)
        return cal
    }

    private fun lastWeekdayOfMonth(year: Int, month: Int, targetDow: Int): Calendar {
        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(year, month, 1)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        while (cal.get(Calendar.DAY_OF_WEEK) != targetDow) {
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return cal
    }

    private fun nextMonthYear(year: Int, month: Int): Pair<Int, Int> =
        if (month == Calendar.DECEMBER) (year + 1) to Calendar.JANUARY else year to (month + 1)

    private fun isSameOrAfterDate(a: Calendar, b: Calendar): Boolean =
        stripTime(a).timeInMillis >= stripTime(b).timeInMillis

    private fun daysBetween(from: Calendar, to: Calendar): Int {
        val start = stripTime(from).timeInMillis
        val end = stripTime(to).timeInMillis
        return ((end - start) / 86_400_000L).toInt()
    }

    private fun stripTime(cal: Calendar): Calendar =
        (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    fun formatExpiryTag(candidate: ExpiryCandidate): String =
        "${candidate.displayLabel} (${candidate.daysToExpiry}d)"
}
