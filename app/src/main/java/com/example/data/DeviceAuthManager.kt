package com.example.data

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GetTokenResult
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.GeneralSecurityException
import java.util.Locale

enum class TokenHealthState {
    VALID,
    TRANSIENT_OFFLINE,
    INVALIDATED
}

data class TokenHealthClassification(
    val state: TokenHealthState,
    val isAdminClaim: Boolean = false,
    val diagnosticMessage: String? = null
)

data class PermissionDeniedRecoveryOutcome(
    val refreshedValid: Boolean,
    val sessionInvalidated: Boolean,
    val diagnosticMessage: String? = null,
    val tokenClaimsSummary: String? = null,
    val serverRejectionReason: String? = null
)

data class GoogleSessionEvaluation(
    val isVerifiedGoogle: Boolean,
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val isAdmin: Boolean = false,
    val tokenRefreshed: Boolean = false,
    val hasTrustedAdminAuthority: Boolean = false,
    val tokenInvalidated: Boolean = false,
    val authErrorDiagnostic: String? = null
)

/**
 * Evaluates Firebase Authentication strictly against verified Google Sign-In credentials.
 * Anonymous authentication is permanently disabled; all warehouse devices and cloned
 * instances must authenticate with a verified Google account (such as an admin email in
 * ADMIN_EMAILS or an authorized employee Google account) while retaining separate per-installation presence.
 */
object DeviceAuthManager {
    private const val TAG = "DeviceAuthManager"
    const val PRIMARY_ADMIN_EMAIL = "xelnarek2@gmail.com"
    val ADMIN_EMAILS: Set<String> = setOf(
        "xelnarek2@gmail.com",
        "xelnarek@gmail.com"
    )
    private const val TOKEN_REFRESH_TIMEOUT_MS = 8_000L
    private const val CACHE_TOKEN_TIMEOUT_MS = 4_000L
    private const val ADMIN_DOC_TIMEOUT_MS = 5_000L
    private val tokenCheckMutex = Mutex()

    fun isVerifiedGoogleSession(
        uid: String?,
        isAnonymous: Boolean,
        emailVerified: Boolean,
        providerIds: List<String>,
        email: String?
    ): Boolean {
        return !uid.isNullOrBlank() &&
            !isAnonymous &&
            emailVerified &&
            !email.isNullOrBlank() &&
            providerIds.any { it == "google.com" }
    }

    fun isVerifiedGoogleUser(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return isVerifiedGoogleSession(
            uid = user.uid,
            isAnonymous = user.isAnonymous,
            emailVerified = user.isEmailVerified,
            providerIds = user.providerData.mapNotNull { it.providerId },
            email = user.email
        )
    }

    fun isAdminEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return normalized.isNotEmpty() && normalized in ADMIN_EMAILS
    }

    fun isPrimaryAdminEmail(
        email: String?,
        emailVerified: Boolean,
        providerIds: List<String>,
        isAnonymous: Boolean
    ): Boolean {
        return !isAnonymous &&
            emailVerified &&
            providerIds.any { it == "google.com" } &&
            isAdminEmail(email)
    }

    internal fun isTransientNetworkError(error: Throwable?): Boolean {
        var cursor = error
        while (cursor != null) {
            if (cursor is TimeoutCancellationException ||
                cursor is FirebaseNetworkException ||
                cursor is UnknownHostException ||
                cursor is SocketTimeoutException ||
                cursor is InterruptedIOException
            ) {
                return true
            }
            val msg = cursor.message?.lowercase(Locale.ROOT).orEmpty()
            if (msg.contains("network error") ||
                msg.contains("unable to resolve host") ||
                msg.contains("timeout") ||
                msg.contains("timed out") ||
                msg.contains("failed to connect")
            ) {
                return true
            }
            cursor = cursor.cause
        }
        return false
    }

    internal fun isPermanentAuthOrKeystoreError(error: Throwable?): Boolean {
        var cursor = error
        while (cursor != null) {
            if (cursor is FirebaseAuthInvalidUserException ||
                cursor is FirebaseAuthInvalidCredentialsException ||
                cursor is GeneralSecurityException
            ) {
                return true
            }
            if (cursor is FirebaseAuthException) {
                val code = cursor.errorCode.uppercase(Locale.ROOT)
                if (code in setOf(
                        "ERROR_USER_TOKEN_EXPIRED",
                        "ERROR_INVALID_USER_TOKEN",
                        "ERROR_USER_DISABLED",
                        "ERROR_USER_NOT_FOUND",
                        "ERROR_TOKEN_REFRESH_FAILED",
                        "ERROR_CUSTOM_TOKEN_MISMATCH",
                        "ERROR_INVALID_CUSTOM_TOKEN",
                        "ERROR_OPERATION_NOT_ALLOWED",
                        "ERROR_REQUIRES_RECENT_LOGIN"
                    )
                ) {
                    return true
                }
            }
            val msg = cursor.message?.lowercase(Locale.ROOT).orEmpty()
            if (msg.contains("user token") ||
                msg.contains("refresh token") ||
                msg.contains("token has expired") ||
                msg.contains("token has been revoked") ||
                msg.contains("invalid_grant") ||
                msg.contains("keystore") ||
                msg.contains("aeadbadtag") ||
                msg.contains("could not decrypt")
            ) {
                return true
            }
            cursor = cursor.cause
        }
        return false
    }

    internal fun classifyFirebaseIdTokenState(
        email: String?,
        forceRefreshRequested: Boolean,
        forceRefreshedToken: String?,
        forceRefreshSignInProvider: String?,
        forceRefreshEmailVerified: Boolean?,
        forceRefreshAdminClaim: Boolean,
        forceRefreshError: Throwable?,
        cachedToken: String?,
        cachedSignInProvider: String?,
        cachedEmailVerified: Boolean?,
        cachedExpirationMs: Long?,
        cachedAdminClaim: Boolean,
        userEmailVerifiedFallback: Boolean,
        isNetworkOnline: Boolean,
        invokedFromPermissionDenied: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): TokenHealthClassification {
        val accountLabel = email?.trim()?.takeIf { it.isNotBlank() } ?: "klon / Dual App"

        if (forceRefreshRequested && forceRefreshError == null && !forceRefreshedToken.isNullOrBlank()) {
            val providerValid = forceRefreshSignInProvider.isNullOrBlank() || forceRefreshSignInProvider == "google.com"
            val emailVerifiedValid = forceRefreshEmailVerified ?: userEmailVerifiedFallback
            if (!providerValid || !emailVerifiedValid) {
                return TokenHealthClassification(
                    state = TokenHealthState.INVALIDATED,
                    diagnosticMessage = "Sesja Google ($accountLabel) nie posiada zweryfikowanego tokenu google.com — zaloguj się ponownie."
                )
            }
            return TokenHealthClassification(
                state = TokenHealthState.VALID,
                isAdminClaim = forceRefreshAdminClaim
            )
        }

        if (isPermanentAuthOrKeystoreError(forceRefreshError)) {
            return TokenHealthClassification(
                state = TokenHealthState.INVALIDATED,
                diagnosticMessage = "Sesja Google ($accountLabel) wygasła lub pochodzi ze sklonowanego profilu — zaloguj się ponownie (w klonie użyj przeglądarki)."
            )
        }

        val cachedProviderOk = cachedSignInProvider.isNullOrBlank() || cachedSignInProvider == "google.com"
        val cachedEmailOk = cachedEmailVerified ?: userEmailVerifiedFallback
        val cachedNotExpired = cachedExpirationMs == null || cachedExpirationMs > (nowMillis + 15_000L)
        val cachedTokenValid = !cachedToken.isNullOrBlank() && cachedProviderOk && cachedEmailOk && cachedNotExpired

        if (!forceRefreshRequested) {
            if (cachedTokenValid) {
                return TokenHealthClassification(
                    state = TokenHealthState.VALID,
                    isAdminClaim = cachedAdminClaim
                )
            }
            if (!isNetworkOnline) {
                return TokenHealthClassification(
                    state = TokenHealthState.TRANSIENT_OFFLINE,
                    isAdminClaim = cachedAdminClaim
                )
            }
            return TokenHealthClassification(
                state = TokenHealthState.INVALIDATED,
                diagnosticMessage = "Brak ważnego tokenu Firebase dla konta $accountLabel — wymagane ponowne logowanie Google."
            )
        }

        // Forced refresh failed or returned blank token.
        if (!isNetworkOnline || isTransientNetworkError(forceRefreshError)) {
            return if (!isNetworkOnline || (cachedTokenValid && !invokedFromPermissionDenied)) {
                TokenHealthClassification(
                    state = TokenHealthState.TRANSIENT_OFFLINE,
                    isAdminClaim = cachedAdminClaim
                )
            } else {
                TokenHealthClassification(
                    state = TokenHealthState.INVALIDATED,
                    diagnosticMessage = "Nie udało się odświeżyć tokenu Google ($accountLabel) w tym profilu — zaloguj się ponownie."
                )
            }
        }

        if (invokedFromPermissionDenied || !cachedTokenValid) {
            return TokenHealthClassification(
                state = TokenHealthState.INVALIDATED,
                diagnosticMessage = "Odmowa uprawnień Firestore (brak ważnego tokenu Google dla $accountLabel w tym profilu/klonie). Zaloguj się ponownie przez przeglądarkę lub konto Google."
            )
        }

        return TokenHealthClassification(
            state = TokenHealthState.VALID,
            isAdminClaim = cachedAdminClaim
        )
    }

    internal fun extractSignInProvider(tokenResult: GetTokenResult?): String? {
        val direct = tokenResult?.signInProvider?.trim()?.takeIf { it.isNotBlank() }
        if (direct != null) return direct
        val firebaseClaim = tokenResult?.claims?.get("firebase") as? Map<*, *>
        return (firebaseClaim?.get("sign_in_provider") as? String)?.trim()?.takeIf { it.isNotBlank() }
    }

    internal fun buildPermissionDeniedDiagnostic(
        email: String?,
        signInProvider: String?,
        emailVerified: Boolean?,
        appCheckError: String?
    ): String {
        val who = email?.trim()?.takeIf { it.isNotBlank() } ?: "klon Dual App"
        return if (!appCheckError.isNullOrBlank()) {
            "App Check zablokował dostęp dla $who ($appCheckError) — wyłącz wymuszanie App Check dla Firestore lub zarejestruj debug token profilu klona."
        } else {
            val prov = signInProvider ?: "google.com"
            val verifiedLabel = if (emailVerified == true) "zweryfikowany" else "niezweryfikowany"
            "Odmowa Firestore (PERMISSION_DENIED) dla $who [$prov, $verifiedLabel] — sprawdź reguły Firestore lub wyłącz wymuszanie App Check dla Cloud Firestore w konsoli Firebase."
        }
    }

    private suspend fun probeAppCheckErrorMessage(): String? {
        if (!com.example.isAppCheckProviderInstalled()) {
            return null
        }
        return runCatching {
            val app = FirebaseApp.getInstance()
            val token = withTimeout(2_500L) {
                FirebaseAppCheck.getInstance(app).getAppCheckToken(false).await()
            }
            if (token.token.isBlank()) "pusty token App Check" else null
        }.fold(
            onSuccess = { it },
            onFailure = { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                err.localizedMessage?.take(90) ?: err::class.java.simpleName
            }
        )
    }

    private suspend fun awaitIdTokenResult(
        user: FirebaseUser,
        forceRefresh: Boolean,
        timeoutMs: Long
    ): Result<GetTokenResult?> = try {
        Result.success(withTimeout(timeoutMs) { user.getIdToken(forceRefresh).await() })
    } catch (timeout: TimeoutCancellationException) {
        Result.failure(timeout)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun currentUser(): FirebaseUser? =
        runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    fun currentGoogleUser(): FirebaseUser? =
        currentUser()?.takeIf { isVerifiedGoogleUser(it) }

    fun isDeviceSessionActive(): Boolean = currentGoogleUser() != null

    fun currentDeviceUid(): String? = currentGoogleUser()?.uid

    fun currentGoogleEmail(): String? = currentGoogleUser()?.email?.takeIf { it.isNotBlank() }

    fun clearInvalidatedFirebaseSession(reason: String? = null) {
        runCatching { FirebaseAuth.getInstance().signOut() }
            .onFailure { Log.w(TAG, "Nie udało się wyczyścić unieważnionej sesji FirebaseAuth: ${it.message}") }
        if (!reason.isNullOrBlank()) {
            Log.w(TAG, "Wyczyszczono nieaktywną sesję Google Firebase: $reason")
        }
    }

    /**
     * Refreshes and verifies the Firebase ID token when network is available, evaluates
     * trusted admin privileges, and invalidates broken/cloned cached sessions that cannot
     * authenticate Firestore requests while online.
     */
    suspend fun evaluateCurrentSession(
        firestore: FirebaseFirestore? = null,
        forceTokenRefresh: Boolean = true,
        isNetworkOnline: Boolean = true
    ): GoogleSessionEvaluation = withContext(Dispatchers.IO) {
        tokenCheckMutex.withLock {
            val user = currentGoogleUser() ?: return@withLock GoogleSessionEvaluation(isVerifiedGoogle = false)

            var refreshedToken: String? = null
            var refreshSignInProvider: String? = null
            var refreshEmailVerified: Boolean? = null
            var refreshAdminClaim = false
            var refreshError: Throwable? = null

            if (forceTokenRefresh) {
                val refreshAttempt = awaitIdTokenResult(
                    user = user,
                    forceRefresh = true,
                    timeoutMs = TOKEN_REFRESH_TIMEOUT_MS
                )
                refreshAttempt.onSuccess { tokenResult ->
                    refreshedToken = tokenResult?.token
                    refreshSignInProvider = extractSignInProvider(tokenResult)
                    refreshEmailVerified = tokenResult?.claims?.get("email_verified") as? Boolean
                    refreshAdminClaim = tokenResult?.claims?.get("admin") == true
                }.onFailure { err ->
                    refreshError = err
                    Log.w(TAG, "ID token refresh failed during session evaluation: ${err.message}")
                }
            }

            val cachedResult = if (!forceTokenRefresh || refreshError != null || refreshedToken.isNullOrBlank()) {
                awaitIdTokenResult(
                    user = user,
                    forceRefresh = false,
                    timeoutMs = CACHE_TOKEN_TIMEOUT_MS
                ).getOrNull()
            } else {
                null
            }

            val classification = classifyFirebaseIdTokenState(
                email = user.email,
                forceRefreshRequested = forceTokenRefresh,
                forceRefreshedToken = refreshedToken,
                forceRefreshSignInProvider = refreshSignInProvider,
                forceRefreshEmailVerified = refreshEmailVerified,
                forceRefreshAdminClaim = refreshAdminClaim,
                forceRefreshError = refreshError,
                cachedToken = cachedResult?.token,
                cachedSignInProvider = extractSignInProvider(cachedResult),
                cachedEmailVerified = cachedResult?.claims?.get("email_verified") as? Boolean,
                cachedExpirationMs = cachedResult?.expirationTimestamp?.takeIf { it > 0L }?.times(1000L),
                cachedAdminClaim = cachedResult?.claims?.get("admin") == true,
                userEmailVerifiedFallback = user.isEmailVerified,
                isNetworkOnline = isNetworkOnline
            )

            if (classification.state == TokenHealthState.INVALIDATED) {
                clearInvalidatedFirebaseSession(classification.diagnosticMessage)
                return@withLock GoogleSessionEvaluation(
                    isVerifiedGoogle = false,
                    email = user.email,
                    displayName = user.displayName,
                    tokenInvalidated = true,
                    authErrorDiagnostic = classification.diagnosticMessage
                )
            }

            val tokenRefreshed = forceTokenRefresh && classification.state == TokenHealthState.VALID && !refreshedToken.isNullOrBlank()

            GoogleSessionEvaluation(
                isVerifiedGoogle = true,
                uid = user.uid,
                email = user.email,
                displayName = user.displayName,
                isAdmin = true,
                tokenRefreshed = tokenRefreshed,
                hasTrustedAdminAuthority = true,
                tokenInvalidated = false
            )
        }
    }

    /**
     * Triggered when Firestore returns PERMISSION_DENIED. Attempts a forced ID token refresh;
     * if refresh fails or returns non-Google/unverified claims while online (common when Dual App
     * or a cloner copied Keystore-bound FirebaseAuth preferences), clears the zombie session
     * immediately so the UI transitions to AUTH_REQUIRED with re-login controls.
     */
    suspend fun verifyOrInvalidateSessionOnPermissionDenied(
        isNetworkOnline: Boolean = true
    ): PermissionDeniedRecoveryOutcome = withContext(Dispatchers.IO) {
        tokenCheckMutex.withLock {
            val user = currentUser()
            if (user == null) {
                return@withLock PermissionDeniedRecoveryOutcome(
                    refreshedValid = false,
                    sessionInvalidated = true,
                    diagnosticMessage = "Brak aktywnej sesji Google Firebase — zaloguj się ponownie."
                )
            }
            if (!isVerifiedGoogleUser(user)) {
                clearInvalidatedFirebaseSession("Niezweryfikowana lub anonimowa sesja")
                return@withLock PermissionDeniedRecoveryOutcome(
                    refreshedValid = false,
                    sessionInvalidated = true,
                    diagnosticMessage = "Nieobsługiwana sesja — zaloguj się zweryfikowanym kontem Google."
                )
            }

            var refreshedToken: String? = null
            var refreshSignInProvider: String? = null
            var refreshEmailVerified: Boolean? = null
            var refreshError: Throwable? = null
            awaitIdTokenResult(
                user = user,
                forceRefresh = true,
                timeoutMs = TOKEN_REFRESH_TIMEOUT_MS
            ).onSuccess { res ->
                refreshedToken = res?.token
                refreshSignInProvider = extractSignInProvider(res)
                refreshEmailVerified = res?.claims?.get("email_verified") as? Boolean
            }.onFailure { err ->
                refreshError = err
                Log.w(TAG, "Token refresh on PERMISSION_DENIED failed: ${err.message}")
            }

            val classification = classifyFirebaseIdTokenState(
                email = user.email,
                forceRefreshRequested = true,
                forceRefreshedToken = refreshedToken,
                forceRefreshSignInProvider = refreshSignInProvider,
                forceRefreshEmailVerified = refreshEmailVerified,
                forceRefreshAdminClaim = false,
                forceRefreshError = refreshError,
                cachedToken = null,
                cachedSignInProvider = null,
                cachedEmailVerified = null,
                cachedExpirationMs = null,
                cachedAdminClaim = false,
                userEmailVerifiedFallback = user.isEmailVerified,
                isNetworkOnline = isNetworkOnline,
                invokedFromPermissionDenied = true
            )

            val claimsSummary = "email=${user.email ?: "brak"}, provider=${refreshSignInProvider ?: "google.com"}, verified=${refreshEmailVerified ?: user.isEmailVerified}"
            when (classification.state) {
                TokenHealthState.VALID -> {
                    val appCheckErr = if (isNetworkOnline) probeAppCheckErrorMessage() else null
                    val serverDiag = buildPermissionDeniedDiagnostic(
                        email = user.email,
                        signInProvider = refreshSignInProvider,
                        emailVerified = refreshEmailVerified ?: user.isEmailVerified,
                        appCheckError = appCheckErr
                    )
                    PermissionDeniedRecoveryOutcome(
                        refreshedValid = true,
                        sessionInvalidated = false,
                        tokenClaimsSummary = claimsSummary,
                        serverRejectionReason = serverDiag
                    )
                }
                TokenHealthState.TRANSIENT_OFFLINE -> PermissionDeniedRecoveryOutcome(
                    refreshedValid = false,
                    sessionInvalidated = false,
                    diagnosticMessage = "Chwilowy brak łączności podczas odświeżania sesji Google.",
                    tokenClaimsSummary = claimsSummary
                )
                TokenHealthState.INVALIDATED -> {
                    clearInvalidatedFirebaseSession(classification.diagnosticMessage)
                    PermissionDeniedRecoveryOutcome(
                        refreshedValid = false,
                        sessionInvalidated = true,
                        diagnosticMessage = classification.diagnosticMessage,
                        tokenClaimsSummary = claimsSummary
                    )
                }
            }
        }
    }

    suspend fun refreshTokenIfSignedIn(
        forceRefresh: Boolean = true,
        isNetworkOnline: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val user = currentGoogleUser() ?: return@withContext false
        if (!forceRefresh) {
            return@withContext !awaitIdTokenResult(
                user = user,
                forceRefresh = false,
                timeoutMs = CACHE_TOKEN_TIMEOUT_MS
            ).getOrNull()?.token.isNullOrBlank()
        }
        val outcome = verifyOrInvalidateSessionOnPermissionDenied(isNetworkOnline = isNetworkOnline)
        outcome.refreshedValid
    }

    fun currentDiagnosticLabel(): String {
        val user = currentUser() ?: return "Wymagane logowanie Google"
        if (!isVerifiedGoogleUser(user)) {
            return if (user.isAnonymous) "Nieobsługiwana sesja anonimowa — wymagane konto Google"
            else "Niezweryfikowana sesja — wymagane logowanie Google"
        }
        return "Konto Google: ${user.email ?: user.displayName ?: user.uid}"
    }
}

