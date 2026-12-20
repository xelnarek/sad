package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.aistudio.kapikluska.kf5f.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

@Volatile
private var appCheckProviderInstalled: Boolean = false

fun isAppCheckProviderInstalled(): Boolean = appCheckProviderInstalled

@androidx.annotation.VisibleForTesting
internal fun resetAppCheckStateForTest() {
    appCheckProviderInstalled = false
}

fun configureAppCheck(context: Context, intent: Intent? = null) {
    val app = FirebaseApp.getApps(context).firstOrNull() ?: runCatching {
        FirebaseApp.initializeApp(context)
    }.getOrNull()
    if (app == null) {
        appCheckProviderInstalled = false
        Log.w(TAG, "FirebaseApp not initialized; skipping App Check setup.")
        return
    }

    try {
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
        val prefsName = DEBUG_STORE_PREFIX + app.persistenceKey
        if (BuildConfig.DEBUG && debugToken.isNotBlank()) {
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                .edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
            FirebaseAppCheck.getInstance(app)
                .installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
            appCheckProviderInstalled = true
            Log.i(TAG, "App Check enabled from explicit launch debug token.")
            return
        }

        // Clear any stale auto-generated debug secret so normal devices and Dual App clones
        // never hammer firebaseappcheck.googleapis.com or trigger "Too many attempts."
        runCatching {
            val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            if (prefs.contains(DEBUG_SECRET_KEY)) {
                prefs.edit().remove(DEBUG_SECRET_KEY).commit()
            }
        }
        appCheckProviderInstalled = false
        Log.i(TAG, "Firebase App Check client enforcement is disabled.")
    } catch (e: Throwable) {
        appCheckProviderInstalled = false
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
