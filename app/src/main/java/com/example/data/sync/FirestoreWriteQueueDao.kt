package com.example.data.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FirestoreWriteQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(op: FirestoreWriteOpEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(ops: List<FirestoreWriteOpEntity>)

    @Query("SELECT * FROM firestore_write_queue ORDER BY clientTimestamp ASC")
    fun observeAll(): Flow<List<FirestoreWriteOpEntity>>

    @Query("SELECT COUNT(*) FROM firestore_write_queue")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM firestore_write_queue WHERE collection = :collection")
    fun observeCountForCollection(collection: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM firestore_write_queue WHERE status = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    @Query("SELECT * FROM firestore_write_queue WHERE collection = :collection ORDER BY clientTimestamp ASC")
    suspend fun getForCollection(collection: String): List<FirestoreWriteOpEntity>

    @Query("SELECT * FROM firestore_write_queue WHERE collection = :collection AND nextRetryAt <= :nowMillis ORDER BY clientTimestamp ASC LIMIT :limit")
    suspend fun getReadyForCollection(
        collection: String,
        nowMillis: Long,
        limit: Int
    ): List<FirestoreWriteOpEntity>

    @Query("SELECT * FROM firestore_write_queue ORDER BY clientTimestamp ASC")
    suspend fun getAll(): List<FirestoreWriteOpEntity>

    @Query("DELETE FROM firestore_write_queue WHERE opKey = :opKey AND revisionId = :revisionId")
    suspend fun deleteIfRevisionMatches(opKey: String, revisionId: String)

    @Query("DELETE FROM firestore_write_queue WHERE collection = :collection")
    suspend fun deleteAllForCollection(collection: String)

    @Query("UPDATE firestore_write_queue SET retryCount = retryCount + 1, lastError = :lastError, nextRetryAt = :nextRetryAt, status = 'FAILED' WHERE opKey = :opKey AND revisionId = :revisionId")
    suspend fun markFailedIfRevisionMatches(
        opKey: String,
        revisionId: String,
        lastError: String,
        nextRetryAt: Long
    )

    @Query("UPDATE firestore_write_queue SET nextRetryAt = 0, status = 'PENDING' WHERE nextRetryAt > 0 OR status != 'PENDING'")
    suspend fun resetBackoffForReconnect()

    @Query("UPDATE firestore_write_queue SET nextRetryAt = 0, status = 'PENDING' WHERE collection = :collection AND (nextRetryAt > 0 OR status != 'PENDING')")
    suspend fun resetCollectionBackoffForReconnect(collection: String)

    @Transaction
    suspend fun deleteConfirmedRevisions(confirmed: List<Pair<String, String>>) {
        confirmed.forEach { (opKey, revisionId) ->
            deleteIfRevisionMatches(opKey, revisionId)
        }
    }

    @Transaction
    suspend fun enqueueClearCollection(clearOp: FirestoreWriteOpEntity) {
        deleteAllForCollection(clearOp.collection)
        upsert(clearOp)
    }

    @Transaction
    suspend fun markBatchFailed(failures: List<Pair<FirestoreWriteOpEntity, Long>>, error: String) {
        failures.forEach { (entity, nextRetryAt) ->
            markFailedIfRevisionMatches(entity.opKey, entity.revisionId, error, nextRetryAt)
        }
    }
}
