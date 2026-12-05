package com.example.core.export

import com.example.core.model.AiDiagnosticReport
import com.example.core.model.DeterministicFinding
import com.example.core.model.DtcCode
import com.example.core.model.DtcScanResult
import com.example.core.model.EcuInfo
import com.example.core.model.EvidenceLog
import com.example.core.model.ReadinessMonitorSummary
import com.example.core.model.TelemetryPoint
import com.example.core.model.ValidatedDiagnosticSnapshot
import com.example.core.model.VehicleProfile
import com.example.data.local.DiagnosticSessionEntity
import com.example.data.local.DtcRecordEntity
import com.example.data.local.EvidenceLogEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    JSON("JSON Evidence Bundle", "json", "application/json"),
    CSV("CSV Telemetry", "csv", "text/csv")
}

data class PreparedExportArtifact(
    val sessionId: String,
    val format: ExportFormat,
    val fileName: String,
    val mimeType: String,
    val content: String,
    val recordCount: Int,
    val byteCount: Int = content.toByteArray(Charsets.UTF_8).size
)

interface IReportExporter {
    fun exportSessionToJson(
        profile: VehicleProfile,
        telemetry: Map<String, TelemetryPoint>,
        dtcResult: DtcScanResult,
        ecus: List<EcuInfo>,
        ruleFindings: List<DeterministicFinding>,
        aiReport: AiDiagnosticReport?,
        evidenceLogs: List<EvidenceLog>,
        readiness: ReadinessMonitorSummary? = null,
        validatedSnapshot: ValidatedDiagnosticSnapshot? = null,
        sessionId: String = "",
        sessionStatus: String = "ACTIVE"
    ): String

    fun exportHistoricalSessionToJson(
        session: DiagnosticSessionEntity,
        dtcs: List<DtcRecordEntity>,
        evidenceLogs: List<EvidenceLogEntity>
    ): String

    fun exportTelemetryToCsv(
        telemetry: Map<String, TelemetryPoint>,
        validatedSnapshot: ValidatedDiagnosticSnapshot? = null
    ): String

    fun exportHistoricalEvidenceToCsv(
        session: DiagnosticSessionEntity,
        evidenceLogs: List<EvidenceLogEntity>
    ): String

    fun exportDiagnosticCertificateText(
        profile: VehicleProfile,
        dtcResult: DtcScanResult,
        ruleFindings: List<DeterministicFinding>,
        aiReport: AiDiagnosticReport?,
        batteryVoltage: String
    ): String
}

class ReportExporter : IReportExporter {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US)

    override fun exportSessionToJson(
        profile: VehicleProfile,
        telemetry: Map<String, TelemetryPoint>,
        dtcResult: DtcScanResult,
        ecus: List<EcuInfo>,
        ruleFindings: List<DeterministicFinding>,
        aiReport: AiDiagnosticReport?,
        evidenceLogs: List<EvidenceLog>,
        readiness: ReadinessMonitorSummary?,
        validatedSnapshot: ValidatedDiagnosticSnapshot?,
        sessionId: String,
        sessionStatus: String
    ): String {
        val timeSeriesPoints = collectTimeSeriesPoints(telemetry, validatedSnapshot)

        val root = linkedMapOf<String, Any?>(
            "schemaVersion" to "2.0",
            "app" to "Thai Car OBD-II Pro V2.0",
            "exportedAt" to dateFormat.format(Date()),
            "sessionMetadata" to linkedMapOf(
                "sessionId" to sessionId.ifBlank { "ACTIVE_SESSION" },
                "status" to sessionStatus,
                "evidenceCount" to evidenceLogs.size,
                "telemetrySamplesCount" to timeSeriesPoints.size,
                "totalFaults" to dtcResult.totalFaults
            ),
            "vehicle" to linkedMapOf(
                "make" to profile.make,
                "model" to profile.model,
                "year" to profile.year,
                "engine" to profile.engine,
                "vin" to profile.vin,
                "protocol" to profile.protocol
            ),
            "discoveredEcus" to ecus.map { ecu ->
                linkedMapOf(
                    "ecuId" to ecu.ecuId,
                    "requestHeader" to ecu.requestHeader,
                    "responseHeader" to ecu.responseHeader,
                    "moduleName" to ecu.moduleName,
                    "thaiModuleName" to ecu.thaiModuleName,
                    "protocol" to ecu.protocol,
                    "confidence" to ecu.confidence,
                    "supportedPidsCount" to ecu.supportedPids.size,
                    "supportedPids" to ecu.supportedPids.sorted()
                )
            }
        )

        if (readiness != null) {
            root["readinessSummary"] = linkedMapOf(
                "milOn" to readiness.milOn,
                "storedDtcCount" to readiness.storedDtcCount,
                "ignitionType" to if (readiness.isCompressionIgnition) "COMPRESSION" else "SPARK",
                "quality" to readiness.quality.name,
                "monitors" to readiness.monitors.map { m ->
                    linkedMapOf(
                        "name" to m.name,
                        "thaiName" to m.thaiName,
                        "supported" to m.isSupported,
                        "ready" to m.isReady
                    )
                }
            )
        }

        root["telemetrySnapshot"] = telemetry.values.sortedBy { it.sourcePid }.map { it.toMap() }
        root["telemetryTimeSeries"] = timeSeriesPoints.map { it.toMap() }
        root["dtcScan"] = linkedMapOf(
            "status" to dtcResult.status.name,
            "totalFaults" to dtcResult.totalFaults,
            "confirmedCodes" to dtcListMaps(dtcResult.confirmedCodes),
            "pendingCodes" to dtcListMaps(dtcResult.pendingCodes),
            "permanentCodes" to dtcListMaps(dtcResult.permanentCodes)
        )
        root["deterministicFindings"] = ruleFindings.map { r ->
            linkedMapOf(
                "ruleId" to r.ruleId,
                "nameThai" to r.ruleNameThai,
                "nameEnglish" to r.ruleNameEnglish,
                "severity" to r.severity.name,
                "triggerValue" to r.triggerValue,
                "thresholdValue" to r.thresholdValue,
                "recommendedActionThai" to r.recommendedActionThai,
                "evidenceRefs" to r.evidenceRefs
            )
        }
        if (aiReport != null) {
            root["aiDiagnosticReport"] = linkedMapOf(
                "summaryThai" to aiReport.summaryThai,
                "summaryEnglish" to aiReport.summaryEnglish,
                "rootCauseThai" to aiReport.rootCauseAnalysisThai,
                "severity" to aiReport.severity.name,
                "confidence" to "${aiReport.confidencePercentage}%",
                "estimatedCostThb" to aiReport.estimatedRepairCostThb,
                "actionPlanThai" to aiReport.actionPlanThai
            )
        }
        root["evidenceChain"] = evidenceLogs.map { ev ->
            linkedMapOf(
                "id" to ev.id,
                "timestamp" to ev.timestamp,
                "timestampIso" to isoFormat.format(Date(ev.timestamp)),
                "direction" to ev.direction.name,
                "ecuHeader" to ev.ecuHeader,
                "commandTx" to ev.commandText,
                "responseRx" to ev.responseText,
                "latencyMs" to ev.latencyMs,
                "quality" to ev.quality.name,
                "provenance" to ev.provenance.name,
                "parsedMeaning" to ev.parsedMeaning,
                "sha256" to ev.sha256Hash
            )
        }

        return serializeJson(root)
    }

    override fun exportHistoricalSessionToJson(
        session: DiagnosticSessionEntity,
        dtcs: List<DtcRecordEntity>,
        evidenceLogs: List<EvidenceLogEntity>
    ): String {
        val root = linkedMapOf<String, Any?>(
            "schemaVersion" to "2.0",
            "app" to "Thai Car OBD-II Pro V2.0",
            "exportedAt" to dateFormat.format(Date()),
            "sessionMetadata" to linkedMapOf(
                "sessionId" to session.sessionId,
                "status" to session.status,
                "startTime" to session.startTime,
                "startTimeFormatted" to dateFormat.format(Date(session.startTime)),
                "endTime" to session.endTime,
                "adapterName" to session.adapterName,
                "provenance" to session.provenance,
                "totalFramesRecorded" to maxOf(session.totalFrames, evidenceLogs.size),
                "faultCount" to maxOf(session.faultCount, dtcs.size)
            ),
            "vehicle" to linkedMapOf(
                "make" to session.vehicleMake,
                "model" to session.vehicleModel,
                "vin" to session.vin,
                "protocol" to session.protocol
            ),
            "dtcRecords" to dtcs.map { dtc ->
                linkedMapOf(
                    "code" to dtc.code,
                    "type" to dtc.type,
                    "system" to dtc.system,
                    "thaiTitle" to dtc.thaiTitle,
                    "englishDescription" to dtc.englishDescription,
                    "severity" to dtc.severity,
                    "rawHex" to dtc.rawHex,
                    "evidenceRef" to dtc.evidenceRef,
                    "timestamp" to dtc.timestamp
                )
            },
            "evidenceChain" to evidenceLogs.map { ev ->
                linkedMapOf(
                    "id" to ev.id,
                    "timestamp" to ev.timestamp,
                    "timestampIso" to isoFormat.format(Date(ev.timestamp)),
                    "direction" to ev.direction,
                    "ecuHeader" to ev.ecuHeader,
                    "commandTx" to ev.commandTx,
                    "responseRx" to ev.responseRx,
                    "latencyMs" to ev.latencyMs,
                    "quality" to ev.quality,
                    "provenance" to ev.provenance,
                    "sha256" to ev.sha256Hash
                )
            }
        )
        return serializeJson(root)
    }

    override fun exportTelemetryToCsv(
        telemetry: Map<String, TelemetryPoint>,
        validatedSnapshot: ValidatedDiagnosticSnapshot?
    ): String {
        val rows = collectTimeSeriesPoints(telemetry, validatedSnapshot)
        val sb = StringBuilder()
        sb.append("TimestampIso,EpochMs,PID,Name,ThaiName,Value,Unit,Quality,Provenance,LatencyMs,RawHex,EvidenceRef\n")
        rows.forEach { p ->
            sb.append(csvEscape(isoFormat.format(Date(p.timestamp)))).append(',')
            sb.append(p.timestamp).append(',')
            sb.append(csvEscape(p.sourcePid)).append(',')
            sb.append(csvEscape(p.name)).append(',')
            sb.append(csvEscape(p.thaiName)).append(',')
            sb.append(csvEscape(p.displayValue)).append(',')
            sb.append(csvEscape(p.unit)).append(',')
            sb.append(csvEscape(p.quality.name)).append(',')
            sb.append(csvEscape(p.provenance.name)).append(',')
            sb.append(p.latencyMs).append(',')
            sb.append(csvEscape(p.rawHexResponse)).append(',')
            sb.append(csvEscape(p.evidenceRefId)).append('\n')
        }
        return sb.toString()
    }

    override fun exportHistoricalEvidenceToCsv(
        session: DiagnosticSessionEntity,
        evidenceLogs: List<EvidenceLogEntity>
    ): String {
        val sb = StringBuilder()
        sb.append("TimestampIso,EpochMs,SessionId,EvidenceId,Direction,ECU,CommandTX,ResponseRX,LatencyMs,Quality,Provenance,SHA256\n")
        evidenceLogs.forEach { ev ->
            sb.append(csvEscape(isoFormat.format(Date(ev.timestamp)))).append(',')
            sb.append(ev.timestamp).append(',')
            sb.append(csvEscape(session.sessionId)).append(',')
            sb.append(csvEscape(ev.id)).append(',')
            sb.append(csvEscape(ev.direction)).append(',')
            sb.append(csvEscape(ev.ecuHeader)).append(',')
            sb.append(csvEscape(ev.commandTx)).append(',')
            sb.append(csvEscape(ev.responseRx.replace("\r", " ").replace("\n", " ").trim())).append(',')
            sb.append(ev.latencyMs).append(',')
            sb.append(csvEscape(ev.quality)).append(',')
            sb.append(csvEscape(ev.provenance)).append(',')
            sb.append(csvEscape(ev.sha256Hash)).append('\n')
        }
        return sb.toString()
    }

    override fun exportDiagnosticCertificateText(
        profile: VehicleProfile,
        dtcResult: DtcScanResult,
        ruleFindings: List<DeterministicFinding>,
        aiReport: AiDiagnosticReport?,
        batteryVoltage: String
    ): String {
        val sb = StringBuilder()
        sb.append("========================================================\n")
        sb.append("      THAI CAR OBD-II PRO V2.0 - DIAGNOSTIC CERTIFICATE\n")
        sb.append("      ใบรายงานผลการตรวจสุขภาพรถยนต์ทางอิเล็กทรอนิกส์\n")
        sb.append("========================================================\n\n")

        sb.append("ข้อมูลรถยนต์ (Vehicle Information):\n")
        sb.append(" - ยี่ห้อ / รุ่น: ${profile.make} ${profile.model} (${profile.year})\n")
        sb.append(" - เครื่องยนต์: ${profile.engine}\n")
        sb.append(" - เลขตัวถัง (VIN): ${profile.vin}\n")
        sb.append(" - โปรโตคอลการสื่อสาร: ${profile.protocol}\n")
        sb.append(" - แรงดันไฟแบตเตอรี่: $batteryVoltage\n")
        sb.append(" - วันที่ตรวจเช็ค: ${dateFormat.format(Date())}\n\n")

        sb.append("--------------------------------------------------------\n")
        sb.append("สรุปผลการสแกนรหัสข้อผิดพลาด (DTC Diagnostic Scan):\n")
        sb.append(" - รหัสที่ยืนยัน (Confirmed): ${dtcResult.confirmedCodes.size} รายการ\n")
        sb.append(" - รหัสที่กำลังรอตรวจสอบ (Pending): ${dtcResult.pendingCodes.size} รายการ\n")
        sb.append(" - รหัสถาวร (Permanent): ${dtcResult.permanentCodes.size} รายการ\n\n")

        if (dtcResult.confirmedCodes.isNotEmpty()) {
            sb.append("รายการโค้ดปัญหาที่พบ:\n")
            dtcResult.confirmedCodes.forEachIndexed { i, dtc ->
                sb.append(" [${i + 1}] ${dtc.code} - ${dtc.thaiTitle}\n")
                sb.append("     ระบบ: ${dtc.system} | ระดับความรุนแรง: ${dtc.severity}\n")
                sb.append("     คำอธิบาย: ${dtc.thaiExplanation}\n")
                sb.append("     หลักฐาน RAW Hex: ${dtc.rawHex} (ECU: ${dtc.ecuId})\n\n")
            }
        } else {
            sb.append(" -> ไม่พบรหัสข้อผิดพลาดในระบบเครื่องยนต์และระบบส่งกำลัง (0 Faults Found)\n\n")
        }

        if (ruleFindings.isNotEmpty()) {
            sb.append("--------------------------------------------------------\n")
            sb.append("ผลการตรวจสอบกฎความปลอดภัยเชิงกำหนด (Deterministic Rules):\n")
            ruleFindings.forEach { r ->
                sb.append(" * [${r.severity}] ${r.ruleNameThai}\n")
                sb.append("   ${r.descriptionThai}\n")
                sb.append("   คำแนะนำ: ${r.recommendedActionThai}\n\n")
            }
        }

        if (aiReport != null) {
            sb.append("--------------------------------------------------------\n")
            sb.append("การวิเคราะห์อัจฉริยะ (AI Expert Analysis):\n")
            sb.append(" - สรุป: ${aiReport.summaryThai}\n")
            sb.append(" - สาเหตุรากฐาน: ${aiReport.rootCauseAnalysisThai}\n")
            sb.append(" - ระดับความมั่นใจ: ${aiReport.confidencePercentage}%\n")
            sb.append(" - ประมาณการค่าซ่อมแซม: ${aiReport.estimatedRepairCostThb}\n")
            sb.append(" - แผนการดำเนินการ:\n")
            aiReport.actionPlanThai.forEach { action ->
                sb.append("    ✓ $action\n")
            }
            if (aiReport.safetyWarningThai != null) {
                sb.append("\n ⚠️ คำเตือน: ${aiReport.safetyWarningThai}\n")
            }
        }

        sb.append("\n========================================================\n")
        sb.append("หลักฐานการสื่อสาร (Evidence Chain): ตรวจสอบย้อนกลับได้ 100%\n")
        sb.append("========================================================\n")
        return sb.toString()
    }

    private fun collectTimeSeriesPoints(
        telemetry: Map<String, TelemetryPoint>,
        validatedSnapshot: ValidatedDiagnosticSnapshot?
    ): List<TelemetryPoint> {
        val historyPoints = validatedSnapshot?.channels?.values
            ?.flatMap { channel ->
                if (channel.history.isNotEmpty()) channel.history else listOf(channel.latest)
            }
            .orEmpty()
        return if (historyPoints.isNotEmpty()) {
            historyPoints.sortedWith(compareBy<TelemetryPoint> { it.timestamp }.thenBy { it.sourcePid })
        } else {
            telemetry.values.sortedBy { it.sourcePid }
        }
    }

    private fun TelemetryPoint.toMap(): Map<String, Any?> {
        return linkedMapOf(
            "timestamp" to timestamp,
            "timestampIso" to isoFormat.format(Date(timestamp)),
            "pid" to sourcePid,
            "name" to name,
            "thaiName" to thaiName,
            "value" to value,
            "display" to "$displayValue $unit".trim(),
            "unit" to unit,
            "quality" to quality.name,
            "provenance" to provenance.name,
            "latencyMs" to latencyMs,
            "rawHex" to rawHexResponse,
            "evidenceRefId" to evidenceRefId
        )
    }

    private fun dtcListMaps(codes: List<DtcCode>): List<Map<String, Any?>> {
        return codes.map { dtc ->
            linkedMapOf(
                "code" to dtc.code,
                "type" to dtc.type.name,
                "system" to dtc.system,
                "thaiTitle" to dtc.thaiTitle,
                "englishDescription" to dtc.englishDescription,
                "severity" to dtc.severity.name,
                "ecuId" to dtc.ecuId,
                "rawHex" to dtc.rawHex,
                "evidenceRef" to dtc.evidenceRef
            )
        }
    }

    private fun serializeJson(value: Any?, indent: Int = 0): String {
        val sb = StringBuilder()
        appendJson(sb, value, indent)
        return sb.toString()
    }

    private fun appendJson(sb: StringBuilder, value: Any?, indent: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(value)
            is Number -> sb.append(value)
            is String -> appendJsonString(sb, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append("{\n")
                val entries = value.entries.toList()
                entries.forEachIndexed { idx, entry ->
                    appendIndent(sb, indent + 2)
                    appendJsonString(sb, entry.key.toString())
                    sb.append(": ")
                    appendJson(sb, entry.value, indent + 2)
                    if (idx < entries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, indent)
                sb.append('}')
            }
            is Iterable<*> -> {
                val list = value.toList()
                if (list.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append("[\n")
                list.forEachIndexed { idx, item ->
                    appendIndent(sb, indent + 2)
                    appendJson(sb, item, indent + 2)
                    if (idx < list.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, indent)
                sb.append(']')
            }
            else -> appendJsonString(sb, value.toString())
        }
    }

    private fun appendJsonString(sb: StringBuilder, str: String) {
        sb.append('"')
        for (ch in str) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private fun appendIndent(sb: StringBuilder, spaces: Int) {
        repeat(spaces) { sb.append(' ') }
    }

    private fun csvEscape(raw: String): String {
        val sanitized = raw.replace("\r", " ").replace("\n", " ")
        val escaped = sanitized.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
