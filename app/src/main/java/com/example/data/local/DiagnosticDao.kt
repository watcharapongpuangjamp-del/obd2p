package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticDao {

    // Sessions
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: DiagnosticSessionEntity)

    @Query("SELECT * FROM diagnostic_sessions ORDER BY startTime DESC")
    fun getAllSessions(): Flow<List<DiagnosticSessionEntity>>

    @Query("SELECT * FROM diagnostic_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): DiagnosticSessionEntity?

    @Query("UPDATE diagnostic_sessions SET totalFrames = :totalFrames, faultCount = :faultCount, endTime = :endTime, status = :status WHERE sessionId = :sessionId")
    suspend fun updateSessionStats(
        sessionId: String,
        totalFrames: Int,
        faultCount: Int,
        endTime: Long,
        status: String
    )

    @Query("UPDATE diagnostic_sessions SET totalFrames = totalFrames + 1, endTime = :endTime WHERE sessionId = :sessionId")
    suspend fun incrementSessionFrames(sessionId: String, endTime: Long)

    @Query("UPDATE diagnostic_sessions SET faultCount = :faultCount, endTime = :endTime WHERE sessionId = :sessionId")
    suspend fun updateSessionFaultCount(sessionId: String, faultCount: Int, endTime: Long)

    @Query("UPDATE diagnostic_sessions SET status = :status, endTime = :endTime WHERE sessionId = :sessionId")
    suspend fun updateSessionStatus(sessionId: String, status: String, endTime: Long)

    @Query("DELETE FROM diagnostic_sessions WHERE sessionId = :sessionId")
    suspend fun deleteSession(sessionId: String)

    // Evidence Logs
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvidence(evidence: EvidenceLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvidenceBatch(evidenceList: List<EvidenceLogEntity>)

    @Query("SELECT * FROM evidence_logs WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getEvidenceForSession(sessionId: String): Flow<List<EvidenceLogEntity>>

    @Query("SELECT * FROM evidence_logs WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getEvidenceListForSession(sessionId: String): List<EvidenceLogEntity>

    @Query("SELECT * FROM evidence_logs ORDER BY timestamp DESC LIMIT 200")
    fun getLatestEvidence(): Flow<List<EvidenceLogEntity>>

    @Query("SELECT COUNT(*) FROM evidence_logs WHERE sessionId = :sessionId")
    suspend fun getEvidenceCount(sessionId: String): Int

    @Query("DELETE FROM evidence_logs WHERE sessionId = :sessionId")
    suspend fun deleteEvidenceForSession(sessionId: String)

    // DTC Records
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDtc(dtc: DtcRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDtcBatch(dtcList: List<DtcRecordEntity>)

    @Query("SELECT * FROM dtc_records WHERE sessionId = :sessionId")
    fun getDtcsForSession(sessionId: String): Flow<List<DtcRecordEntity>>

    @Query("SELECT * FROM dtc_records WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun getDtcsListForSession(sessionId: String): List<DtcRecordEntity>

    @Query("DELETE FROM dtc_records WHERE sessionId = :sessionId")
    suspend fun clearDtcsForSession(sessionId: String)

    @Transaction
    suspend fun deleteSessionWithRecords(sessionId: String) {
        deleteEvidenceForSession(sessionId)
        clearDtcsForSession(sessionId)
        deleteSession(sessionId)
    }
}
