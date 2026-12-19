package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen
import kotlin.random.Random

@Composable
fun PhoneLoginScreen(
    onLoginSuccess: (countryCode: String, rawNumber: String, traderName: String) -> Boolean
) {
    var countryCode by remember { mutableStateOf("+91") }
    var phoneInput by remember { mutableStateOf("") }
    var traderName by remember { mutableStateOf("") }
    var otpStage by remember { mutableStateOf(false) }
    var generatedOtp by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val countryCodes = listOf("+91", "+971", "+44", "+1")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        // Atmospheric Hero Backdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_alchemist_hero_1797651331195),
                contentDescription = "Alchemist Algo Trading Hero Artwork",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianVoid.copy(alpha = 0.25f),
                                ObsidianVoid.copy(alpha = 0.65f),
                                ObsidianVoid
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(36.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, EmeraldProfit.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_art_1797651330177),
                            contentDescription = "Alchemist Algo Logo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Column {
                        StatusPill(
                            label = "NSE / BSE OPTIONS AI",
                            color = AlchemistGold,
                            showDot = true
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.login_headline),
                            style = MaterialTheme.typography.displayMedium,
                            color = TextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.login_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Quick Capability Chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusPill(label = "Gemini AI Signals", color = EmeraldProfit)
                    StatusPill(label = "Multi-Broker API", color = AlchemistGold)
                    StatusPill(label = "WhatsApp Sync", color = WhatsAppGreen)
                }

                Spacer(modifier = Modifier.height(24.dp))

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = SlateElevated.copy(alpha = 0.94f),
                    borderColor = if (otpStage) EmeraldProfit.copy(alpha = 0.45f) else SlateOutline
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (otpStage) Icons.Default.VerifiedUser else Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = EmeraldProfit,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (otpStage) "Verify Contact Number" else "Contact Number Login Only",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                        }

                        if (!otpStage) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                countryCodes.forEach { code ->
                                    FilterChip(
                                        selected = countryCode == code,
                                        onClick = { countryCode = code },
                                        label = {
                                            Text(
                                                code,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldContainer,
                                            selectedLabelColor = EmeraldProfit
                                        ),
                                        modifier = Modifier.testTag("country_code_$code")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(10)
                                    phoneInput = digits
                                    errorMsg = null
                                },
                                label = { Text(stringResource(R.string.login_phone_label)) },
                                placeholder = { Text("9876543210") },
                                prefix = {
                                    Text(
                                        "$countryCode ",
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = EmeraldProfit
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = textFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_number_input")
                            )

                            OutlinedTextField(
                                value = traderName,
                                onValueChange = { traderName = it.take(32) },
                                label = { Text(stringResource(R.string.login_name_label)) },
                                placeholder = { Text("e.g. Rohan Desk") },
                                singleLine = true,
                                colors = textFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trader_name_input")
                            )

                            AnimatedVisibility(visible = errorMsg != null) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralLoss
                                )
                            }

                            Button(
                                onClick = {
                                    if (phoneInput.length < 10) {
                                        errorMsg = "Enter a valid 10-digit mobile number."
                                    } else {
                                        generatedOtp = Random.nextInt(100000, 999999).toString()
                                        otpInput = ""
                                        errorMsg = null
                                        otpStage = true
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("send_otp_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldProfit,
                                    contentColor = ObsidianVoid
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.login_send_otp),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            // Device Verification OTP Box
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EmeraldContainer)
                                    .border(1.dp, EmeraldProfit.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(14.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "DEVICE VERIFICATION CODE ($countryCode $phoneInput)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldProfit
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = generatedOtp,
                                            style = NumericLarge,
                                            color = TextPrimary
                                        )
                                        TextButton(
                                            onClick = { otpInput = generatedOtp },
                                            modifier = Modifier.testTag("autofill_otp_button")
                                        ) {
                                            Text("Tap to Fill", color = EmeraldProfit)
                                        }
                                    }
                                    Text(
                                        text = "This device code verifies your session offline. Connect Firebase Phone Auth / SMS gateway for carrier SMS OTP in production.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = otpInput,
                                onValueChange = { raw ->
                                    otpInput = raw.filter { it.isDigit() }.take(6)
                                    errorMsg = null
                                },
                                label = { Text("6-Digit Verification Code") },
                                placeholder = { Text("000000") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                colors = textFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_input")
                            )

                            AnimatedVisibility(visible = errorMsg != null) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralLoss
                                )
                            }

                            Button(
                                onClick = {
                                    if (otpInput != generatedOtp) {
                                        errorMsg = "Code does not match. Tap 'Tap to Fill' or enter $generatedOtp."
                                    } else {
                                        val ok = onLoginSuccess(countryCode, phoneInput, traderName)
                                        if (!ok) errorMsg = "Unable to validate mobile number."
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("verify_otp_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldProfit,
                                    contentColor = ObsidianVoid
                                )
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.login_verify_enter),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }

                            TextButton(
                                onClick = {
                                    otpStage = false
                                    errorMsg = null
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .testTag("change_number_button")
                            ) {
                                Text(stringResource(R.string.login_change_number), color = TextSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Security & Paper Mode Notice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianBg)
                        .border(1.dp, SlateOutline, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AlchemistGold.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = AlchemistGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.disclaimer_short),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EmeraldProfit,
    unfocusedBorderColor = SlateOutline,
    focusedLabelColor = EmeraldProfit,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = EmeraldProfit,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent
)
