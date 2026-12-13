package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DigestDao {
    @Query("SELECT * FROM digests ORDER BY createdAtMillis DESC")
    fun observeAllDigests(): Flow<List<DigestEntity>>

    @Query("SELECT * FROM digests WHERE id = :id LIMIT 1")
    fun observeDigestById(id: Long): Flow<DigestEntity?>

    @Query("SELECT * FROM digests WHERE id = :id LIMIT 1")
    suspend fun getDigestById(id: Long): DigestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDigest(digest: DigestEntity): Long

    @Update
    suspend fun updateDigest(digest: DigestEntity)

    @Query("DELETE FROM digests WHERE id = :id")
    suspend fun deleteDigestById(id: Long)
}
