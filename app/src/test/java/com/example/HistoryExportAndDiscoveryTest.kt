package com.example

import com.example.core.discovery.DynamicEcuDiscovery
import com.example.core.elm327.Elm327Driver
import com.example.core.export.ReportExporter
import com.example.core.model.DataProvenance
import com.example.core.model.DataQuality
import com.example.core.model.DtcCode
import com.example.core.model.DtcScanResult
import com.example.core.model.DtcSeverity
import com.example.core.model.DtcType
import com.example.core.model.EvidenceDirection
import com.example.core.model.EvidenceLog
import com.example.core.model.PidPollingTier
import com.example.core.model.ReadinessMonitorItem
import com.example.core.model.ReadinessMonitorSummary
import com.example.core.model.ScanStatus
import com.example.core.model.TelemetryChannelState
import com.example.core.model.TelemetryPoint
import com.example.core.model.ValidatedDiagnosticSnapshot
import com.example.core.model.VehicleProfile
import com.example.core.transport.ReplayVehicleTransport
import com.example.data.local.DiagnosticSessionEntity
import com.example.data.local.DtcRecordEntity
import com.example.data.local.EvidenceLogEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryExportAndDiscoveryTest {

    @Test
    fun dynamicEcuDiscovery_mergesSupportedPidsAndDecodesVinAndReadiness() = runBlocking {
        val toyotaProfile = VehicleProfile.THAI_PRESETS.first { it.id == "toyota_revo_28" }
        val transport = ReplayVehicleTransport(toyotaProfile)
        assertTrue(transport.connect())
        val driver = Elm327Driver(transport)
        assertTrue(driver.initializeAdapter())

        val discovery = DynamicEcuDiscovery()
        val summary = discovery.discoverFullSummary(driver)

        assertEquals(toyotaProfile.vin, summary.vin)
        assertEquals("33481000A", summary.calibrationId)
        assertTrue(summary.ecus.isNotEmpty())

        // Primary ECM merges 0100 + 0120 + 0140 supported PIDs cleanly
        val primaryPids = summary.ecus.first().supportedPids
        assertTrue(primaryPids.contains("0C")) // from 0100
        assertTrue(primaryPids.contains("2F")) // from 0120
        assertTrue(primaryPids.contains("42")) // from 0140

        // Readiness monitors reflect Diesel Compression Ignition & MIL ON with active DTCs
        assertEquals(DataQuality.VALID, summary.readiness.quality)
        assertTrue(summary.readiness.isCompressionIgnition)
        assertTrue(summary.readiness.milOn)
        assertEquals(toyotaProfile.defaultDtcScenario.size, summary.readiness.storedDtcCount)
        assertTrue(summary.readiness.monitors.any { it.isSupported })

        // Clearing DTCs flips PID 01 MIL OFF
        driver.clearTroubleCodes()
        val afterClear = discovery.discoverFullSummary(driver)
        assertFalse(afterClear.readiness.milOn)
        assertEquals(0, afterClear.readiness.storedDtcCount)
    }

    @Test
    fun reportExporter_exportsTimeSeriesCsvAndHistoricalTraceCsvWithProperEscaping() {
        val exporter = ReportExporter()
        val sample1 = TelemetryPoint(
            id = "PID_0C",
            name = "Engine RPM",
            thaiName = "รอบเครื่องยนต์, \"RPM\"",
            value = 1250.0,
            displayValue = "1250",
            unit = "RPM",
            quality = DataQuality.VALID,
            provenance = DataProvenance.REAL_HARDWARE,
            sourcePid = "0C",
            latencyMs = 22L,
            rawHexResponse = "7E8 04 41 0C 13 88",
            evidenceRefId = "EVD_001",
            timestamp = 1700000001000L
        )
        val sample2 = sample1.copy(
            value = 1400.0,
            displayValue = "1400",
            timestamp = 1700000002000L,
            evidenceRefId = "EVD_002"
        )
        val snapshot = ValidatedDiagnosticSnapshot(
            provenance = DataProvenance.REAL_HARDWARE,
            channels = mapOf(
                "0C" to TelemetryChannelState(
                    pidHex = "0C",
                    latest = sample2,
                    history = listOf(sample1, sample2),
                    tier = PidPollingTier.FAST
                )
            )
        )

        val csv = exporter.exportTelemetryToCsv(
            telemetry = mapOf("0C" to sample2),
            validatedSnapshot = snapshot
        )
        val lines = csv.trim().lines()
        assertEquals(3, lines.size) // header + 2 time-series rows
        assertTrue(lines[0].startsWith("TimestampIso,EpochMs,PID,Name,ThaiName"))
        assertTrue(csv.contains("\"\"RPM\"\"")) // RFC-4180 quote escaping
        assertTrue(csv.contains("EVD_001"))
        assertTrue(csv.contains("EVD_002"))

        val session = DiagnosticSessionEntity(
            sessionId = "SESSION_123",
            vehicleMake = "Toyota",
            vehicleModel = "Hilux Revo",
            vin = "MHFBA3BB8N0123456",
            protocol = "ISO 15765-4",
            adapterName = "ELM327 v1.5",
            provenance = "REAL_HARDWARE",
            startTime = 1700000000000L,
            totalFrames = 2,
            faultCount = 1,
            status = "COMPLETED"
        )
        val histCsv = exporter.exportHistoricalEvidenceToCsv(
            session = session,
            evidenceLogs = listOf(
                EvidenceLogEntity(
                    id = "EVD_A",
                    sessionId = "SESSION_123",
                    timestamp = 1700000001000L,
                    direction = "TX_RX",
                    commandTx = "010C",
                    responseRx = "7E8 04 41 0C 13 88\r\r>",
                    latencyMs = 20L,
                    quality = "VALID",
                    provenance = "REAL_HARDWARE",
                    ecuHeader = "7E8",
                    sha256Hash = "abc123"
                )
            )
        )
        assertTrue(histCsv.contains("SESSION_123"))
        assertTrue(histCsv.contains("abc123"))
        assertTrue(histCsv.contains("010C"))
    }

    @Test
    fun reportExporter_exportsJsonBundleForActiveAndHistoricalSessions() {
        val exporter = ReportExporter()
        val profile = VehicleProfile.THAI_PRESETS.first()
        val dtc = DtcCode(
            code = "P0401",
            type = DtcType.PENDING,
            system = "Powertrain",
            thaiTitle = "ระบบ EGR",
            thaiExplanation = "การไหลของระบบ EGR ต่ำกว่าเกณฑ์",
            englishDescription = "EGR Insufficient Flow",
            severity = DtcSeverity.MEDIUM,
            ecuId = "7E8",
            rawHex = "7E8 04 47 01 04 01",
            evidenceRef = "EVD_PEND_1"
        )
        val scanResult = DtcScanResult(
            status = ScanStatus.COMPLETED,
            pendingCodes = listOf(dtc)
        )
        val json = exporter.exportSessionToJson(
            profile = profile,
            telemetry = emptyMap(),
            dtcResult = scanResult,
            ecus = emptyList(),
            ruleFindings = emptyList(),
            aiReport = null,
            evidenceLogs = listOf(
                EvidenceLog(
                    id = "EVD_PEND_1",
                    sessionId = "SESSION_ACTIVE",
                    direction = EvidenceDirection.RX,
                    rawBytesHex = "7E8 04 47 01 04 01",
                    commandText = "07",
                    responseText = "7E8 04 47 01 04 01",
                    sha256Hash = "deadbeef"
                )
            ),
            readiness = ReadinessMonitorSummary(
                milOn = false,
                storedDtcCount = 0,
                monitors = listOf(ReadinessMonitorItem("Misfire", "จุดระเบิด", true, true)),
                quality = DataQuality.VALID
            ),
            sessionId = "SESSION_ACTIVE"
        )

        assertTrue(json.contains("\"schemaVersion\""))
        assertTrue(json.contains("SESSION_ACTIVE"))
        assertTrue(json.contains("P0401"))
        assertTrue(json.contains("deadbeef"))

        val histJson = exporter.exportHistoricalSessionToJson(
            session = DiagnosticSessionEntity(
                sessionId = "SESSION_OLD",
                vehicleMake = "Honda",
                vehicleModel = "Civic",
                vin = "VIN123",
                protocol = "CAN",
                adapterName = "USB FTDI",
                provenance = "REAL_HARDWARE",
                startTime = 1700000000000L
            ),
            dtcs = listOf(
                DtcRecordEntity(
                    id = "DTC_1",
                    sessionId = "SESSION_OLD",
                    code = "P0171",
                    type = "CONFIRMED",
                    system = "Fuel",
                    thaiTitle = "ส่วนผสมบาง",
                    englishDescription = "System Too Lean",
                    severity = "MEDIUM",
                    rawHex = "01 71",
                    evidenceRef = "EVD_1",
                    timestamp = 1700000005000L
                )
            ),
            evidenceLogs = emptyList()
        )
        assertTrue(histJson.contains("SESSION_OLD"))
        assertTrue(histJson.contains("P0171"))
    }
}
