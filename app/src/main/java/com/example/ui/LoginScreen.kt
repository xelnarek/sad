package com.example.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aistudio.kapikluska.kf5f.R
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private fun foldAsciiKey(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase(Locale.ROOT)
}

@Composable
fun LoginScreen(
    viewModel: AppViewModel = viewModel(),
    selectedModule: String = "GATE",
    onModuleSelected: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val pendingAuthDiagnostic by viewModel.pendingAuthDiagnostic.collectAsStateWithLifecycle()
    val allowedUsers by viewModel.allowedUsers.collectAsStateWithLifecycle()
    val savedWorkspaceEmail by viewModel.userEmail.collectAsStateWithLifecycle()
    val lastOperatorProfile by viewModel.lastOperatorProfile.collectAsStateWithLifecycle()
    val pinProtectedNames by viewModel.operatorPinProtectedNames.collectAsStateWithLifecycle()

    val isDualApp = remember(context) { com.example.data.DeviceInstallationIdentity.isDualAppProfile(context) }
    var errorMsg by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var highlightBrowserFallback by remember { mutableStateOf(false) }
    var highlightAddAccountFallback by remember { mutableStateOf(isDualApp) }

    var editingProfileTarget by remember { mutableStateOf<String?>(null) }
    var showProfileEditorDialog by remember { mutableStateOf(false) }
    var pinPromptProfile by remember { mutableStateOf<String?>(null) }
    var pinPromptInput by remember { mutableStateOf("") }
    var pinPromptError by remember { mutableStateOf("") }

    LaunchedEffect(pendingAuthDiagnostic) {
        val diag = pendingAuthDiagnostic
        if (!diag.isNullOrBlank()) {
            errorMsg = diag
            if (diag.contains("invalid_client", ignoreCase = true) ||
                diag.contains("klon", ignoreCase = true) ||
                diag.contains("Credential", ignoreCase = true)
            ) {
                highlightAddAccountFallback = true
            }
        }
    }

    var verifiedGoogleEmail by remember {
        mutableStateOf(com.example.data.DeviceAuthManager.currentGoogleEmail())
    }
    var isCloudSessionActive by remember {
        mutableStateOf(com.example.data.DeviceAuthManager.isDeviceSessionActive())
    }

    LaunchedEffect(Unit) {
        recoverPendingBrowserGoogleSignIn(
            context = context,
            onSuccess = { _, email ->
                viewModel.reportAuthDiagnostic(null)
                if (!email.isNullOrBlank()) {
                    viewModel.setUserEmail(email)
                }
                coroutineScope.launch {
                    val ok = viewModel.restoreVerifiedGoogleSession(
                        forceTokenRefresh = true,
                        autoEnterIfLoggedOut = false
                    )
                    if (!ok) {
                        viewModel.enterWorkspaceWithVerifiedGoogle()
                    }
                }
            },
            onError = { err ->
                if (err.isNotBlank()) {
                    errorMsg = err
                    highlightAddAccountFallback = true
                }
            }
        )
    }

    DisposableEffect(Unit) {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
        val listener = FirebaseAuth.AuthStateListener { fa ->
            val u = fa.currentUser
            val valid = com.example.data.DeviceAuthManager.isVerifiedGoogleUser(u)
            isCloudSessionActive = valid
            verifiedGoogleEmail = if (valid) u?.email else null
        }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }

    // Deduplicate ASCII/diacritic aliases so Użytkownik and Uzytkownik never appear twice.
    val stationProfiles by remember(allowedUsers) {
        derivedStateOf {
            val grouped = linkedMapOf<String, String>()
            allowedUsers
                .filter { !it.equals("Piotr", ignoreCase = true) && it.isNotBlank() }
                .sortedWith(compareByDescending<String> { name -> name.any { it.code > 127 } }.thenBy { it.lowercase(Locale.ROOT) })
                .forEach { raw ->
                    val key = foldAsciiKey(raw)
                    if (!grouped.containsKey(key)) {
                        grouped[key] = raw.trim()
                    }
                }
            val list = grouped.values.toList()
            if (list.isEmpty()) listOf("Użytkownik", "MAG-01") else list
        }
    }

    val selectedProfile = remember(stationProfiles, lastOperatorProfile) {
        stationProfiles.firstOrNull { it.equals(lastOperatorProfile, ignoreCase = true) }
            ?: stationProfiles.firstOrNull()
            ?: "Użytkownik"
    }

    fun requestEnterAs(profileName: String?) {
        keyboardController?.hide()
        focusManager.clearFocus()
        val target = profileName?.trim()?.takeIf { it.isNotBlank() }
        if (target != null && pinProtectedNames.contains(target.lowercase(Locale.ROOT))) {
            pinPromptProfile = target
            pinPromptInput = ""
            pinPromptError = ""
            return
        }
        val err = viewModel.enterWorkspaceWithVerifiedGoogle(target)
        if (err != null) {
            errorMsg = err
        }
    }

    ApplySystemBarIconStyle(lightStatusBars = false, lightNavigationBars = false)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackdropBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        val minViewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minViewportHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.65f, fill = true))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Cohesive Architectural Graphite & White Emblem
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.45f),
                            spotColor = Color.Black.copy(alpha = 0.55f)
                        )
                        .clip(CircleShape)
                        .background(ChromeBarSurface)
                        .border(1.5.dp, ChromeBarBorderLight, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_kapi_emblem),
                        contentDescription = "Logo KapiKluska",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "KapiKluska",
                    color = CanvasTextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "System operacyjny magazynu",
                    color = CanvasTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Workspace selector: two equal crisp white HD cards on anthracite canvas
                Text(
                    text = "OBSZAR PRACY",
                    color = CanvasTextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WorkspaceAreaCard(
                        title = "Global",
                        subtitle = "Gate, rampa, dyspozytornia",
                        selected = selectedModule == "GATE",
                        testTag = "login_module_gate",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.playUiTap()
                            onModuleSelected("GATE")
                        }
                    )
                    WorkspaceAreaCard(
                        title = "Paczki",
                        subtitle = "Skaner AWB, baza",
                        selected = selectedModule == "PACZKI",
                        testTag = "login_module_paczki",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.playUiTap()
                            onModuleSelected("PACZKI")
                        }
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (isCloudSessionActive) {
                    val activeGoogleMail = verifiedGoogleEmail ?: savedWorkspaceEmail ?: AppViewModel.DEFAULT_WORKSPACE_EMAIL

                    // Clean Google session row (crisp white HD card)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 4.dp,
                                shape = RoundedCornerShape(12.dp),
                                ambientColor = Color.Black.copy(alpha = 0.28f),
                                spotColor = Color.Black.copy(alpha = 0.36f)
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(MicroStatusLive, CircleShape)
                        )
                        Text(
                            text = activeGoogleMail,
                            color = TextPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceVariantDark)
                                .border(1.dp, BorderSecondary, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Pełny dostęp",
                                color = TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Primary action button: deep obsidian fill, hairline chrome border, crisp white ink
                    Button(
                        onClick = { requestEnterAs(selectedProfile) },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ButtonPrimaryBg,
                            contentColor = ButtonPrimaryText,
                            disabledContainerColor = DarkBackgroundElevated,
                            disabledContentColor = CanvasTextMuted
                        ),
                        border = BorderStroke(1.dp, ChromeBarBorderLight),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("login_enter_verified_button")
                    ) {
                        Text(
                            text = "WEJDŹ DO SYSTEMU",
                            color = ButtonPrimaryText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            letterSpacing = 0.6.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Balanced station profiles grid (zero orphans)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PROFIL STANOWISKA",
                            color = CanvasTextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        )
                        Text(
                            text = "Aktywny: $selectedProfile",
                            color = CanvasTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    val hasOddProfiles = stationProfiles.size % 2 == 1
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        stationProfiles.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { opName ->
                                    val isLastSelected = opName.equals(selectedProfile, ignoreCase = true)
                                    val hasPin = pinProtectedNames.contains(opName.lowercase(Locale.ROOT))
                                    StationProfileTile(
                                        name = opName,
                                        isSelected = isLastSelected,
                                        hasPin = hasPin,
                                        modifier = Modifier.weight(1f),
                                        onClick = { requestEnterAs(opName) },
                                        onEditClick = {
                                            editingProfileTarget = opName
                                            showProfileEditorDialog = true
                                        }
                                    )
                                }
                                if (pair.size == 1) {
                                    // Fill the remaining grid slot with the operator name/PIN action — zero orphan
                                    StationActionTile(
                                        label = "Nazwa / PIN",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            editingProfileTarget = null
                                            showProfileEditorDialog = true
                                        }
                                    )
                                }
                            }
                        }

                        if (!hasOddProfiles) {
                            StationActionTile(
                                label = "Dodaj lub edytuj nazwę operatora / PIN",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    editingProfileTarget = null
                                    showProfileEditorDialog = true
                                }
                            )
                        }
                    }
                } else {
                    // Unauthenticated Google Sign-In state (crisp HD white card on anthracite)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 4.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = Color.Black.copy(alpha = 0.28f),
                                spotColor = Color.Black.copy(alpha = 0.36f)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Logowanie zespołu Google",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                        Text(
                            text = "Zweryfikowane konto Google daje pełny dostęp do bazy online. W klonie Dual App użyj przycisku przeglądarki poniżej, jeśli systemowe okno Google nie odpowiada.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.5.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            isLoading = true
                            errorMsg = ""
                            viewModel.reportAuthDiagnostic(null)
                            coroutineScope.launch {
                                performGoogleSignIn(
                                    context = context,
                                    onSuccess = { _, email ->
                                        highlightBrowserFallback = false
                                        if (!email.isNullOrBlank()) {
                                            viewModel.setUserEmail(email)
                                        }
                                        coroutineScope.launch {
                                            val ok = viewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = true,
                                                autoEnterIfLoggedOut = false
                                            )
                                            isLoading = false
                                            if (ok) {
                                                Toast.makeText(context, "Zalogowano przez Google LIVE", Toast.LENGTH_SHORT).show()
                                            } else {
                                                errorMsg = viewModel.enterWorkspaceWithVerifiedGoogle() ?: ""
                                            }
                                        }
                                    },
                                    onError = { err ->
                                        highlightBrowserFallback = true
                                        highlightAddAccountFallback = true
                                        errorMsg = err
                                        isLoading = false
                                    }
                                )
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ButtonPrimaryBg,
                            contentColor = ButtonPrimaryText
                        ),
                        border = BorderStroke(1.dp, ChromeBarBorderLight),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("login_google_cloud_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudQueue,
                            contentDescription = null,
                            tint = ButtonPrimaryText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ZALOGUJ PRZEZ GOOGLE",
                            color = ButtonPrimaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            isLoading = true
                            errorMsg = ""
                            viewModel.reportAuthDiagnostic(null)
                            coroutineScope.launch {
                                performBrowserGoogleSignIn(
                                    context = context,
                                    onSuccess = { _, email ->
                                        highlightBrowserFallback = false
                                        if (!email.isNullOrBlank()) {
                                            viewModel.setUserEmail(email)
                                        }
                                        coroutineScope.launch {
                                            val ok = viewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = true,
                                                autoEnterIfLoggedOut = false
                                            )
                                            isLoading = false
                                            if (ok) {
                                                Toast.makeText(context, "Zalogowano przez przeglądarkę Google LIVE", Toast.LENGTH_SHORT).show()
                                            } else {
                                                errorMsg = viewModel.enterWorkspaceWithVerifiedGoogle() ?: ""
                                            }
                                        }
                                    },
                                    onError = { err ->
                                        highlightAddAccountFallback = true
                                        errorMsg = err
                                        isLoading = false
                                    }
                                )
                            }
                        },
                        enabled = !isLoading,
                        border = BorderStroke(
                            width = if (highlightBrowserFallback) 1.5.dp else 1.dp,
                            color = if (highlightBrowserFallback) BorderActive else ButtonSecondaryBorder
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ButtonSecondaryBg,
                            contentColor = ButtonSecondaryText
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("login_google_browser_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = ButtonSecondaryText,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Zaloguj przez przeglądarkę (Dual App)",
                            color = ButtonSecondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isDualApp || highlightAddAccountFallback) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                val opened = openAddGoogleAccountSettings(context)
                                if (!opened) {
                                    errorMsg = "Ten system Dual App blokuje dodawanie konta Google w ustawieniach. Napraw Web client secret w Firebase Console -> Authentication -> Google -> Web SDK configuration."
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Po dodaniu konta Google w tym profilu wróć tutaj i kliknij ZALOGUJ PRZEZ GOOGLE.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            enabled = !isLoading,
                            border = BorderStroke(1.dp, ButtonSecondaryBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SurfaceDark,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("login_add_google_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ManageAccounts,
                                contentDescription = "Dodaj konto Google w profilu Dual App",
                                tint = TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Dodaj konto Google w profilu (Dual App)",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = errorMsg.isNotEmpty(),
                    enter = expandVertically(tween(160)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 3.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    ambientColor = Color.Black.copy(alpha = 0.25f)
                                )
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceDark)
                                .border(1.dp, MicroStatusError.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(7.dp)
                                    .background(MicroStatusError, CircleShape)
                            )
                            Text(
                                text = errorMsg,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isLoading,
                    enter = expandVertically(tween(150)) + fadeIn(tween(140)),
                    exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(modifier = Modifier.height(14.dp))
                        CircularProgressIndicator(
                            color = CanvasTextPrimary,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }

                if (isCloudSessionActive) {
                    Spacer(modifier = Modifier.height(14.dp))
                    TextButton(
                        onClick = { viewModel.disconnectGoogleCloud() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("login_switch_google_account_button")
                    ) {
                        Text(
                            text = "Zmień lub wyloguj konto Google",
                            color = CanvasTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(BorderOnCanvas, CircleShape)
                )
                Text(
                    text = "KAPIKLUSKA WMS • ANTHRACITE HD",
                    color = CanvasTextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }

    if (showProfileEditorDialog) {
        val targetHasPin = editingProfileTarget?.let { pinProtectedNames.contains(it.lowercase(Locale.ROOT)) } == true
        val callerIsAdmin = viewModel.isAdmin()
        OperatorProfileEditorDialog(
            initialName = editingProfileTarget.orEmpty(),
            hasExistingPin = targetHasPin,
            requireCurrentPin = targetHasPin && !callerIsAdmin,
            onDismiss = { showProfileEditorDialog = false },
            onSave = { newName, pinInput, shouldUpdatePin, currentPin ->
                val ok = viewModel.saveOperatorProfile(
                    newName = newName,
                    renameFrom = editingProfileTarget,
                    pin4Digits = pinInput,
                    updatePin = shouldUpdatePin,
                    currentPin = currentPin
                )
                if (ok) {
                    showProfileEditorDialog = false
                    Toast.makeText(context, "Zapisano profil: ${newName.trim()}", Toast.LENGTH_SHORT).show()
                }
                ok
            }
        )
    }

    pinPromptProfile?.let { targetName ->
        AlertDialog(
            onDismissRequest = { pinPromptProfile = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(14.dp),
            title = {
                Text(
                    text = "PIN stanowiska: $targetName",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Wpisz 4-cyfrowy kod PIN, aby przełączyć profil operatora dla logów audytowych.",
                        fontSize = 12.5.sp,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = pinPromptInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(4)
                            pinPromptInput = filtered
                            pinPromptError = ""
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        placeholder = { Text("••••", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BorderActive,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput,
                            cursorColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_pin_input")
                    )
                    if (pinPromptError.isNotEmpty()) {
                        Text(text = pinPromptError, color = MicroStatusError, fontSize = 11.5.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (viewModel.verifyOperatorPin(targetName, pinPromptInput)) {
                            pinPromptProfile = null
                            val err = viewModel.enterWorkspaceWithVerifiedGoogle(targetName)
                            if (err != null) errorMsg = err
                        } else {
                            pinPromptError = "Nieprawidłowy kod PIN."
                        }
                    },
                    enabled = pinPromptInput.length == 4,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ButtonPrimaryBg,
                        contentColor = ButtonPrimaryText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Potwierdź", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pinPromptProfile = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Anuluj", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun WorkspaceAreaCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = SurfaceDark
    val borderColor = if (selected) BorderActive else BorderSecondary
    val borderWidth = if (selected) 2.dp else 1.dp
    val cardShape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .heightIn(min = 86.dp)
            .shadow(
                elevation = if (selected) 8.dp else 3.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.34f),
                spotColor = Color.Black.copy(alpha = 0.44f)
            )
            .clip(cardShape)
            .background(bgColor)
            .border(borderWidth, borderColor, cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 15.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = if (selected) TextPrimary else TextSecondary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(BorderActive, CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .border(1.5.dp, BorderLight, CircleShape)
                )
            }
        }
        Text(
            text = subtitle,
            color = if (selected) TextSecondary else TextMuted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StationProfileTile(
    name: String,
    isSelected: Boolean,
    hasPin: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onEditClick: () -> Unit
) {
    val bg = if (isSelected) SurfaceVariantDark else SurfaceDark
    val borderColor = if (isSelected) BorderActive else BorderSecondary
    val borderWidth = if (isSelected) 1.5.dp else 1.dp
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = modifier
            .heightIn(min = 50.dp)
            .shadow(
                elevation = if (isSelected) 5.dp else 2.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.25f)
            )
            .clip(shape)
            .background(bg)
            .border(borderWidth, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (hasPin) Icons.Filled.Lock else Icons.Filled.Person,
            contentDescription = if (hasPin) "Profil chroniony PIN" else null,
            tint = if (isSelected) TextPrimary else TextMuted,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = name,
            color = if (isSelected) TextPrimary else TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onEditClick,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Edytuj nazwę lub PIN profilu $name",
                tint = TextMuted,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun StationActionTile(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .heightIn(min = 50.dp)
            .shadow(
                elevation = 2.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(ButtonSecondaryBg)
            .border(1.dp, ButtonSecondaryBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OperatorProfileEditorDialog(
    initialName: String,
    hasExistingPin: Boolean,
    requireCurrentPin: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (name: String, pin: String?, updatePin: Boolean, currentPin: String?) -> Boolean
) {
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    var currentPinInput by remember(initialName) { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var removePin by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = if (initialName.isBlank()) "Nowy profil operatora" else "Edytuj profil: $initialName",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Czytelna nazwa trafi do logów audytowych. PIN jest opcjonalny i służy tylko do zmiany osoby na współdzielonym telefonie.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it.take(28)
                        validationError = ""
                    },
                    label = { Text("Nazwa operatora", color = TextMuted) },
                    placeholder = { Text("np. Marek — Rampa 2", color = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BorderActive,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput,
                        cursorColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("operator_profile_name_input")
                )
                if (requireCurrentPin) {
                    OutlinedTextField(
                        value = currentPinInput,
                        onValueChange = {
                            currentPinInput = it.filter { ch -> ch.isDigit() }.take(4)
                            validationError = ""
                        },
                        label = { Text("Obecny PIN (4 cyfry)", color = TextMuted) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BorderActive,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput,
                            cursorColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("operator_profile_current_pin_input")
                    )
                }
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = it.filter { ch -> ch.isDigit() }.take(4)
                        if (pinInput.isNotEmpty()) removePin = false
                        validationError = ""
                    },
                    label = {
                        Text(
                            if (hasExistingPin) "Nowy PIN 4 cyfry (opcjonalnie)" else "PIN 4 cyfry (opcjonalnie)",
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BorderActive,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput,
                        cursorColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("operator_profile_pin_input")
                )
                if (hasExistingPin) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                removePin = !removePin
                                if (removePin) pinInput = ""
                            }
                    ) {
                        Checkbox(
                            checked = removePin,
                            onCheckedChange = {
                                removePin = it
                                if (it) pinInput = ""
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ButtonPrimaryBg,
                                checkmarkColor = ButtonPrimaryText,
                                uncheckedColor = BorderLight
                            )
                        )
                        Text("Usuń obecny PIN dla tego profilu", fontSize = 12.sp, color = TextSecondary)
                    }
                }
                if (validationError.isNotEmpty()) {
                    Text(text = validationError, color = MicroStatusError, fontSize = 11.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = nameInput.trim()
                    if (trimmed.isBlank()) {
                        validationError = "Wpisz nazwę operatora."
                        return@Button
                    }
                    if (pinInput.isNotEmpty() && pinInput.length != 4) {
                        validationError = "PIN musi mieć dokładnie 4 cyfry."
                        return@Button
                    }
                    val updatePin = removePin || pinInput.length == 4
                    val pinToSave = if (removePin) "" else pinInput.takeIf { it.length == 4 }
                    val isRenaming = initialName.isNotBlank() && !trimmed.equals(initialName.trim(), ignoreCase = true)
                    if (requireCurrentPin && (isRenaming || updatePin) && currentPinInput.length != 4) {
                        validationError = "Wpisz obecny 4-cyfrowy PIN, aby zmienić nazwę lub PIN."
                        return@Button
                    }
                    val ok = onSave(trimmed, pinToSave, updatePin, currentPinInput.takeIf { it.isNotBlank() })
                    if (!ok) {
                        validationError = if (requireCurrentPin && (isRenaming || updatePin)) {
                            "Nieprawidłowy obecny PIN."
                        } else {
                            "Nie udało się zapisać profilu."
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ButtonPrimaryBg,
                    contentColor = ButtonPrimaryText
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Zapisz", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Anuluj", color = TextSecondary)
            }
        }
    )
}


private val googleCredentialMutex = kotlinx.coroutines.sync.Mutex()

private tailrec fun Context?.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal data class BrowserGoogleErrorDiagnostic(
    val userMessage: String,
    val isInvalidClientSecret: Boolean = false
)

internal fun diagnoseBrowserGoogleSignInError(
    error: Throwable,
    webClientId: String = "",
    projectId: String = ""
): BrowserGoogleErrorDiagnostic {
    val raw = listOfNotNull(error.localizedMessage, error.message, error.cause?.message)
        .joinToString(" | ")
    val lower = raw.lowercase(java.util.Locale.ROOT)

    if (lower.contains("invalid_client") || lower.contains("client secret is invalid")) {
        val projectLabel = projectId.trim().ifBlank { "gen-lang-client-0133869074" }
        val clientSuffix = webClientId.trim().takeIf { it.isNotBlank() }?.let { " (klient Web: ...${it.takeLast(18)})" }.orEmpty()
        return BrowserGoogleErrorDiagnostic(
            isInvalidClientSecret = true,
            userMessage = "Błąd konfiguracji serwera Firebase (HTTP 401 invalid_client): " +
                "projekt $projectLabel ma nieprawidłowy Web client secret$clientSuffix.\n\n" +
                "Naprawa stała (bez zmiany APK): Google Cloud Console -> APIs & Services -> Credentials -> skopiuj Client Secret klienta Web i wklej go w Firebase Console -> Authentication -> Sign-in method -> Google -> Web SDK configuration.\n\n" +
                "Obejście w klonie Dual App teraz: kliknij „DODAJ KONTO GOOGLE W PROFILU (DUAL APP)” poniżej, zaloguj konto w tym profilu i użyj przycisku „ZALOGUJ PRZEZ GOOGLE” (nie wymaga client_secret)."
        )
    }

    if (lower.contains("redirect_uri_mismatch") || lower.contains("unauthorized_domain")) {
        val projectLabel = projectId.trim().ifBlank { "gen-lang-client-0133869074" }
        return BrowserGoogleErrorDiagnostic(
            userMessage = "Błąd domeny OAuth (redirect_uri_mismatch): upewnij się, że w Google Cloud Console -> Credentials jest wpisany adres https://$projectLabel.firebaseapp.com/__/auth/handler."
        )
    }

    if (lower.contains("canceled") || lower.contains("cancelled") || lower.contains("12501") || lower.contains("operation_canceled")) {
        return BrowserGoogleErrorDiagnostic(
            userMessage = "Anulowano logowanie Google w przeglądarce."
        )
    }

    if (lower.contains("network") || lower.contains("unable to resolve host") || lower.contains("timeout")) {
        return BrowserGoogleErrorDiagnostic(
            userMessage = "Brak połączenia sieciowego podczas logowania Google w przeglądarce."
        )
    }

    val concise = raw
        .substringBefore("httpMetadata:")
        .substringBefore(", httpMetadata")
        .trim()
        .take(220)
        .ifBlank { "sprawdź połączenie i konfigurację OAuth w przeglądarce" }
    return BrowserGoogleErrorDiagnostic(
        userMessage = "Błąd logowania Google w przeglądarce: $concise"
    )
}

fun openAddGoogleAccountSettings(context: Context): Boolean {
    val hostContext = context.findActivity() ?: context
    val candidates = listOf(
        Intent(Settings.ACTION_ADD_ACCOUNT).apply {
            putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))
        },
        Intent(Settings.ACTION_SYNC_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in candidates) {
        if (hostContext !is android.app.Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            hostContext.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    return false
}

private sealed interface CredentialSignInOutcome {
    data class Success(val displayName: String?, val email: String?) : CredentialSignInOutcome
    data class Failure(val message: String) : CredentialSignInOutcome
}

private suspend fun signInWithCredentialManagerInternal(
    context: Context
): CredentialSignInOutcome {
    return try {
        val activityContext = context.findActivity() ?: context
        val credentialManager = CredentialManager.create(activityContext)
        val webClientId = context.getString(R.string.default_web_client_id).trim()
        if (webClientId.isBlank()) {
            return CredentialSignInOutcome.Failure("Brak konfiguracji Google OAuth Web Client ID.")
        }

        // One credential option per GetCredentialRequest for Android API 36 bottom-sheet responsiveness
        val googleOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val result = credentialManager.getCredential(context = activityContext, request = request)
        val credential = result.credential

        if (credential is androidx.credentials.CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val idToken = googleIdTokenCredential.idToken
            val authCredential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = FirebaseAuth.getInstance().signInWithCredential(authCredential).await()
            val user = authResult.user
            if (user == null || user.isAnonymous) {
                CredentialSignInOutcome.Failure("Logowanie Google nie utworzyło prawidłowej sesji.")
            } else {
                CredentialSignInOutcome.Success(
                    user.displayName ?: googleIdTokenCredential.displayName,
                    user.email ?: googleIdTokenCredential.id
                )
            }
        } else {
            CredentialSignInOutcome.Failure("Nieobsługiwany typ poświadczeń Google.")
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Google Sign-In cancelled or rejected by Play Services: ${e.message}", e)
        CredentialSignInOutcome.Failure(
            "Logowanie systemowe Google przerwane. Jeśli to klon Xiaomi Dual App bez zalogowanego konta Google w tym profilu, kliknij DODAJ KONTO GOOGLE W PROFILU lub ZALOGUJ PRZEZ PRZEGLĄDARKĘ."
        )
    } catch (_: NoCredentialException) {
        Log.w("Auth", "No Google credentials configured on device/profile")
        CredentialSignInOutcome.Failure(
            "Brak konta Google widocznego w tym profilu (Dual App). Kliknij DODAJ KONTO GOOGLE W PROFILU (DUAL APP) poniżej i wróć tutaj."
        )
    } catch (e: GetCredentialProviderConfigurationException) {
        Log.e("Auth", "Credential Manager provider configuration error", e)
        CredentialSignInOutcome.Failure(
            "Usługi Google Play blokują wybór konta w tym profilu — użyj DODAJ KONTO GOOGLE W PROFILU lub ZALOGUJ PRZEZ PRZEGLĄDARKĘ."
        )
    } catch (e: GetCredentialUnsupportedException) {
        Log.e("Auth", "Credential Manager unsupported on device", e)
        CredentialSignInOutcome.Failure(
            "Brak obsługi Credential Manager w tym profilu — użyj ZALOGUJ PRZEZ PRZEGLĄDARKĘ poniżej."
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Throwable) {
        Log.e("Auth", "Google sign-in failed", e)
        CredentialSignInOutcome.Failure(
            "Nie udało się zalogować przez Google: ${e.localizedMessage ?: "spróbuj dodać konto w profilu lub zalogować przez przeglądarkę"}"
        )
    }
}

suspend fun performGoogleSignIn(
    context: Context,
    onSuccess: (displayName: String?, email: String?) -> Unit,
    onError: (String) -> Unit
) {
    googleCredentialMutex.withLock {
        when (val outcome = signInWithCredentialManagerInternal(context)) {
            is CredentialSignInOutcome.Success -> onSuccess(outcome.displayName, outcome.email)
            is CredentialSignInOutcome.Failure -> onError(outcome.message)
        }
    }
}

suspend fun recoverPendingBrowserGoogleSignIn(
    context: Context? = null,
    onSuccess: (displayName: String?, email: String?) -> Unit,
    onError: (String) -> Unit = {}
) {
    try {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull() ?: return
        val pendingTask = auth.pendingAuthResult ?: return
        val authResult = pendingTask.await()
        val user = authResult?.user ?: return
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) {
            onError("Sesja Google wymaga zweryfikowanego adresu e-mail.")
            return
        }
        onSuccess(user.displayName, user.email)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Throwable) {
        Log.w("Auth", "Pending browser OAuth recovery failed: ${e.message}", e)
        val webClientId = context?.let { runCatching { it.getString(R.string.default_web_client_id) }.getOrDefault("") }.orEmpty()
        val projectId = context?.let { runCatching { it.getString(R.string.project_id) }.getOrDefault("") }.orEmpty()
        onError(diagnoseBrowserGoogleSignInError(e, webClientId = webClientId, projectId = projectId).userMessage)
    }
}

suspend fun performBrowserGoogleSignIn(
    context: Context,
    onSuccess: (displayName: String?, email: String?) -> Unit,
    onError: (String) -> Unit
) {
    googleCredentialMutex.withLock {
        try {
            val activity = context.findActivity()
            if (activity == null) {
                onError("Nie udało się otworzyć przeglądarki — uruchom ponownie aplikację.")
                return@withLock
            }
            val auth = FirebaseAuth.getInstance()
            val pendingTask = auth.pendingAuthResult
            if (pendingTask != null) {
                val pendingResult = try {
                    pendingTask.await()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (stale: Throwable) {
                    Log.w("Auth", "Clearing stale pending browser OAuth result before fresh attempt: ${stale.message}")
                    null
                }
                val pendingUser = pendingResult?.user
                if (pendingUser != null && com.example.data.DeviceAuthManager.isVerifiedGoogleUser(pendingUser)) {
                    onSuccess(pendingUser.displayName, pendingUser.email)
                    return@withLock
                }
            }

            val provider = OAuthProvider.newBuilder("google.com")
                .setScopes(listOf("email", "profile"))
                .addCustomParameter("prompt", "select_account")
                .build()

            val authResult = auth.startActivityForSignInWithProvider(activity, provider).await()
            val user = authResult.user
            if (user == null || !com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) {
                onError("Logowanie Google w przeglądarce nie utworzyło zweryfikowanej sesji.")
                return@withLock
            }
            onSuccess(user.displayName, user.email)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Log.e("Auth", "Browser Google OAuth failed", e)
            val webClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrDefault("")
            val projectId = runCatching { context.getString(R.string.project_id) }.getOrDefault("")
            val diag = diagnoseBrowserGoogleSignInError(e, webClientId = webClientId, projectId = projectId)
            if (diag.isInvalidClientSecret) {
                Log.w("Auth", "Browser OAuth hit invalid_client; attempting Credential Manager Google Sign-In fallback")
                when (val fallbackOutcome = signInWithCredentialManagerInternal(context)) {
                    is CredentialSignInOutcome.Success -> {
                        onSuccess(fallbackOutcome.displayName, fallbackOutcome.email)
                        return@withLock
                    }
                    is CredentialSignInOutcome.Failure -> {
                        Log.w("Auth", "Credential Manager fallback after invalid_client did not complete: ${fallbackOutcome.message}")
                    }
                }
            }
            onError(diag.userMessage)
        }
    }
}

suspend fun attemptSilentGoogleSignIn(
    context: Context,
    onSuccess: (displayName: String?, email: String?) -> Unit,
    onUnauthenticated: () -> Unit
) {
    val existingUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
    if (com.example.data.DeviceAuthManager.isVerifiedGoogleUser(existingUser) && existingUser != null) {
        onSuccess(existingUser.displayName, existingUser.email)
        return
    }

    googleCredentialMutex.withLock {
        try {
            val recheckedUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            if (com.example.data.DeviceAuthManager.isVerifiedGoogleUser(recheckedUser) && recheckedUser != null) {
                onSuccess(recheckedUser.displayName, recheckedUser.email)
                return@withLock
            }

            val webClientId = context.getString(R.string.default_web_client_id).trim()
            if (webClientId.isBlank()) {
                onUnauthenticated()
                return@withLock
            }

            val activityContext = context.findActivity() ?: context
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(context = activityContext, request = request)
            val credential = result.credential

            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val authCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(authCredential).await()
                val user = authResult.user
                if (com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) && user != null) {
                    onSuccess(
                        user.displayName ?: googleIdTokenCredential.displayName,
                        user.email ?: googleIdTokenCredential.id
                    )
                    return@withLock
                }
            }
            onUnauthenticated()
        } catch (_: NoCredentialException) {
            Log.d("Auth", "No previously authorized Google account for silent sign-in")
            onUnauthenticated()
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Silent sign-in cancelled: ${e.message}")
            onUnauthenticated()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Log.w("Auth", "Silent Google sign-in skipped: ${e.localizedMessage}")
            onUnauthenticated()
        }
    }
}

suspend fun performGoogleSignOut(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context)
                .clearCredentialState(ClearCredentialStateRequest())
        }
        runCatching {
            FirebaseAuth.getInstance().signOut()
        }
    }
}
