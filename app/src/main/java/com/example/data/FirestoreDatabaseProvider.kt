package com.example.data

import android.content.Context
import android.util.Log
import com.aistudio.kapikluska.kf5f.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

object FirestoreDatabaseProvider {
    private const val TAG = "FirestoreDbProvider"
    private const val CACHE_SIZE_BYTES = 104857600L // 100 MB

    @Volatile
    private var instance: FirebaseFirestore? = null

    fun getFirebaseApp(context: Context): FirebaseApp {
        val appContext = context.applicationContext
        return FirebaseApp.getApps(appContext).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseApp.initializeApp(appContext)
            ?: throw IllegalStateException("FirebaseApp could not be initialized.")
    }

    fun getActiveProjectId(context: Context): String {
        val fromRes = runCatching { context.getString(R.string.project_id).trim() }.getOrDefault("")
        if (fromRes.isNotBlank()) return fromRes
        return runCatching { getFirebaseApp(context).options.projectId.orEmpty() }.getOrDefault("")
    }

    fun getActiveDatabaseName(context: Context): String {
        return context.getString(R.string.firestore_database_id).trim()
    }

    fun getDatabase(context: Context): FirebaseFirestore {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val app = getFirebaseApp(context)
            val dbName = getActiveDatabaseName(context)
            val db = if (dbName.isNotBlank() && dbName != "(default)") {
                FirebaseFirestore.getInstance(app, dbName)
            } else {
                FirebaseFirestore.getInstance(app)
            }
            applySettingsSafely(db)
            instance = db
            return db
        }
    }

    private fun applySettingsSafely(db: FirebaseFirestore) {
        try {
            val cacheSettings = PersistentCacheSettings.newBuilder()
                .setSizeBytes(CACHE_SIZE_BYTES)
                .build()
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(cacheSettings)
                .build()
            db.firestoreSettings = settings
        } catch (e: Throwable) {
            Log.w(TAG, "Could not apply Firestore settings (possibly already initialized): ${e.message}")
        }
    }
}
