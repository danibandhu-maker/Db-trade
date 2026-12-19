package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.AutoPilotCoordinator
import com.example.domain.AutoPilotStage
import com.example.domain.AutoPilotStatus
import com.example.domain.BrokerType
import com.example.domain.FormatUtils
import com.example.domain.TradeMode
import com.example.security.SecureVault
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen
import kotlinx.coroutines.delay

@Composable
fun ConnectSettingsScreen(
    state: MainUiState,
    vault: SecureVault,
    brokerTesting: Boolean,
    brokerFeedback: String?,
    whatsAppTesting: Boolean,
    onTestAndSaveBroker: (BrokerType, String, String, String, String, String) -> Unit,
    onSetTradeMode: (TradeMode) -> Unit,
    autoPilotStatus: AutoPilotStatus = AutoPilotStatus(),
    onUpdateAutoPilotSettings: (Boolean, Boolean) -> Unit = { _, _ -> },
    onDisarmAutopilot: () -> Unit = {},
    onSaveWhatsApp: (String, String, String, Boolean, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onTestWhatsApp: () -> Unit,
    onShareDirectWhatsApp: (String) -> Unit,
    onClearWhatsAppLogs: () -> Unit,
    onSaveFundAndRisk: (Double, Double, Double, Double, Int, Boolean, String) -> Unit,
    onSaveVixFilter: (Boolean, Double, Double, Double, Boolean) -> Unit,
    onSaveTrailingSlConfig: (Boolean, Double, Double, Double, Boolean) -> Unit,
    onClearPaperLedger: () -> Unit,
    onLogout: () -> Unit
) {
    // Broker form state
    var selectedBroker by remember { mutableStateOf(state.settings.activeBrokerType) }
    val matchingConfig = state.brokerConfigs.firstOrNull { it.brokerType == selectedBroker.name }
    var baseUrl by remember(selectedBroker) {
        mutableStateOf(matchingConfig?.baseUrl?.ifBlank { selectedBroker.defaultBaseUrl } ?: selectedBroker.defaultBaseUrl)
    }
    var clientCode by remember(selectedBroker) { mutableStateOf(matchingConfig?.clientCode.orEmpty()) }
    var apiKey by remember { mutableStateOf("") }
    var apiSecret by remember { mutableStateOf("") }
    var accessToken by remember { mutableStateOf("") }
    var confirmLiveDialog by remember { mutableStateOf(false) }

    // WhatsApp form state
    var waPhone by remember(state.settings.whatsappNumber) {
        mutableStateOf(state.settings.whatsappNumber.ifBlank { state.settings.phoneNumber })
    }
    var waPhoneId by remember(state.settings.whatsappPhoneNumberId) { mutableStateOf(state.settings.whatsappPhoneNumberId) }
    var waCloudToken by remember { mutableStateOf("") }
    var waCloudEnabled by remember(state.settings.whatsappCloudEnabled) { mutableStateOf(state.settings.whatsappCloudEnabled) }
    var waAlwaysOn by remember(state.settings.whatsappAlwaysOn) { mutableStateOf(state.settings.whatsappAlwaysOn) }
    var alertOrder by remember(state.settings.alertOnOrder) { mutableStateOf(state.settings.alertOnOrder) }
    var alertExit by remember(state.settings.alertOnExit) { mutableStateOf(state.settings.alertOnExit) }
    var alertRisk by remember(state.settings.alertOnRisk) { mutableStateOf(state.settings.alertOnRisk) }
    var alertEod by remember(state.settings.alertOnEod) { mutableStateOf(state.settings.alertOnEod) }

    // Fund & Risk form state
    var capitalText by remember(state.settings.allocatedCapital) { mutableStateOf(state.settings.allocatedCapital.toInt().toString()) }
    var riskPctText by remember(state.settings.maxRiskPerTradePct) { mutableStateOf(state.settings.maxRiskPerTradePct.toString()) }
    var dailyLossText by remember(state.settings.maxDailyLossPct) { mutableStateOf(state.settings.maxDailyLossPct.toString()) }
    var dailyProfitText by remember(state.settings.maxDailyProfitPct) { mutableStateOf(state.settings.maxDailyProfitPct.toString()) }
    var maxPosText by remember(state.settings.maxOpenPositions) { mutableStateOf(state.settings.maxOpenPositions.toString()) }
    var trailingSl by remember(state.settings.trailingSlEnabled) { mutableStateOf(state.settings.trailingSlEnabled) }
    var eodTimeText by remember(state.settings.eodReportTime) { mutableStateOf(state.settings.eodReportTime) }

    // India VIX Regime Filter form state
    var vixEnabled by remember(state.settings.vixFilterEnabled) { mutableStateOf(state.settings.vixFilterEnabled) }
    var vixCaution by remember(state.settings.vixCautionThreshold) { mutableStateOf(state.settings.vixCautionThreshold.toFloat()) }
    var vixExtreme by remember(state.settings.vixExtremeThreshold) { mutableStateOf(state.settings.vixExtremeThreshold.toFloat()) }
    var vixSpikeJump by remember(state.settings.vixSpikeJumpPct) { mutableStateOf(state.settings.vixSpikeJumpPct.toFloat()) }
    var vixAutoResume by remember(state.settings.vixAutoResumeEnabled) { mutableStateOf(state.settings.vixAutoResumeEnabled) }

    // Trailing Stop-Loss Engine form state
    var tslEnabled by remember(state.settings.trailingSlEnabled) { mutableStateOf(state.settings.trailingSlEnabled) }
    var tslActivation by remember(state.settings.trailActivationPct) { mutableStateOf(state.settings.trailActivationPct.toFloat()) }
    var tslDistance by remember(state.settings.trailDistancePct) { mutableStateOf(state.settings.trailDistancePct.toFloat()) }
    var tslStep by remember(state.settings.trailStepPct) { mutableStateOf(state.settings.trailStepPct.toFloat()) }
    var tslMomentumTighten by remember(state.settings.trailMomentumTighten) { mutableStateOf(state.settings.trailMomentumTighten) }

    var lastAutoConnectSig by remember { mutableStateOf("") }

    LaunchedEffect(state.settings.activeBrokerType) {
        selectedBroker = state.settings.activeBrokerType
    }

    // Automatically connect & hand over control as soon as valid broker API credentials are provided
    LaunchedEffect(selectedBroker, baseUrl, clientCode, apiKey, accessToken, state.settings.autoConnectOnApi) {
        if (!state.settings.autoConnectOnApi || brokerTesting) return@LaunchedEffect
        val ready = AutoPilotCoordinator.hasMinimumCredentials(
            brokerType = selectedBroker,
            baseUrl = baseUrl,
            clientCode = clientCode,
            apiKey = apiKey,
            accessToken = accessToken
        )
        val sig = "${selectedBroker.name}|$baseUrl|$clientCode|${apiKey.hashCode()}|${accessToken.hashCode()}"
        if (ready && sig != lastAutoConnectSig) {
            delay(1200L)
            lastAutoConnectSig = sig
            onTestAndSaveBroker(selectedBroker, baseUrl, clientCode, apiKey, apiSecret, accessToken)
            apiKey = ""
            apiSecret = ""
            accessToken = ""
        }
    }

    if (confirmLiveDialog) {
        AlertDialog(
            onDismissRequest = { confirmLiveDialog = false },
            containerColor = SlateElevated,
            title = { Text("Enable Live Broker Trading?", color = CoralLoss) },
            text = {
                Text(
                    "Orders placed by Alchemist Algo will be routed to ${selectedBroker.displayName} using real funds. Verify your stop-loss, capital limits, and SEBI compliance first.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLiveDialog = false
                        onSetTradeMode(TradeMode.LIVE)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralLoss, contentColor = ObsidianVoid)
                ) {
                    Text("Switch to Live")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLiveDialog = false }) {
                    Text("Stay in Paper Mode", color = EmeraldProfit)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("Connect & Risk Hub", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text("Broker APIs, WhatsApp bridge, automated fund rules & security", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        // Execution Mode Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (state.settings.tradeMode == TradeMode.LIVE) CoralLoss.copy(alpha = 0.5f) else EmeraldProfit.copy(alpha = 0.4f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.settings.tradeMode == TradeMode.LIVE) "Live Broker Execution" else "Paper Trading Safe Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (state.settings.tradeMode == TradeMode.LIVE) {
                                "Real orders go to ${state.settings.activeBrokerType.displayName}"
                            } else {
                                "Simulated fills only. Connect & verify a broker API to go live."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = state.settings.tradeMode == TradeMode.LIVE,
                        onCheckedChange = { wantLive ->
                            if (wantLive) confirmLiveDialog = true
                            else onSetTradeMode(TradeMode.PAPER)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianVoid,
                            checkedTrackColor = CoralLoss,
                            uncheckedTrackColor = SlateOutline
                        ),
                        modifier = Modifier.testTag("live_mode_switch")
                    )
                }
            }
        }

        // Autonomous Broker Takeover Card
        item {
            val stageColor = when (autoPilotStatus.stage) {
                AutoPilotStage.ACTIVE_AUTOPILOT -> EmeraldProfit
                AutoPilotStage.CONNECTING, AutoPilotStage.SYNCING_FUNDS -> CyanInfo
                AutoPilotStage.VERIFIED_STANDBY -> AlchemistGold
                AutoPilotStage.FAILED -> CoralLoss
                AutoPilotStage.DISARMED -> AlchemistGold
                AutoPilotStage.IDLE -> TextSecondary
            }
            val vaultReady = vault.hasSecret(SecureVault.KEY_BROKER_ACCESS_TOKEN)
            val connected = matchingConfig?.isConnected == true
            val synced = autoPilotStatus.syncedMarginInr != null
            val liveActive = autoPilotStatus.stage == AutoPilotStage.ACTIVE_AUTOPILOT ||
                (state.settings.tradeMode == TradeMode.LIVE && state.settings.botAutoTradeEnabled)

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = stageColor.copy(alpha = 0.55f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Autonomous Broker Autopilot", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = autoPilotStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        StatusPill(label = autoPilotStatus.stage.label, color = stageColor, showDot = liveActive)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(label = "1.VAULT", color = if (vaultReady) EmeraldProfit else TextMuted)
                        StatusPill(label = "2.API", color = if (connected) EmeraldProfit else TextMuted)
                        StatusPill(label = "3.MARGIN", color = if (synced) CyanInfo else TextMuted)
                        StatusPill(label = "4.AUTO", color = if (liveActive) EmeraldProfit else TextMuted)
                    }

                    if (autoPilotStatus.syncedMarginInr != null) {
                        Text(
                            text = "Broker Margin Synced: ${FormatUtils.formatInr(autoPilotStatus.syncedMarginInr)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanInfo
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Connect on API Entry & Launch", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Connects automatically as soon as valid API keys are provided", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = state.settings.autoConnectOnApi,
                            onCheckedChange = { onUpdateAutoPilotSettings(it, state.settings.autoTakeoverControl) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit),
                            modifier = Modifier.testTag("auto_connect_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Takeover Full Control", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("After verified HTTP 200: sync margin, switch LIVE, arm bot", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = state.settings.autoTakeoverControl,
                            onCheckedChange = { onUpdateAutoPilotSettings(state.settings.autoConnectOnApi, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit),
                            modifier = Modifier.testTag("auto_takeover_switch")
                        )
                    }

                    if (liveActive) {
                        OutlinedButton(
                            onClick = onDisarmAutopilot,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("disarm_autopilot_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Disarm Autopilot / Manual Override", color = CoralLoss)
                        }
                    }
                }
            }
        }

        // Broker API Connector
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Cable, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(20.dp))
                            Text("Broker API Connector", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        StatusPill(
                            label = if (matchingConfig?.isConnected == true) "VERIFIED" else "UNVERIFIED",
                            color = if (matchingConfig?.isConnected == true) EmeraldProfit else AlchemistGold
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BrokerType.entries) { broker ->
                            FilterChip(
                                selected = selectedBroker == broker,
                                onClick = { selectedBroker = broker },
                                label = { Text(broker.displayName.substringBefore(" "), style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldProfit
                                ),
                                modifier = Modifier.testTag("broker_chip_${broker.name}")
                            )
                        }
                    }

                    Text(
                        text = "${selectedBroker.displayName} · ${selectedBroker.authHint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanInfo
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("HTTPS Base URL") },
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("broker_base_url")
                    )
                    OutlinedTextField(
                        value = clientCode,
                        onValueChange = { clientCode = it },
                        label = { Text("Client ID / User Code") },
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("broker_client_code")
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = {
                            Text(
                                if (vault.hasSecret(SecureVault.KEY_BROKER_API_KEY)) {
                                    "API Key (Saved: ${vault.maskSecret(vault.getSecret(SecureVault.KEY_BROKER_API_KEY))})"
                                } else "API Key (Keystore Encrypted)"
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("broker_api_key")
                    )
                    OutlinedTextField(
                        value = apiSecret,
                        onValueChange = { apiSecret = it },
                        label = {
                            Text(
                                if (vault.hasSecret(SecureVault.KEY_BROKER_API_SECRET)) "API Secret (Saved in Keystore)"
                                else "API Secret (Optional)"
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("broker_api_secret")
                    )
                    OutlinedTextField(
                        value = accessToken,
                        onValueChange = { accessToken = it },
                        label = {
                            Text(
                                if (vault.hasSecret(SecureVault.KEY_BROKER_ACCESS_TOKEN)) "Access / Session Token (Saved)"
                                else "Access / Session Token"
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("broker_access_token")
                    )

                    if (brokerFeedback != null || matchingConfig != null) {
                        Text(
                            text = brokerFeedback ?: matchingConfig?.lastStatusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (matchingConfig?.isConnected == true) EmeraldProfit else TextSecondary
                        )
                    }

                    Button(
                        onClick = {
                            onTestAndSaveBroker(selectedBroker, baseUrl, clientCode, apiKey, apiSecret, accessToken)
                            apiKey = ""
                            apiSecret = ""
                            accessToken = ""
                        },
                        enabled = !brokerTesting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_broker_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = ObsidianVoid)
                    ) {
                        if (brokerTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ObsidianVoid)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Verifying HTTPS Endpoint…")
                        } else {
                            Text(
                                if (state.settings.autoTakeoverControl) "Connect & Activate Autopilot"
                                else "Save Encrypted & Test Connection"
                            )
                        }
                    }
                }
            }
        }

        // WhatsApp Always-On Bridge
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = WhatsAppGreen.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(20.dp))
                            Text("WhatsApp Always-On Bridge", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Switch(
                            checked = waAlwaysOn,
                            onCheckedChange = { waAlwaysOn = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = WhatsAppGreen),
                            modifier = Modifier.testTag("whatsapp_always_on_switch")
                        )
                    }

                    Text(
                        text = "Use your personal WhatsApp immediately via direct share, or add Meta WhatsApp Cloud API credentials for hands-free automatic order & EOD pushes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = waPhone,
                        onValueChange = { waPhone = it },
                        label = { Text("Personal WhatsApp Number (+91...)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("whatsapp_phone_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Push via Meta Cloud API", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Switch(
                            checked = waCloudEnabled,
                            onCheckedChange = { waCloudEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = WhatsAppGreen)
                        )
                    }

                    if (waCloudEnabled) {
                        OutlinedTextField(
                            value = waPhoneId,
                            onValueChange = { waPhoneId = it },
                            label = { Text("Meta Phone Number ID") },
                            singleLine = true,
                            colors = settingsFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("whatsapp_phone_id_input")
                        )
                        OutlinedTextField(
                            value = waCloudToken,
                            onValueChange = { waCloudToken = it },
                            label = {
                                Text(
                                    if (vault.hasSecret(SecureVault.KEY_WHATSAPP_TOKEN)) "Permanent Access Token (Saved)"
                                    else "Meta Cloud API Permanent Token"
                                )
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = settingsFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("whatsapp_token_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(selected = alertOrder, onClick = { alertOrder = !alertOrder }, label = { Text("Orders") })
                        FilterChip(selected = alertExit, onClick = { alertExit = !alertExit }, label = { Text("Exits/SL") })
                        FilterChip(selected = alertRisk, onClick = { alertRisk = !alertRisk }, label = { Text("Risk") })
                        FilterChip(selected = alertEod, onClick = { alertEod = !alertEod }, label = { Text("EOD") })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveWhatsApp(waPhone, waPhoneId, waCloudToken, waCloudEnabled, waAlwaysOn, alertOrder, alertExit, alertRisk, alertEod)
                                waCloudToken = ""
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_whatsapp_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = ObsidianVoid)
                        ) {
                            Text("Save")
                        }
                        OutlinedButton(
                            onClick = onTestWhatsApp,
                            enabled = !whatsAppTesting,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("test_whatsapp_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Push", color = WhatsAppGreen)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onShareDirectWhatsApp(
                                "Alchemist Algo Connected! Today P&L: ${FormatUtils.formatInr(state.riskStatus.totalPnlToday, true)} | Open: ${state.riskStatus.openCount} | Mode: ${state.settings.tradeMode.name}"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_direct_whatsapp_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open WhatsApp Direct Ping", color = WhatsAppGreen)
                    }

                    if (state.whatsappLogs.isNotEmpty()) {
                        HorizontalDivider(color = SlateOutline.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Dispatch Log (${state.whatsappLogs.size})", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            TextButton(onClick = onClearWhatsAppLogs) {
                                Text("Clear", color = TextSecondary)
                            }
                        }
                        state.whatsappLogs.take(5).forEach { log ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SlateElevated, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${log.category} · ${FormatUtils.formatShortTime(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    StatusPill(
                                        label = log.status,
                                        color = when (log.status) {
                                            "SENT" -> WhatsAppGreen
                                            "FAILED" -> CoralLoss
                                            else -> AlchemistGold
                                        }
                                    )
                                }
                                Text(log.messageBody.lineSequence().take(2).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 2)
                                if (log.detail.isNotBlank()) {
                                    Text(log.detail, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Automated Fund & Risk Manager
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = EmeraldProfit, modifier = Modifier.size(20.dp))
                        Text("Automated Fund & Risk Manager", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }

                    OutlinedTextField(
                        value = capitalText,
                        onValueChange = { capitalText = it.filter { c -> c.isDigit() } },
                        label = { Text("Allocated Trading Capital (INR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("capital_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = riskPctText,
                            onValueChange = { riskPctText = it },
                            label = { Text("Risk/Trade %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = settingsFieldColors(),
                            modifier = Modifier.weight(1f).testTag("risk_pct_input")
                        )
                        OutlinedTextField(
                            value = dailyLossText,
                            onValueChange = { dailyLossText = it },
                            label = { Text("Max Loss %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = settingsFieldColors(),
                            modifier = Modifier.weight(1f).testTag("daily_loss_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = dailyProfitText,
                            onValueChange = { dailyProfitText = it },
                            label = { Text("Profit Lock %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = settingsFieldColors(),
                            modifier = Modifier.weight(1f).testTag("daily_profit_input")
                        )
                        OutlinedTextField(
                            value = maxPosText,
                            onValueChange = { maxPosText = it.filter { c -> c.isDigit() } },
                            label = { Text("Max Positions") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = settingsFieldColors(),
                            modifier = Modifier.weight(1f).testTag("max_pos_input")
                        )
                    }

                    OutlinedTextField(
                        value = eodTimeText,
                        onValueChange = { eodTimeText = it },
                        label = { Text("EOD Report Schedule") },
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto Trailing Stop-Loss", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Switch(
                            checked = trailingSl,
                            onCheckedChange = { trailingSl = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit)
                        )
                    }

                    Button(
                        onClick = {
                            onSaveFundAndRisk(
                                capitalText.toDoubleOrNull() ?: state.settings.allocatedCapital,
                                riskPctText.toDoubleOrNull() ?: state.settings.maxRiskPerTradePct,
                                dailyLossText.toDoubleOrNull() ?: state.settings.maxDailyLossPct,
                                dailyProfitText.toDoubleOrNull() ?: state.settings.maxDailyProfitPct,
                                maxPosText.toIntOrNull() ?: state.settings.maxOpenPositions,
                                trailingSl,
                                eodTimeText.ifBlank { "15:35 IST" }
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_risk_rules_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AlchemistGold, contentColor = ObsidianVoid)
                    ) {
                        Text("Save Fund & Risk Rules")
                    }
                }
            }
        }

        // India VIX Volatility Regime Filter Settings
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (state.volatilityStatus.pausedByFilter) CoralLoss.copy(alpha = 0.55f) else CyanInfo.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("India VIX Volatility Filter", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Auto-pause algo trading during extreme market spikes",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = vixEnabled,
                            onCheckedChange = { vixEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit),
                            modifier = Modifier.testTag("vix_filter_enabled_switch")
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Caution Threshold (50% Size)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(String.format("%.1f", vixCaution), style = MaterialTheme.typography.labelMedium, color = AlchemistGold)
                    }
                    Slider(
                        value = vixCaution,
                        onValueChange = {
                            vixCaution = it
                            if (vixExtreme < it + 2f) vixExtreme = (it + 2f).coerceAtMost(35f)
                        },
                        valueRange = 13f..24f,
                        colors = SliderDefaults.colors(thumbColor = AlchemistGold, activeTrackColor = AlchemistGold, inactiveTrackColor = SlateOutline)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Extreme Pause Threshold", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(String.format("%.1f", vixExtreme), style = MaterialTheme.typography.labelMedium, color = CoralLoss)
                    }
                    Slider(
                        value = vixExtreme,
                        onValueChange = { vixExtreme = it.coerceAtLeast(vixCaution + 2f) },
                        valueRange = 16f..35f,
                        colors = SliderDefaults.colors(thumbColor = CoralLoss, activeTrackColor = CoralLoss, inactiveTrackColor = SlateOutline)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Rapid Surge Limit (% vs Open)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("+${vixSpikeJump.toInt()}%", style = MaterialTheme.typography.labelMedium, color = CyanInfo)
                    }
                    Slider(
                        value = vixSpikeJump,
                        onValueChange = { vixSpikeJump = it },
                        valueRange = 10f..35f,
                        colors = SliderDefaults.colors(thumbColor = CyanInfo, activeTrackColor = CyanInfo, inactiveTrackColor = SlateOutline)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Resume After Cooldown", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Resumes when VIX cools 1.5 pts below pause level", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = vixAutoResume,
                            onCheckedChange = { vixAutoResume = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit)
                        )
                    }

                    Button(
                        onClick = {
                            onSaveVixFilter(
                                vixEnabled,
                                vixCaution.toDouble(),
                                vixExtreme.toDouble(),
                                vixSpikeJump.toDouble(),
                                vixAutoResume
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_vix_filter_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanInfo, contentColor = ObsidianVoid)
                    ) {
                        Text("Save VIX Regime Rules")
                    }
                }
            }
        }

        // Automated Trailing Stop-Loss Engine Settings
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (tslEnabled) EmeraldProfit.copy(alpha = 0.4f) else SlateOutline
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trailing Stop-Loss Engine", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "3-stage ratchet: Breakeven → Peak Trail → Momentum Lock",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = tslEnabled,
                            onCheckedChange = {
                                tslEnabled = it
                                trailingSl = it
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit),
                            modifier = Modifier.testTag("tsl_engine_enabled_switch")
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Activation Gain (Lock Breakeven)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("+${tslActivation.toInt()}%", style = MaterialTheme.typography.labelMedium, color = AlchemistGold)
                    }
                    Slider(
                        value = tslActivation,
                        onValueChange = { tslActivation = it },
                        valueRange = 4f..45f,
                        colors = SliderDefaults.colors(thumbColor = AlchemistGold, activeTrackColor = AlchemistGold, inactiveTrackColor = SlateOutline),
                        modifier = Modifier.testTag("tsl_activation_slider")
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Trail Distance Behind Peak", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${tslDistance.toInt()}%", style = MaterialTheme.typography.labelMedium, color = EmeraldProfit)
                    }
                    Slider(
                        value = tslDistance,
                        onValueChange = { tslDistance = it },
                        valueRange = 3f..30f,
                        colors = SliderDefaults.colors(thumbColor = EmeraldProfit, activeTrackColor = EmeraldProfit, inactiveTrackColor = SlateOutline),
                        modifier = Modifier.testTag("tsl_distance_slider")
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ratchet Step Increment", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(String.format("%.1f%%", tslStep), style = MaterialTheme.typography.labelMedium, color = CyanInfo)
                    }
                    Slider(
                        value = tslStep,
                        onValueChange = { tslStep = it },
                        valueRange = 0.5f..12f,
                        colors = SliderDefaults.colors(thumbColor = CyanInfo, activeTrackColor = CyanInfo, inactiveTrackColor = SlateOutline),
                        modifier = Modifier.testTag("tsl_step_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("High-Momentum Tightening", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Tightens trail to 60% distance above ${(tslActivation * 2).toInt()}% gain", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = tslMomentumTighten,
                            onCheckedChange = { tslMomentumTighten = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit),
                            modifier = Modifier.testTag("tsl_momentum_switch")
                        )
                    }

                    Button(
                        onClick = {
                            onSaveTrailingSlConfig(
                                tslEnabled,
                                tslActivation.toDouble(),
                                tslDistance.toDouble(),
                                tslStep.toDouble(),
                                tslMomentumTighten
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_tsl_config_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = ObsidianVoid)
                    ) {
                        Text("Save Trailing SL Rules")
                    }
                }
            }
        }

        // Account & Security Footer
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = CyanInfo, modifier = Modifier.size(20.dp))
                        Text("Trader Session & Safety", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Text(
                        text = "Logged in via contact number: ${state.settings.phoneNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearPaperLedger,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("clear_paper_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Paper", color = AlchemistGold)
                        }
                        OutlinedButton(
                            onClick = onLogout,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("logout_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out", color = CoralLoss)
                        }
                    }
                    Text(
                        text = "Security: Broker API secrets & WhatsApp tokens are encrypted with Android Keystore AES-256-GCM and cloud backup is disabled. Options trading involves substantial market risk; ensure SEBI compliance before connecting a live broker.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EmeraldProfit,
    unfocusedBorderColor = SlateOutline,
    focusedLabelColor = EmeraldProfit,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = EmeraldProfit
)
