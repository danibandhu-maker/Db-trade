package com.example.data.ai

import android.util.Log
import com.example.data.local.AlchemistSignalEntity
import com.example.data.local.TradeOrderEntity
import com.example.domain.AlchemistStrategy
import com.example.domain.ExpirySelectionDecision
import com.example.domain.ExpirySelectorEngine
import com.example.domain.FormatUtils
import com.example.domain.MarketSnapshot
import com.example.domain.OptionChainAiInsight
import com.example.domain.OptionChainEngine
import com.example.domain.OptionChainSnapshot
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AlchemistAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

/**
 * Gemini-powered Indian Options Alchemist AI engine via Firebase AI Logic.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) and structured JSON schema outputs.
 */
class AlchemistAiService {

    private val signalSchema = Schema.obj(
        properties = mapOf(
            "bias" to Schema.enumeration(
                values = listOf("BULLISH", "BEARISH", "RANGEBOUND"),
                description = "Intraday directional bias for the underlying index."
            ),
            "confidence" to Schema.integer(description = "Signal conviction percentage between 40 and 95."),
            "marketRegime" to Schema.string(description = "Short market regime label e.g. Trending Breakout, Theta Compression, Mean Reversion."),
            "contractSymbol" to Schema.string(description = "Readable NSE/BSE option contract symbol e.g. NIFTY 24800 CE or NIFTY 24650PE/24950CE IC."),
            "optionType" to Schema.enumeration(
                values = listOf("CE", "PE", "IC", "STRANGLE"),
                description = "Option instrument type."
            ),
            "strike" to Schema.integer(description = "Primary strike price as an integer."),
            "side" to Schema.enumeration(
                values = listOf("BUY", "SELL"),
                description = "BUY for directional debit trades, SELL for hedged credit structures."
            ),
            "entryPrice" to Schema.double(description = "Planned option premium entry price in INR."),
            "stopLoss" to Schema.double(description = "Strict stop-loss premium price in INR."),
            "targetPrice" to Schema.double(description = "Target exit premium price in INR."),
            "legsSummary" to Schema.string(description = "Concise exact legs with strike prices and hedge note."),
            "keyLevels" to Schema.string(description = "Support, Resistance, Pivot/VWAP levels."),
            "rationale" to Schema.string(description = "3 concise sentences explaining the Alchemist trade thesis based on OI, PCR, VIX, and VWAP."),
            "riskWarning" to Schema.string(description = "Specific volatility, theta, or event risk caveat."),
            "whatsappSummary" to Schema.string(description = "Compact 3-line alert ready for WhatsApp.")
        )
    )

    private fun signalConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = signalSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are Alchemist Algo Desk, an institutional Indian NSE/BSE index options quantitative analyst. " +
                "Always prioritize capital preservation, strict stop-loss discipline, realistic NSE/BSE option premiums, " +
                "and defined-risk setups. Never promise guaranteed profits."
        )
    }

    private val primarySignalModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = signalConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackSignalModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = signalConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryCommentaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = textConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val optionChainSchema = Schema.obj(
        properties = mapOf(
            "headlineBias" to Schema.enumeration(
                values = listOf("BULLISH", "BEARISH", "RANGEBOUND"),
                description = "Overall directional bias inferred from option chain OI walls, PCR, and buildup."
            ),
            "confidence" to Schema.integer(description = "Conviction score between 40 and 95."),
            "maxPainMagnetNote" to Schema.string(description = "1 concise sentence explaining whether spot is likely pulled toward Max Pain or breaking away."),
            "pcrInterpretation" to Schema.string(description = "1 concise sentence interpreting PCR (OI), PCR (Volume), and PCR (Change in OI) divergence."),
            "oiBuildupSummary" to Schema.string(description = "2 crisp sentences summarizing where Call/Put writing, Long Buildup, or Short Covering concentrate."),
            "keyLevels" to Schema.string(description = "Support wall, Resistance wall, and Max Pain pivot."),
            "actionableSetup" to Schema.string(description = "Specific disciplined options strategy idea with approximate strikes."),
            "riskNote" to Schema.string(description = "Key invalidation strike or volatility/gamma risk.")
        )
    )

    private fun chainConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = optionChainSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryChainModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = chainConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackChainModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = chainConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackCommentaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    suspend fun analyzeMarket(
        snapshot: MarketSnapshot,
        strategy: AlchemistStrategy,
        allocatedCapital: Double,
        maxRiskPct: Double,
        userContextNote: String = ""
    ): AlchemistSignalEntity {
        val expiryDecision = ExpirySelectorEngine.selectOptimalExpiry(snapshot, strategy)
        val prompt = buildString {
            appendLine("Analyze the following Indian index options market snapshot and produce a disciplined ${strategy.title} trade setup.")
            appendLine("Underlying: ${snapshot.underlying.symbol} (${snapshot.underlying.exchange}, Lot Size: ${snapshot.underlying.lotSize}, Strike Step: ${snapshot.underlying.strikeStep})")
            appendLine("Spot: ₹${FormatUtils.formatPrice(snapshot.spot)} (${FormatUtils.formatPct(snapshot.changePct)})")
            appendLine("Intraday VWAP: ₹${FormatUtils.formatPrice(snapshot.vwap)}")
            appendLine("ATM Strike: ${snapshot.atmStrike}")
            appendLine("Algo Auto-Selected Expiry: ${expiryDecision.selected.cycle.label} ${expiryDecision.selected.displayLabel} (${expiryDecision.selected.daysToExpiry} DTE, Score ${expiryDecision.selectedScore}/100) — ${expiryDecision.rationale}")
            appendLine("Use this selected expiry inside contractSymbol and legsSummary.")
            appendLine("PCR: ${String.format("%.2f", snapshot.pcr)} | IV Rank: ${String.format("%.1f", snapshot.ivRank)} | India VIX: ${String.format("%.2f", snapshot.indiaVix)}")
            appendLine("Call OI Change: ${FormatUtils.formatPct(snapshot.callOiChangePct)} | Put OI Change: ${FormatUtils.formatPct(snapshot.putOiChangePct)}")
            appendLine("Support: ${snapshot.supportLevel.toInt()} | Resistance: ${snapshot.resistanceLevel.toInt()}")
            appendLine("Allocated Capital: ${FormatUtils.formatInr(allocatedCapital)} | Max Risk Per Trade: ${maxRiskPct}%")
            appendLine("Preferred Strategy: ${strategy.title} — ${strategy.description}")
            if (userContextNote.isNotBlank()) {
                appendLine("Trader Note: $userContextNote")
            }
            appendLine("Data feed note: ${if (snapshot.isSimulated) "Simulated paper chain" else "Live broker feed"}.")
            appendLine("Keep option premiums realistic for ${snapshot.underlying.symbol} weekly/monthly options.")
        }

        val jsonText = runWithFallback(primarySignalModel, fallbackSignalModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI model returned an empty analysis response.")
        }

        val obj = JSONObject(jsonText)
        val entry = obj.optDouble("entryPrice", 150.0).coerceAtLeast(5.0)
        val side = obj.optString("side", "BUY").uppercase().let { if (it == "SELL") "SELL" else "BUY" }
        val defaultSl = if (side == "BUY") entry * 0.78 else entry * 1.32
        val defaultTarget = if (side == "BUY") entry * 1.44 else entry * 0.55

        return AlchemistSignalEntity(
            underlying = snapshot.underlying.symbol,
            spotPrice = snapshot.spot,
            pcr = snapshot.pcr,
            indiaVix = snapshot.indiaVix,
            bias = obj.optString("bias", "RANGEBOUND"),
            confidence = obj.optInt("confidence", 72).coerceIn(40, 95),
            marketRegime = obj.optString("marketRegime", "Balanced Intraday"),
            strategyId = strategy.id,
            strategyTitle = strategy.title,
            contractSymbol = obj.optString("contractSymbol", "${snapshot.underlying.symbol} ${snapshot.atmStrike} CE"),
            optionType = obj.optString("optionType", "CE"),
            strike = obj.optInt("strike", snapshot.atmStrike),
            side = side,
            entryPrice = entry,
            stopLoss = obj.optDouble("stopLoss", defaultSl).coerceAtLeast(1.0),
            targetPrice = obj.optDouble("targetPrice", defaultTarget).coerceAtLeast(1.0),
            legsSummary = obj.optString("legsSummary", "Primary ATM leg with strict stop-loss."),
            keyLevels = obj.optString("keyLevels", "S: ${snapshot.supportLevel.toInt()} | R: ${snapshot.resistanceLevel.toInt()}"),
            rationale = obj.optString("rationale", "Setup generated using PCR, OI shift, VWAP alignment, and volatility context."),
            riskWarning = obj.optString("riskWarning", "Monitor India VIX spikes and intraday gap reversals."),
            whatsappSummary = obj.optString("whatsappSummary", "${snapshot.underlying.symbol} ${strategy.title} signal ready."),
            source = "GEMINI_AI"
        )
    }

    suspend fun generateEodCommentary(
        dateKey: String,
        orders: List<TradeOrderEntity>,
        capitalStart: Double,
        netPnl: Double,
        totalCharges: Double,
        winRatePct: Double,
        maxDrawdownPct: Double
    ): String {
        val tradeSummary = if (orders.isEmpty()) {
            "No closed or active trades recorded today."
        } else {
            orders.take(15).joinToString("\n") { o ->
                "- ${o.side} ${o.symbol} (${o.strategyName}, ${o.mode}): Entry ₹${FormatUtils.formatPrice(o.entryPrice)}, " +
                    "Exit ₹${FormatUtils.formatPrice(o.exitPrice ?: o.currentPrice)}, Net ${FormatUtils.formatInr(o.netPnl, true)}, Status ${o.status}"
            }
        }

        val prompt = buildString {
            appendLine("Write a concise, institutional End-of-Day (EOD) P&L review for an Indian options algo trader ($dateKey).")
            appendLine("Capital Start: ${FormatUtils.formatInr(capitalStart)} | Net P&L: ${FormatUtils.formatInr(netPnl, true)} | Total Charges: ${FormatUtils.formatInr(totalCharges)}")
            appendLine("Win Rate: ${String.format("%.1f", winRatePct)}% | Max Drawdown: ${String.format("%.2f", maxDrawdownPct)}%")
            appendLine("Trades:")
            appendLine(tradeSummary)
            appendLine("Format in 4 crisp bullet points: (1) Execution & Discipline, (2) Cost/Brokerage Drag, (3) Risk & Drawdown Note, (4) Tomorrow's Focus. Keep it under 120 words, plain text (no markdown asterisks).")
        }

        val result = runWithFallback(primaryCommentaryModel, fallbackCommentaryModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }.trim()

        if (result.isBlank()) {
            throw IllegalStateException("AI model returned empty EOD commentary.")
        }
        return result
    }

    suspend fun analyzeOptionChain(
        chain: OptionChainSnapshot,
        expiryDecision: ExpirySelectionDecision? = null
    ): OptionChainAiInsight {
        val strikeTable = chain.rows.joinToString("\n") { row ->
            val tags = buildList {
                if (row.isAtm) add("ATM")
                if (row.isMaxPain) add("MAX_PAIN")
                if (row.isCallWall) add("CALL_WALL")
                if (row.isPutWall) add("PUT_WALL")
            }.joinToString(",")
            "${row.strike}${if (tags.isNotEmpty()) " [$tags]" else ""}: " +
                "CE OI=${OptionChainEngine.formatCompactOi(row.call.oi)} (dOI ${FormatUtils.formatPct(row.call.oiChangePct)}, ${row.call.buildup.shortTag}, IV ${row.call.iv}%, LTP ₹${row.call.ltp}) | " +
                "PE OI=${OptionChainEngine.formatCompactOi(row.put.oi)} (dOI ${FormatUtils.formatPct(row.put.oiChangePct)}, ${row.put.buildup.shortTag}, IV ${row.put.iv}%, LTP ₹${row.put.ltp})"
        }

        val prompt = buildString {
            appendLine("Scan this Indian index option chain and produce a concise institutional OI intelligence brief.")
            appendLine("Index: ${chain.underlying.symbol} (${chain.expiryLabel}) | Spot: ₹${FormatUtils.formatPrice(chain.spot)} | India VIX: ${String.format("%.2f", chain.indiaVix)}")
            if (expiryDecision != null) {
                appendLine("Auto-Selected Expiry Reason: ${expiryDecision.rationale}")
            }
            appendLine("PCR (OI): ${chain.pcrOi} | PCR (Volume): ${chain.pcrVolume} | PCR (Change in OI): ${chain.pcrChangeOi}")
            appendLine("Total Call OI: ${OptionChainEngine.formatCompactOi(chain.totalCallOi)} | Total Put OI: ${OptionChainEngine.formatCompactOi(chain.totalPutOi)}")
            appendLine("Max Pain Strike: ${chain.maxPainStrike} (distance from spot: ${if (chain.maxPainDistancePts >= 0) "+" else ""}${chain.maxPainDistancePts} pts)")
            appendLine("Strongest Put Support Wall: ${chain.putWallStrike} | Strongest Call Resistance Wall: ${chain.callWallStrike}")
            appendLine("Dominant Call Buildup: ${chain.dominantCallBuildup.label} | Dominant Put Buildup: ${chain.dominantPutBuildup.label}")
            appendLine("Feed: ${if (chain.isSimulated) "Simulated paper option chain" else "Live broker chain"}")
            appendLine("Strikes:")
            appendLine(strikeTable)
        }

        val jsonText = runWithFallback(primaryChainModel, fallbackChainModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI model returned an empty option chain scan.")
        }

        val obj = JSONObject(jsonText)
        return OptionChainAiInsight(
            underlying = chain.underlying.symbol,
            headlineBias = obj.optString("headlineBias", "RANGEBOUND"),
            confidence = obj.optInt("confidence", 70).coerceIn(40, 95),
            maxPainMagnetNote = obj.optString("maxPainMagnetNote", "Watch price behavior around Max Pain ${chain.maxPainStrike}."),
            pcrInterpretation = obj.optString("pcrInterpretation", "PCR OI is ${chain.pcrOi} signaling ${chain.sentimentLabel.lowercase()} positioning."),
            oiBuildupSummary = obj.optString("oiBuildupSummary", "Calls dominate at ${chain.callWallStrike} while Puts defend ${chain.putWallStrike}."),
            keyLevels = obj.optString("keyLevels", "S: ${chain.putWallStrike} | MP: ${chain.maxPainStrike} | R: ${chain.callWallStrike}"),
            actionableSetup = obj.optString("actionableSetup", "Favor defined-risk setups respecting the ${chain.putWallStrike}–${chain.callWallStrike} range."),
            riskNote = obj.optString("riskNote", "Watch for sharp short-covering breaks beyond OI walls.")
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
