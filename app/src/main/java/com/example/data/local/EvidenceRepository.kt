package com.example.data.local

import com.example.core.model.DataProvenance
import com.example.core.model.DataQuality
import com.example.core.model.DtcCode
import com.example.core.model.EvidenceDirection
import com.example.core.model.EvidenceLog
import com.example.core.model.VehicleProfile
import com.example.core.transport.RawTxRxResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

class EvidenceRepository(private val dao: DiagnosticDao) {

    val allSessions: Flow<List<DiagnosticSessionEntity>> = dao.getAllSessions()
    val recentEvidence: Flow<List<EvidenceLog>> = dao.getLatestEvidence().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun createSession(profile: VehicleProfile, adapterName: String, provenance: DataProvenance): String {
        val now = System.currentTimeMillis()
        val sessionId = "SESSION_$now"
        val entity = DiagnosticSessionEntity(
            sessionId = sessionId,
            vehicleMake = profile.make,
            vehicleModel = profile.model,
            vin = profile.vin,
            protocol = profile.protocol,
            adapterName = adapterName,
            provenance = provenance.name,
            startTime = now,
            endTime = now,
            totalFrames = 0,
            faultCount = 0,
            status = "ACTIVE"
        )
        dao.insertSession(entity)
        return sessionId
    }

    suspend fun closeSession(sessionId: String) {
        if (sessionId.isBlank()) return
        dao.updateSessionStatus(sessionId, "COMPLETED", System.currentTimeMillis())
    }

    suspend fun recordTxRxEvidence(sessionId: String, result: RawTxRxResult, ecuHeader: String = "7E8") {
        val hash = calculateSha256("${result.commandTx}:${result.responseRx}:${result.timestamp}")
        val entity = EvidenceLogEntity(
            id = "EVD_${System.currentTimeMillis()}_${(1000..9999).random()}",
            sessionId = sessionId,
            timestamp = result.timestamp,
            direction = if (result.commandTx.isNotBlank()) "TX_RX" else "RX",
            commandTx = result.commandTx,
            responseRx = result.responseRx,
            latencyMs = result.latencyMs,
            quality = result.quality.name,
            provenance = result.provenance.name,
            ecuHeader = ecuHeader,
            sha256Hash = hash
        )
        dao.insertEvidence(entity)
        if (sessionId.isNotBlank()) {
            dao.incrementSessionFrames(sessionId, System.currentTimeMillis())
        }
    }

    suspend fun recordDtcList(sessionId: String, dtcList: List<DtcCode>) {
        if (sessionId.isBlank()) return
        // Replace current session DTC snapshot cleanly
        dao.clearDtcsForSession(sessionId)
        val entities = dtcList.map { dtc ->
            DtcRecordEntity(
                id = "DTC_REC_${System.currentTimeMillis()}_${dtc.type.name}_${dtc.code}",
                sessionId = sessionId,
                code = dtc.code,
                type = dtc.type.name,
                system = dtc.system,
                thaiTitle = dtc.thaiTitle,
                englishDescription = dtc.englishDescription,
                severity = dtc.severity.name,
                rawHex = dtc.rawHex,
                evidenceRef = dtc.evidenceRef,
                timestamp = System.currentTimeMillis()
            )
        }
        if (entities.isNotEmpty()) {
            dao.insertDtcBatch(entities)
        }
        dao.updateSessionFaultCount(sessionId, dtcList.size, System.currentTimeMillis())
    }

    suspend fun clearDtcsForSession(sessionId: String) {
        if (sessionId.isBlank()) return
        dao.clearDtcsForSession(sessionId)
        dao.updateSessionFaultCount(sessionId, 0, System.currentTimeMillis())
    }

    suspend fun recordClearDtcEvidence(
        sessionId: String,
        evidenceId: String,
        commandTx: String,
        responseRx: String,
        latencyMs: Long,
        provenance: DataProvenance,
        quality: DataQuality,
        ecuHeader: String = "7E8",
        timestamp: Long = System.currentTimeMillis()
    ): EvidenceLogEntity {
        val hash = calculateSha256("$commandTx:$responseRx:$timestamp")
        val entity = EvidenceLogEntity(
            id = evidenceId,
            sessionId = sessionId,
            timestamp = timestamp,
            direction = "TX_RX",
            commandTx = commandTx,
            responseRx = responseRx,
            latencyMs = latencyMs,
            quality = quality.name,
            provenance = provenance.name,
            ecuHeader = ecuHeader,
            sha256Hash = hash
        )
        dao.insertEvidence(entity)
        if (sessionId.isNotBlank()) {
            dao.incrementSessionFrames(sessionId, timestamp)
        }
        return entity
    }

    suspend fun getSessionById(sessionId: String): DiagnosticSessionEntity? = dao.getSessionById(sessionId)

    suspend fun getSessionEvidence(sessionId: String): List<EvidenceLogEntity> = dao.getEvidenceListForSession(sessionId)

    suspend fun getSessionDtcs(sessionId: String): List<DtcRecordEntity> = dao.getDtcsListForSession(sessionId)

    suspend fun deleteSession(sessionId: String) {
        dao.deleteSessionWithRecords(sessionId)
    }

    private fun calculateSha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(input.toByteArray())
        return digest.fold("") { str, it -> str + "%02x".format(it) }
    }

    private fun EvidenceLogEntity.toDomain(): EvidenceLog {
        return EvidenceLog(
            id = id,
            sessionId = sessionId,
            timestamp = timestamp,
            direction = if (commandTx.isNotBlank()) EvidenceDirection.TX else EvidenceDirection.RX,
            rawBytesHex = responseRx,
            commandText = commandTx,
            responseText = responseRx,
            ecuHeader = ecuHeader,
            latencyMs = latencyMs,
            quality = try { DataQuality.valueOf(quality) } catch (_: Exception) { DataQuality.VALID },
            provenance = try { DataProvenance.valueOf(provenance) } catch (_: Exception) { DataProvenance.REAL_HARDWARE },
            parsedMeaning = "Parsed ECU Response",
            sha256Hash = sha256Hash
        )
    }
}
