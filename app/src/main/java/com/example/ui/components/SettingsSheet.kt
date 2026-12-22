package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.AiQuotaCooldown
import com.example.service.formatQuotaCooldownMessage
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.delay
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff

@Composable
fun SettingsSheet(
    viewModel: AppViewModel,
    onDismiss: () -> Unit,
    onRequestWipeAll: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val userEmail by viewModel.userEmail.collectAsStateWithLifecycle()
    val imapUserVal by viewModel.imapUser.collectAsStateWithLifecycle()
    val imapPassVal by viewModel.imapPassword.collectAsStateWithLifecycle()
    val imapHostVal by viewModel.imapHost.collectAsStateWithLifecycle()
    val imapPortVal by viewModel.imapPort.collectAsStateWithLifecycle()
    val imapFilterVal by viewModel.imapSubjectFilter.collectAsStateWithLifecycle()
    val isTestingImap by viewModel.isTestingImap.collectAsStateWithLifecycle()
    val imapTestResult by viewModel.imapTestResult.collectAsStateWithLifecycle()

    val isTestingGeminiKey by viewModel.isTestingGeminiKey.collectAsStateWithLifecycle()
    val geminiTestResult by viewModel.geminiTestResult.collectAsStateWithLifecycle()
    val cooldownUntilMs by viewModel.aiCooldownUntilMs.collectAsStateWithLifecycle()
    val openAiKey by viewModel.openAiKey.collectAsStateWithLifecycle()
    val isTestingOpenAiKey by viewModel.isTestingOpenAiKey.collectAsStateWithLifecycle()
    val openAiTestResult by viewModel.openAiTestResult.collectAsStateWithLifecycle()
    val allowOpenAiVision by viewModel.allowOpenAiVisionFallback.collectAsStateWithLifecycle()
    val voiceMode by viewModel.voiceMode.collectAsStateWithLifecycle()
    val ttsMode by viewModel.ttsMode.collectAsStateWithLifecycle()
    val audioEnabled by viewModel.audioEnabled.collectAsStateWithLifecycle()
    val multiColliStepByStep by viewModel.multiColliStepByStep.collectAsStateWithLifecycle()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()

    var emailInput by remember(userEmail, imapUserVal) { mutableStateOf(userEmail ?: imapUserVal) }
    var imapPass by remember(imapPassVal) { mutableStateOf(imapPassVal) }
    var imapHost by remember(imapHostVal) { mutableStateOf(imapHostVal) }
    var imapPort by remember(imapPortVal) { mutableStateOf(imapPortVal.toString()) }
    var showImapPassword by remember { mutableStateOf(false) }
    var showOptionalOpenAi by remember { mutableStateOf(false) }
    var showTechnicalDetails by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    var cooldownSeconds by remember(cooldownUntilMs) { mutableIntStateOf(AiQuotaCooldown.remainingSeconds()) }
    LaunchedEffect(cooldownUntilMs) {
        while (true) {
            val left = AiQuotaCooldown.remainingSeconds()
            cooldownSeconds = left
            if (left <= 0) break
            delay(1_000L)
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedBorderColor = BorderActive,
        unfocusedBorderColor = BorderDark,
        focusedContainerColor = SurfaceInput,
        unfocusedContainerColor = SurfaceInput
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ModalScrimColor.copy(alpha = 0.52f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .fillMaxHeight(0.92f)
                    .clickable(enabled = false, onClick = {})
                    .testTag("settings_sheet"),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Ustawienia",
                            color = TextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("settings_sheet_close")) {
                            Icon(Icons.Outlined.Close, contentDescription = "Zamknij ustawienia", tint = TextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                    HorizontalDivider(color = BorderDark, thickness = 1.dp)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. Poczta IMAP
                        SettingsSectionCard(title = "POCZTA E-MAIL (IMAP)") {
                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Adres skrzynki / raporty", color = TextSecondary, fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = fieldColors
                            )
                            OutlinedTextField(
                                value = imapPass,
                                onValueChange = { imapPass = it },
                                label = { Text("Hasło aplikacji Gmail / poczty", color = TextSecondary, fontSize = 11.sp) },
                                singleLine = true,
                                visualTransformation = if (showImapPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showImapPassword = !showImapPassword }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (showImapPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = "Pokaż hasło",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = fieldColors
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = imapHost,
                                    onValueChange = { imapHost = it },
                                    label = { Text("Serwer IMAP", color = TextSecondary, fontSize = 10.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(2f),
                                    colors = fieldColors
                                )
                                OutlinedTextField(
                                    value = imapPort,
                                    onValueChange = { imapPort = it },
                                    label = { Text("Port", color = TextSecondary, fontSize = 10.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = fieldColors
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val mail = emailInput.trim()
                                        if (mail.isNotBlank()) viewModel.setUserEmail(mail)
                                        viewModel.saveImapConfig(
                                            host = imapHost.trim().ifBlank { "imap.gmail.com" },
                                            port = imapPort.toIntOrNull() ?: 993,
                                            user = mail,
                                            pass = imapPass.trim(),
                                            filter = imapFilterVal.trim()
                                        )
                                        viewModel.testImapConnection()
                                    },
                                    enabled = !isTestingImap,
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonSecondaryBg, contentColor = ButtonSecondaryText),
                                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(if (isTestingImap) "ŁĄCZENIE..." else "TESTUJ POCZTĘ", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        val mail = emailInput.trim()
                                        viewModel.setUserEmail(mail.ifBlank { null })
                                        viewModel.saveImapConfig(
                                            host = imapHost.trim().ifBlank { "imap.gmail.com" },
                                            port = imapPort.toIntOrNull() ?: 993,
                                            user = mail,
                                            pass = imapPass.trim(),
                                            filter = imapFilterVal.trim()
                                        )
                                        Toast.makeText(context, "Zapisano konfigurację poczty", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("ZAPISZ POCZTĘ", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            if (!imapTestResult.isNullOrBlank()) {
                                Text(
                                    text = imapTestResult.orEmpty(),
                                    color = if (imapTestResult.orEmpty().contains("🟢")) MicroStatusLive else MicroStatusError,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // 2. Odczyt AI i OCR
                        SettingsSectionCard(title = "ODCZYT ZE ZDJĘĆ (AI / OCR)") {
                            val statusText = when {
                                cooldownSeconds > 0 -> formatQuotaCooldownMessage(cooldownSeconds)
                                isNetworkOnline -> "Chmura AI"
                                else -> "Tryb lokalny OCR"
                            }
                            val statusDot = when {
                                cooldownSeconds > 0 -> MicroStatusWarning
                                isNetworkOnline -> MicroStatusLive
                                else -> TextMuted
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(Modifier.size(7.dp).background(statusDot, CircleShape))
                                Text(
                                    text = statusText,
                                    color = if (cooldownSeconds > 0) MicroStatusWarning else TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("settings_ai_status_text")
                                )
                            }
                            Button(
                                onClick = { viewModel.testGeminiKey() },
                                enabled = !isTestingGeminiKey && cooldownSeconds <= 0,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ButtonPrimaryBg,
                                    contentColor = ButtonPrimaryText,
                                    disabledContainerColor = SurfaceVariantDark,
                                    disabledContentColor = TextMuted
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_test_ai_button")
                            ) {
                                Text(
                                    text = when {
                                        isTestingGeminiKey -> "TESTOWANIE..."
                                        cooldownSeconds > 0 -> "ODCZEKAJ (${cooldownSeconds} s)"
                                        else -> "TESTUJ POŁĄCZENIE AI"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (!geminiTestResult.isNullOrBlank()) {
                                Text(
                                    text = geminiTestResult.orEmpty(),
                                    color = when {
                                        geminiTestResult.orEmpty().contains("🟢") -> MicroStatusLive
                                        geminiTestResult.orEmpty().contains("🟠") -> MicroStatusWarning
                                        else -> MicroStatusError
                                    },
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // 3. Głos TTS i sygnały
                        SettingsSectionCard(title = "GŁOS TTS (PL) I SYGNAŁY") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.toggleAudio() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (audioEnabled) ButtonPrimaryBg else ButtonSecondaryBg,
                                        contentColor = if (audioEnabled) ButtonPrimaryText else TextSecondary
                                    ),
                                    border = if (audioEnabled) null else BorderStroke(1.dp, ButtonSecondaryBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        if (audioEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (audioEnabled) "WŁ" else "WYŁ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { viewModel.toggleVoiceMode() },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonSecondaryBg, contentColor = ButtonSecondaryText),
                                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1.1f).heightIn(min = 48.dp)
                                ) {
                                    Text(if (voiceMode == "long") "PEŁNY" else "KRÓTKI", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        viewModel.setTtsMode(when (ttsMode) { "AUTO" -> "ONLINE"; "ONLINE" -> "OFFLINE"; else -> "AUTO" })
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonSecondaryBg, contentColor = ButtonSecondaryText),
                                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(ttsMode, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = { viewModel.speak("Systemowy głos Android TTS działa prawidłowo") },
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonSecondaryBg, contentColor = ButtonSecondaryText),
                                border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("TEST GŁOSU TTS (PL)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { viewModel.toggleMultiColliMode() },
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonSecondaryBg, contentColor = ButtonSecondaryText),
                                border = BorderStroke(1.dp, if (multiColliStepByStep) BorderActive else ButtonSecondaryBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (multiColliStepByStep) "Wielopaczki: krok po kroku" else "Wielopaczki: 1 skan = całość",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 4. Opcjonalny klucz własny OpenAI
                        SettingsAccordionCard(
                            title = "Opcjonalny klucz OpenAI",
                            subtitle = if (openAiKey.isNotBlank()) "Własny klucz zapisany" else "Niewymagane",
                            expanded = showOptionalOpenAi,
                            onToggle = { showOptionalOpenAi = !showOptionalOpenAi }
                        ) {
                            OutlinedTextField(
                                value = openAiKey,
                                onValueChange = { viewModel.setOpenAiKey(it) },
                                label = { Text("Klucz OpenAI API", color = TextSecondary, fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = fieldColors
                            )
                            Button(
                                onClick = { viewModel.testOpenAiKey() },
                                enabled = !isTestingOpenAiKey,
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonSecondaryBg, contentColor = ButtonSecondaryText),
                                border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(if (isTestingOpenAiKey) "TESTOWANIE..." else "TESTUJ OPENAI API", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            if (!openAiTestResult.isNullOrBlank()) {
                                Text(
                                    text = openAiTestResult.orEmpty(),
                                    color = if (openAiTestResult.orEmpty().contains("🟢")) MicroStatusLive else MicroStatusError,
                                    fontSize = 11.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { viewModel.setAllowOpenAiVisionFallback(!allowOpenAiVision) }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Zapasowy OCR OpenAI Vision", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Switch(checked = allowOpenAiVision, onCheckedChange = { viewModel.setAllowOpenAiVisionFallback(it) })
                            }
                        }

                        // 5. Szczegóły techniczne (zwijane)
                        SettingsAccordionCard(
                            title = "Szczegóły techniczne",
                            subtitle = "Wersja, modele AI i konserwacja",
                            expanded = showTechnicalDetails,
                            onToggle = { showTechnicalDetails = !showTechnicalDetails },
                            testTag = "settings_technical_details_toggle"
                        ) {
                            val easterEggActive by viewModel.easterEggActive.collectAsStateWithLifecycle()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val progress = viewModel.registerEasterEggClick()
                                        when (progress) {
                                            0 -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            5, 6 -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    .semantics {
                                        contentDescription = "Wersja aplikacji v${com.aistudio.kapikluska.kf5f.BuildConfig.VERSION_NAME} build ${com.aistudio.kapikluska.kf5f.BuildConfig.VERSION_CODE}"
                                    }
                                    .padding(horizontal = 4.dp)
                                    .testTag("settings_version_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Wersja: v${com.aistudio.kapikluska.kf5f.BuildConfig.VERSION_NAME} (build ${com.aistudio.kapikluska.kf5f.BuildConfig.VERSION_CODE})",
                                    color = TextPrimary,
                                    fontSize = 11.sp
                                )
                                if (easterEggActive) {
                                    Text(
                                        "DTA",
                                        color = ChromePlatinum,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier
                                            .background(SurfaceDarkElevated, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text("Rozpoznawanie OCR: chmura z automatycznym trybem lokalnym", color = TextSecondary, fontSize = 10.5.sp)
                            Text("Baza: ${viewModel.getActiveFirestoreDatabaseName()}", color = TextSecondary, fontSize = 10.5.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.testBeepSuccess() },
                                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("BEEP OK", color = TextPrimary, fontSize = 10.sp) }
                                OutlinedButton(
                                    onClick = { viewModel.testBeepDuplicate() },
                                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("DUPLIKAT", color = TextPrimary, fontSize = 10.sp) }
                                OutlinedButton(
                                    onClick = { viewModel.testBeepError() },
                                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("BŁĄD", color = MicroStatusError, fontSize = 10.sp) }
                            }
                            OutlinedButton(
                                onClick = { viewModel.refreshAppAndTempCache() },
                                border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("refresh_temp_cache_button")
                            ) { Text("ODŚWIEŻ CACHE TYMCZASOWY", color = TextPrimary, fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = {
                                    if (onRequestWipeAll != null) {
                                        onDismiss()
                                        onRequestWipeAll()
                                    } else {
                                        showWipeConfirm = true
                                    }
                                },
                                border = BorderStroke(1.dp, MicroStatusError),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wipe_all_session_button")
                            ) { Text("WYCZYŚĆ BAZĘ I BUFOR", color = MicroStatusError, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }

                        Button(
                            onClick = {
                                viewModel.saveSettings()
                                Toast.makeText(context, "Zapisano ustawienia", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("ZAPISZ USTAWIENIA", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            modifier = Modifier.testTag("confirm_wipe_all_dialog"),
            title = {
                Text("WYCZYŚCIĆ CAŁĄ BAZĘ I BUFOR?", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MicroStatusError)
            },
            text = {
                Text(
                    "Ta operacja usunie wszystkie paczki (w buforze, aktywne oraz wydane) z urządzenia i zsynchronizuje czyszczenie z chmurą zespołu. Czy kontynuować?",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeConfirm = false
                        onDismiss()
                        viewModel.wipeAllSessionAndCache()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MicroStatusError, contentColor = OnNeonInk),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_wipe_all_button")
                ) {
                    Text("TAK, WYCZYŚĆ", fontWeight = FontWeight.ExtraBold, color = OnNeonInk)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showWipeConfirm = false },
                    border = BorderStroke(1.dp, ButtonSecondaryBorder),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("cancel_wipe_all_button")
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceInput, RoundedCornerShape(12.dp))
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        content()
    }
}

@Composable
private fun SettingsAccordionCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceInput)
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextMuted, fontSize = 10.sp)
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}
