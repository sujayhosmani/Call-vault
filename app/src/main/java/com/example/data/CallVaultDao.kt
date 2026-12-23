package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CallRecordingDao {
    @Query("SELECT * FROM call_recordings ORDER BY timestamp DESC")
    fun observeAllRecordings(): Flow<List<CallRecordingEntity>>

    @Query("SELECT * FROM call_recordings WHERE id = :id LIMIT 1")
    suspend fun getRecordingById(id: Long): CallRecordingEntity?

    @Query("SELECT * FROM call_recordings WHERE timestamp < :cutoffMs")
    suspend fun getRecordingsOlderThan(cutoffMs: Long): List<CallRecordingEntity>

    @Query("SELECT * FROM call_recordings")
    suspend fun getAllRecordingsOnce(): List<CallRecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: CallRecordingEntity): Long

    @Update
    suspend fun updateRecording(recording: CallRecordingEntity)

    @Query("UPDATE call_recordings SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("UPDATE call_recordings SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String)

    @Query("UPDATE call_recordings SET title = :title, phoneNumber = :phoneNumber, category = :category WHERE id = :id")
    suspend fun updateMetadata(id: Long, title: String, phoneNumber: String, category: String)

    @Query("UPDATE call_recordings SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String)

    @Query("DELETE FROM call_recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_recordings")
    suspend fun deleteAll()
}

@Dao
interface ExclusionRuleDao {
    @Query("SELECT * FROM exclusion_rules ORDER BY createdAt DESC")
    fun observeAllRules(): Flow<List<ExclusionRuleEntity>>

    @Query("SELECT * FROM exclusion_rules")
    suspend fun getAllRulesOnce(): List<ExclusionRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: ExclusionRuleEntity): Long

    @Query("DELETE FROM exclusion_rules WHERE id = :id")
    suspend fun deleteRuleById(id: Long)
}
