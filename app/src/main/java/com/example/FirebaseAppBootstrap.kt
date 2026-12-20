package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

object FirebaseAppBootstrap {
    private const val TAG = "FirebaseAppBootstrap"

    @Synchronized
    fun initialize(context: Context): Boolean {
        val appContext = context.applicationContext
        val app = FirebaseApp.getApps(appContext)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: try {
                FirebaseApp.initializeApp(appContext)
            } catch (error: Exception) {
                Log.e(TAG, "Firebase initialization failed", error)
                null
            }
            ?: return false

        return try {
            com.example.data.FirestoreDatabaseProvider.getDatabase(appContext)
            val projectId = com.example.data.FirestoreDatabaseProvider.getActiveProjectId(appContext)
            val databaseId = com.example.data.FirestoreDatabaseProvider.getActiveDatabaseName(appContext)
            Log.i(TAG, "Firebase app ${app.options.projectId} initialized; Firestore ready: $projectId/$databaseId")
            true
        } catch (error: Exception) {
            Log.e(TAG, "Firestore initialization/configuration failed; cloud sync is unavailable.", error)
            false
        }
    }
}
