package com.example.domain

enum class VolatilityRegime(val label: String, val shortLabel: String) {
    LOW_CALM("Low Volatility · Calm", "CALM"),
    NORMAL_BALANCED("Normal Volatility · Clear", "NORMAL"),
    ELEVATED_CAUTION("Elevated Volatility · Caution", "CAUTION"),
    EXTREME_SPIKE("Extreme Spike · Trading Paused", "SPIKE PAUSE")
}

data class VolatilityRegimeStatus(
    val regime: VolatilityRegime,
    val currentVix: Double,
    val sessionOpenVix: Double,
    val intradayChangePct: Double,
    val cautionThreshold: Double,
    val extremeThreshold: Double,
    val spikeJumpLimitPct: Double,
    val cooldownResumeLevel: Double,
    val sizeMultiplier: Double,
    val allowAutoEntries: Boolean,
    val allowShortVolStrategies: Boolean,
    val filterEnabled: Boolean,
    val pausedByFilter: Boolean,
    val reason: String
)

/**
 * Automated India VIX volatility regime checker with hysteresis cooldown
 * to prevent algo-bot flapping around threshold boundaries.
 */
object VolatilityRegimeEvaluator {

    const val HYSTERESIS_BUFFER = 1.5

    fun evaluate(
        currentVix: Double,
        sessionOpenVix: Double,
        filterEnabled: Boolean,
        cautionThreshold: Double,
        extremeThreshold: Double,
        spikeJumpLimitPct: Double = 18.0,
        wasPausedByVix: Boolean = false
    ): VolatilityRegimeStatus {
        val safeOpen = sessionOpenVix.coerceAtLeast(8.0)
        val safeCaution = cautionThreshold.coerceIn(13.0, 26.0)
        val safeExtreme = extremeThreshold.coerceAtLeast(safeCaution + 2.0).coerceIn(16.0, 40.0)
        val cooldownLevel = (safeExtreme - HYSTERESIS_BUFFER).coerceAtLeast(safeCaution)
        val jumpPct = ((currentVix - safeOpen) / safeOpen) * 100.0

        val rapidSpike = jumpPct >= spikeJumpLimitPct

        if (!filterEnabled) {
            val baseRegime = when {
                currentVix >= safeExtreme -> VolatilityRegime.EXTREME_SPIKE
                currentVix >= safeCaution -> VolatilityRegime.ELEVATED_CAUTION
                currentVix < 12.0 -> VolatilityRegime.LOW_CALM
                else -> VolatilityRegime.NORMAL_BALANCED
            }
            return VolatilityRegimeStatus(
                regime = baseRegime,
                currentVix = currentVix,
                sessionOpenVix = safeOpen,
                intradayChangePct = jumpPct,
                cautionThreshold = safeCaution,
                extremeThreshold = safeExtreme,
                spikeJumpLimitPct = spikeJumpLimitPct,
                cooldownResumeLevel = cooldownLevel,
                sizeMultiplier = 1.0,
                allowAutoEntries = true,
                allowShortVolStrategies = true,
                filterEnabled = false,
                pausedByFilter = false,
                reason = "VIX regime filter is disabled (override active)."
            )
        }

        // Hysteresis check: stay paused until VIX drops below cooldownResumeLevel and spike eases
        val holdCooldown = wasPausedByVix && (currentVix > cooldownLevel || jumpPct >= spikeJumpLimitPct * 0.7)

        val regime = when {
            currentVix >= safeExtreme || rapidSpike || holdCooldown -> VolatilityRegime.EXTREME_SPIKE
            currentVix >= safeCaution -> VolatilityRegime.ELEVATED_CAUTION
            currentVix < 12.0 -> VolatilityRegime.LOW_CALM
            else -> VolatilityRegime.NORMAL_BALANCED
        }

        val (multiplier, allowEntries, allowShortVol, reason) = when (regime) {
            VolatilityRegime.LOW_CALM -> Quad(
                1.0, true, true,
                "Calm tape (VIX ${String.format("%.2f", currentVix)} < 12.0). Full risk allowed; watch option theta."
            )
            VolatilityRegime.NORMAL_BALANCED -> Quad(
                1.0, true, true,
                "Healthy regime (VIX ${String.format("%.2f", currentVix)}). All Alchemist strategies cleared."
            )
            VolatilityRegime.ELEVATED_CAUTION -> Quad(
                0.5, true, false,
                "Elevated volatility (≥ ${String.format("%.1f", safeCaution)}). Sizing scaled to 50%; naked short-vol paused."
            )
            VolatilityRegime.EXTREME_SPIKE -> Quad(
                0.0, false, false,
                when {
                    rapidSpike -> "Rapid VIX surge (+${String.format("%.1f", jumpPct)}% vs open). Auto-trading paused until calm."
                    currentVix >= safeExtreme -> "India VIX ${String.format("%.2f", currentVix)} ≥ ${String.format("%.1f", safeExtreme)} limit. Auto-trading paused."
                    else -> "Cooldown active. Waiting for VIX to fall ≤ ${String.format("%.1f", cooldownLevel)} before resuming."
                }
            )
        }

        return VolatilityRegimeStatus(
            regime = regime,
            currentVix = currentVix,
            sessionOpenVix = safeOpen,
            intradayChangePct = jumpPct,
            cautionThreshold = safeCaution,
            extremeThreshold = safeExtreme,
            spikeJumpLimitPct = spikeJumpLimitPct,
            cooldownResumeLevel = cooldownLevel,
            sizeMultiplier = multiplier,
            allowAutoEntries = allowEntries,
            allowShortVolStrategies = allowShortVol,
            filterEnabled = true,
            pausedByFilter = !allowEntries,
            reason = reason
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
