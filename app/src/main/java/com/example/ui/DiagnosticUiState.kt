package com.example.ui

import com.example.core.elm327.AdapterDeviceInfo
import com.example.core.elm327.AdapterType
import com.example.core.elm327.StandardPidResult
import com.example.core.export.PreparedExportArtifact
import com.example.core.model.AiDiagnosticReport
import com.example.core.model.DeterministicFinding
import com.example.core.model.DtcClearResult
import com.example.core.model.DtcLookupResult
import com.example.core.model.DtcScanResult
import com.example.core.model.EcuInfo
import com.example.core.model.EvidenceLog
import com.example.core.model.ReadinessMonitorSummary
import com.example.core.model.TelemetryPoint
import com.example.core.model.ValidatedDiagnosticSnapshot
import com.example.core.model.VehicleProfile
import com.example.core.protocol.DtcKnowledgeBase
import com.example.core.protocol.DtcKnowledgeEntry
import com.example.core.transport.TransportState
import com.example.data.local.DiagnosticSessionEntity

enum class DiagnosticTab {
    DASHBOARD,
    DTC_SCAN,
    AI_MECHANIC,
    EVIDENCE_LOG,
    ECU_DISCOVERY,
    HISTORY_EXPORT
}

data class DiagnosticUiState(
    val currentTab: DiagnosticTab = DiagnosticTab.DASHBOARD,
    val selectedProfile: VehicleProfile = VehicleProfile.THAI_PRESETS[0],
    val adapterType: AdapterType = AdapterType.REPLAY_SIMULATOR,
    val transportState: TransportState = TransportState.Disconnected,
    val availableAdapters: List<AdapterDeviceInfo> = emptyList(),
    val activeDevice: AdapterDeviceInfo? = null,
    val supportedPids: Set<String> = emptySet(),
    val hasBluetoothPermission: Boolean = false,
    val isAdapterSheetVisible: Boolean = false,
    val isHardwareMode: Boolean = false,
    val adapterVersion: String = "ELM327 v1.5",
    val activeProtocol: String = "ISO 15765-4 (CAN 11/500)",
    val batteryVoltage: String = "14.2V",
    val isPolling: Boolean = false,
    val averageLatencyMs: Long = 32L,
    val telemetryMap: Map<String, TelemetryPoint> = emptyMap(),
    val validatedSnapshot: ValidatedDiagnosticSnapshot = ValidatedDiagnosticSnapshot(),
    val selectedChartPid: String = "0C",
    val lastStandardPidResult: StandardPidResult? = null,
    val dtcScanResult: DtcScanResult = DtcScanResult(),
    val isDtcScanning: Boolean = false,
    val isDtcClearing: Boolean = false,
    val lastClearResult: DtcClearResult? = null,
    val isClearConfirmDialogVisible: Boolean = false,
    val dtcLookupQuery: String = "",
    val dtcLookupResult: DtcLookupResult? = null,
    val dtcLookupError: String? = null,
    val dtcSuggestions: List<DtcKnowledgeEntry> = DtcKnowledgeBase.searchSuggestions("", 6),
    val ruleFindings: List<DeterministicFinding> = emptyList(),
    val aiReport: AiDiagnosticReport? = null,
    val isAiGenerating: Boolean = false,
    val evidenceLogs: List<EvidenceLog> = emptyList(),
    val selectedEvidence: EvidenceLog? = null,
    val isEvidenceDialogVisible: Boolean = false,
    val discoveredEcus: List<EcuInfo> = emptyList(),
    val isEcuScanning: Boolean = false,
    val vehicleVin: String = "",
    val calibrationId: String = "",
    val readinessSummary: ReadinessMonitorSummary = ReadinessMonitorSummary(),
    val savedSessions: List<DiagnosticSessionEntity> = emptyList(),
    val selectedHistorySessionId: String? = null,
    val sessionDeleteConfirmId: String? = null,
    val preparedExport: PreparedExportArtifact? = null,
    val pendingSaveArtifact: PreparedExportArtifact? = null,
    val isExportPreviewVisible: Boolean = false,
    val isExportGenerating: Boolean = false,
    val userTerminalInput: String = "",
    val activeSessionId: String = "",
    val userNoticeMessage: String? = null
)
