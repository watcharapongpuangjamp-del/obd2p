package com.example.core.model

data class EcuInfo(
    val ecuId: String,
    val requestHeader: String,
    val responseHeader: String,
    val moduleName: String,
    val thaiModuleName: String,
    val protocol: String,
    val confidence: Double,
    val supportedPids: Set<String> = emptySet(),
    val evidenceRefs: List<String> = emptyList(),
    val isResponding: Boolean = true
)

data class ReadinessMonitorItem(
    val name: String,
    val thaiName: String,
    val isSupported: Boolean,
    val isReady: Boolean
)

data class ReadinessMonitorSummary(
    val milOn: Boolean = false,
    val storedDtcCount: Int = 0,
    val isCompressionIgnition: Boolean = false,
    val monitors: List<ReadinessMonitorItem> = emptyList(),
    val rawHex: String = "",
    val quality: DataQuality = DataQuality.UNAVAILABLE
)

data class EcuDiscoverySummary(
    val ecus: List<EcuInfo> = emptyList(),
    val vin: String = "",
    val calibrationId: String = "",
    val readiness: ReadinessMonitorSummary = ReadinessMonitorSummary(),
    val timestamp: Long = System.currentTimeMillis()
)
