package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analysis_records ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_records ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_records WHERE moduleType = :moduleType ORDER BY timestamp DESC")
    fun observeByModule(moduleType: String): Flow<List<AnalysisEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AnalysisEntity): Long

    @Query("DELETE FROM analysis_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM analysis_records")
    suspend fun deleteAll()
}
