package com.example.data.sync

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FirestoreWriteOpEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SyncQueueDatabase : RoomDatabase() {
    abstract fun firestoreWriteQueueDao(): FirestoreWriteQueueDao

    companion object {
        @Volatile
        private var INSTANCE: SyncQueueDatabase? = null

        fun getInstance(context: Context): SyncQueueDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyncQueueDatabase::class.java,
                    "firestore_sync_queue.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
