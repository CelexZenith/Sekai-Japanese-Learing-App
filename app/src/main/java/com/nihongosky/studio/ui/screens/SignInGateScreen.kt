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
    var email by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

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
        Spacer(Modifier.height(16.dp))

        HankoSeal(text = "世", size = 62.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Sekai",
            fontFamily = NotoSerifJp,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            color = p.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        StatusPill(
            label = "CZs4DCache · BAJAP101",
            textColor = p.sakura,
            bgColor = p.bgCard,
            borderColor = p.sakura.copy(alpha = 0.4f),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Sign in with the same account you use on CZs4DCache so your study progress and activity log sync into the Japanese book.",
            fontFamily = NotoSansJp,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = p.textSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(24.dp))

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
                Text(
                    text = "SYNC ACCOUNT",
                    fontFamily = NotoSansJp,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.8.sp,
                    color = p.accent,
                )
                StatusPill(
                    label = if (cloud.isOnline) "ONLINE" else "OFFLINE",
                    textColor = if (cloud.isOnline) p.jade else p.warn,
                )
            }

            TactileButton(
                text = if (cloud.authBusy) "Opening Google…" else "Continue with Google",
                onClick = {
                    if (!cloud.isOnline) {
                        onToast("No internet connection — connect or continue offline.")
                    } else {
                        runCatching { context.startActivity(cloud.buildGoogleSignInIntent()) }
                            .onFailure { onToast("Could not open browser for Google sign-in.") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                containerColor = p.textPrimary,
                contentColor = p.bgCanvas,
                height = 52.dp,
                fontSize = 15,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.weight(1f).height(1.dp).background(p.borderSubtle))
                Text("OR EMAIL", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.textMuted)
                Box(Modifier.weight(1f).height(1.dp).background(p.borderSubtle))
            }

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
                    else -> "Email Me a Sign-In Code / Link"
                },
                onClick = { cloud.sendEmailOtp(email) },
                modifier = Modifier.fillMaxWidth(),
                containerColor = p.accent,
                contentColor = p.onAccent,
                height = 48.dp,
                fontSize = 13,
            )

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
                text = "Syncs Roadmap, Kanji writing, Flashcards, Practice stats, Codex progress & activity history across web and Android. Offline work caches automatically.",
                fontFamily = NotoSansJp,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = p.textMuted,
            )
        }

        Spacer(Modifier.height(18.dp))

        Text(
            text = "Continue offline for now",
            fontFamily = NotoSansJp,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            color = p.textMuted,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onContinueOffline)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}
