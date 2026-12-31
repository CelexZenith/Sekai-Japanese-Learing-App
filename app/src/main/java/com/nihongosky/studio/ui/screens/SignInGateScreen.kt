package com.nihongosky.studio.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.CloudClient
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.HankoSeal
import com.nihongosky.studio.ui.StatusPill
import com.nihongosky.studio.ui.TactileButton

@Composable
fun SignInGateScreen(
    cloud: CloudClient,
    onContinueOffline: () -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    val context = LocalContext.current
    var showEmailForm by remember { mutableStateOf(cloud.otpSentTo.isNotEmpty()) }
    var email by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

    LaunchedEffect(cloud.otpSentTo) {
        if (cloud.otpSentTo.isNotEmpty()) showEmailForm = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(12.dp))

        HankoSeal(text = "世", size = 66.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Sekai",
            fontFamily = NotoSerifJp,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            color = p.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        StatusPill(
            label = "BAJAP101 · Japanese Level I",
            textColor = p.sakura,
            bgColor = p.bgCard,
            borderColor = p.sakura.copy(alpha = 0.4f),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Start right away on this device, or sign in if you want to sync with your CZs4DCache account.",
            fontFamily = NotoSansJp,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = p.textSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(26.dp))

        // Option 1: Start immediately with local storage (no account required!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(p.bgElevated)
                .border(1.5.dp, p.jade.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "NO ACCOUNT NEEDED",
                    fontFamily = NotoSansJp,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = p.jade,
                )
                StatusPill(label = "OFFLINE", textColor = p.jade, bgColor = p.bgCard)
            }
            Text(
                text = "Everything works 100% offline — Roadmap, Kanji writing, Flashcards, Practice, Dictionary, and Past Papers stay saved on your phone.",
                fontFamily = NotoSansJp,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = p.textSecondary,
            )
            TactileButton(
                text = "Use Locally on This Device →",
                onClick = onContinueOffline,
                modifier = Modifier.fillMaxWidth(),
                containerColor = p.jade,
                contentColor = p.onAccent,
                height = 52.dp,
                fontSize = 15,
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.weight(1f).height(1.dp).background(p.borderSubtle))
            Text("OR", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.textMuted)
            Box(Modifier.weight(1f).height(1.dp).background(p.borderSubtle))
        }

        Spacer(Modifier.height(14.dp))

        // Option 2: Optional sign-in ("Have an account?") with Google or Email
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(p.bgCard)
                .border(1.dp, p.borderSubtle, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Have an account?",
                        fontFamily = NotoSerifJp,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = p.textPrimary,
                    )
                    Text(
                        text = "Optional · sign in to sync with CZs4DCache",
                        fontFamily = NotoSansJp,
                        fontSize = 12.sp,
                        color = p.textMuted,
                    )
                }
                StatusPill(
                    label = if (cloud.isOnline) "ONLINE" else "OFFLINE",
                    textColor = if (cloud.isOnline) p.accent else p.warn,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TactileButton(
                    text = if (cloud.authBusy) "Opening…" else "Google",
                    onClick = {
                        if (!cloud.isOnline) {
                            onToast("No internet connection — use locally or try when online.")
                        } else {
                            runCatching { context.startActivity(cloud.buildGoogleSignInIntent()) }
                                .onFailure { onToast("Could not open browser for Google sign-in.") }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    containerColor = p.textPrimary,
                    contentColor = p.bgCanvas,
                    height = 48.dp,
                    fontSize = 14,
                )
                TactileButton(
                    text = "Email",
                    onClick = { showEmailForm = !showEmailForm },
                    modifier = Modifier.weight(1f),
                    containerColor = if (showEmailForm) p.accent else p.bgElevated,
                    contentColor = if (showEmailForm) p.onAccent else p.textPrimary,
                    borderColor = if (showEmailForm) null else p.borderStrong,
                    height = 48.dp,
                    fontSize = 14,
                )
            }

            AnimatedVisibility(visible = showEmailForm) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.borderStrong,
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary,
                        cursorColor = p.accent,
                        focusedLabelColor = p.accent,
                        unfocusedLabelColor = p.textMuted,
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address", fontFamily = NotoSansJp, fontSize = 13.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { cloud.sendEmailOtp(email) }),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AnimatedVisibility(visible = cloud.otpSentTo.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(8) },
                                label = { Text("6-digit sign-in code", fontFamily = NotoSansJp, fontSize = 13.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { cloud.verifyEmailOtp(cloud.otpSentTo, otpCode) }),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            TactileButton(
                                text = if (cloud.authBusy) "Verifying…" else "Verify & Enter Sekai →",
                                onClick = { cloud.verifyEmailOtp(cloud.otpSentTo, otpCode) },
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = p.jade,
                                contentColor = p.onAccent,
                                height = 50.dp,
                                fontSize = 14,
                            )
                        }
                    }

                    TactileButton(
                        text = when {
                            cloud.authBusy -> "Sending…"
                            cloud.otpSentTo.isNotEmpty() -> "Resend Code / Link"
                            else -> "Send Sign-In Code / Link"
                        },
                        onClick = { cloud.sendEmailOtp(email) },
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = p.accent,
                        contentColor = p.onAccent,
                        height = 48.dp,
                        fontSize = 13,
                    )
                }
            }

            if (cloud.statusMessage.isNotEmpty()) {
                Text(
                    text = cloud.statusMessage,
                    fontFamily = NotoSansJp,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = p.jade,
                )
            }
            if (cloud.errorMessage.isNotEmpty()) {
                Text(
                    text = cloud.errorMessage,
                    fontFamily = NotoSansJp,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = p.hanko,
                )
            }

            Text(
                text = "You can switch between local mode and cloud sync anytime in ⋯ Studio Controls.",
                fontFamily = NotoSansJp,
                fontSize = 11.5.sp,
                color = p.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}
