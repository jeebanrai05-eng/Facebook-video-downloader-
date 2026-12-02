package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE statusName != 'COMPLETED' ORDER BY createdAtMs DESC")
    fun observeActiveQueue(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE statusName = 'COMPLETED' ORDER BY COALESCE(completedAtMs, createdAtMs) DESC")
    fun observeCompleted(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadItemEntity?

    @Query("SELECT * FROM downloads WHERE statusName IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    suspend fun getPendingItems(): List<DownloadItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadItemEntity)

    @Query(
        """
        UPDATE downloads
        SET downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            speedBytesPerSec = :speedBytesPerSec,
            etaSeconds = :etaSeconds,
            statusName = :statusName
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        etaSeconds: Long,
        statusName: String
    )

    @Query(
        """
        UPDATE downloads
        SET statusName = :statusName,
            errorMessage = :errorMessage,
            speedBytesPerSec = 0,
            etaSeconds = -1
        WHERE id = :id
        """
    )
    suspend fun updateStatus(id: String, statusName: String, errorMessage: String?)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}
