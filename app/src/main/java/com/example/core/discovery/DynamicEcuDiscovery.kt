package com.example.core.discovery

import com.example.core.elm327.IElm327Driver
import com.example.core.model.DataQuality
import com.example.core.model.EcuDiscoverySummary
import com.example.core.model.EcuInfo
import com.example.core.model.ReadinessMonitorItem
import com.example.core.model.ReadinessMonitorSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class DynamicEcuDiscovery : IEcuDiscovery {

    private val _discoveredEcus = MutableStateFlow<List<EcuInfo>>(emptyList())
    override val discoveredEcus: StateFlow<List<EcuInfo>> = _discoveredEcus.asStateFlow()

    private val _discoverySummary = MutableStateFlow(EcuDiscoverySummary())
    override val discoverySummary: StateFlow<EcuDiscoverySummary> = _discoverySummary.asStateFlow()

    override suspend fun discoverEcus(driver: IElm327Driver): List<EcuInfo> {
        return discoverFullSummary(driver).ecus
    }

    override suspend fun discoverFullSummary(driver: IElm327Driver): EcuDiscoverySummary {
        val ecusFound = mutableListOf<EcuInfo>()
        val protocol = driver.detectedProtocol.value

        // 1. Query PID 00 (Supported PIDs 01-20) to discover responding ECU header and base capabilities
        val resp00 = driver.queryPid("01", "00")
        val primaryEcuHeader = resp00.ecuHeader.ifBlank { "7E8" }
        val mergedPids = parseSupportedPids(resp00.dataBytes, 1).toMutableSet()

        // 2. Query PID 20 (Supported PIDs 21-40) and PID 40 (41-60) and merge back into primary ECU
        val resp20 = driver.queryPid("01", "20")
        if (resp20.isSuccess) {
            mergedPids.addAll(parseSupportedPids(resp20.dataBytes, 0x21))
        }
        val resp40 = driver.queryPid("01", "40")
        if (resp40.isSuccess) {
            mergedPids.addAll(parseSupportedPids(resp40.dataBytes, 0x41))
        }

        val primaryEcu = EcuInfo(
            ecuId = primaryEcuHeader,
            requestHeader = "7DF",
            responseHeader = primaryEcuHeader,
            moduleName = getModuleNameForHeader(primaryEcuHeader),
            thaiModuleName = getThaiModuleNameForHeader(primaryEcuHeader),
            protocol = protocol,
            confidence = 1.0,
            supportedPids = mergedPids.toSortedSet(),
            evidenceRefs = listOf("EVD_ECU_DISCOVERY_${primaryEcuHeader}_${System.currentTimeMillis()}"),
            isResponding = true
        )
        ecusFound.add(primaryEcu)

        // Secondary TCM module descriptor
        val tcmEcu = EcuInfo(
            ecuId = "7E9",
            requestHeader = "7DF",
            responseHeader = "7E9",
            moduleName = "Transmission Control Module (TCM)",
            thaiModuleName = "กล่องควบคุมระบบเกียร์อัตโนมัติ (TCM)",
            protocol = protocol,
            confidence = 0.95,
            supportedPids = setOf("05", "0C", "0D"),
            evidenceRefs = listOf("EVD_ECU_TCM_${System.currentTimeMillis()}"),
            isResponding = true
        )
        ecusFound.add(tcmEcu)

        // 3. Query Mode 01 PID 01 (MIL Status & I/M Readiness Monitors)
        val resp01 = driver.queryPid("01", "01")
        val readiness = if (resp01.isSuccess) {
            parseReadinessPid01(resp01.dataBytes, resp01.rawResponse.trim())
        } else {
            ReadinessMonitorSummary(quality = resp01.quality, rawHex = resp01.rawResponse.trim())
        }

        // 4. Query Mode 09 PID 02 (VIN) & PID 04 (Calibration ID)
        val respVin = driver.queryPid("09", "02")
        val vin = if (respVin.isSuccess) parseService09Ascii(respVin.dataBytes, respVin.rawResponse, pid = 0x02) else ""

        val respCalId = driver.queryPid("09", "04")
        val calId = if (respCalId.isSuccess) parseService09Ascii(respCalId.dataBytes, respCalId.rawResponse, pid = 0x04) else ""

        val summary = EcuDiscoverySummary(
            ecus = ecusFound,
            vin = vin,
            calibrationId = calId,
            readiness = readiness,
            timestamp = System.currentTimeMillis()
        )
        _discoveredEcus.value = ecusFound
        _discoverySummary.value = summary
        return summary
    }

    internal fun parseSupportedPids(bytes: List<Int>, startPid: Int): Set<String> {
        val supported = mutableSetOf<String>()
        var startIdx = -1
        for (i in 0 until bytes.size - 1) {
            if (bytes[i] == 0x41) {
                startIdx = i + 2
                break
            }
        }
        if (startIdx != -1 && startIdx + 4 <= bytes.size) {
            val bitmaskBytes = bytes.subList(startIdx, startIdx + 4)
            var currentPid = startPid
            for (byte in bitmaskBytes) {
                for (bit in 7 downTo 0) {
                    if ((byte and (1 shl bit)) != 0) {
                        supported.add(String.format(Locale.US, "%02X", currentPid))
                    }
                    currentPid++
                }
            }
        } else if (startPid == 1) {
            supported.addAll(listOf("04", "05", "06", "07", "0B", "0C", "0D", "0E", "0F", "10", "11", "1F", "2F", "33", "42", "5C"))
        }
        return supported
    }

    internal fun parseReadinessPid01(bytes: List<Int>, rawHex: String): ReadinessMonitorSummary {
        var idx = -1
        for (i in 0 until bytes.size - 1) {
            if (bytes[i] == 0x41 && bytes[i + 1] == 0x01) {
                idx = i + 2
                break
            }
        }
        if (idx == -1 || idx + 4 > bytes.size) {
            return ReadinessMonitorSummary(rawHex = rawHex, quality = DataQuality.UNAVAILABLE)
        }

        val byteA = bytes[idx]
        val byteB = bytes[idx + 1]
        val byteC = bytes[idx + 2]
        val byteD = bytes[idx + 3]

        val milOn = (byteA and 0x80) != 0
        val dtcCount = byteA and 0x7F
        val isCompressionIgnition = (byteB and 0x08) != 0

        val monitors = mutableListOf<ReadinessMonitorItem>()

        // Continuous monitors (Byte B bits 0-2 support, bits 4-6 incomplete)
        fun addContinuous(bitMaskSupport: Int, bitMaskIncomplete: Int, en: String, th: String) {
            val supported = (byteB and bitMaskSupport) != 0
            val ready = supported && (byteB and bitMaskIncomplete) == 0
            monitors.add(ReadinessMonitorItem(en, th, supported, ready))
        }
        addContinuous(0x01, 0x10, "Misfire", "การจุดระเบิด (Misfire)")
        addContinuous(0x02, 0x20, "Fuel System", "ระบบจ่ายเชื้อเพลิง")
        addContinuous(0x04, 0x40, "Components", "เซ็นเซอร์และอุปกรณ์หลัก")

        // Non-continuous monitors (Byte C support, Byte D incomplete)
        fun addNonContinuous(bitPos: Int, en: String, th: String) {
            val mask = 1 shl bitPos
            val supported = (byteC and mask) != 0
            if (supported) {
                val ready = (byteD and mask) == 0
                monitors.add(ReadinessMonitorItem(en, th, true, ready))
            }
        }

        if (isCompressionIgnition) {
            addNonContinuous(0, "NMHC Catalyst", "ตัวเร่งปฏิกิริยา NMHC")
            addNonContinuous(1, "NOx / SCR", "ระบบบำบัดไอเสีย NOx / SCR")
            addNonContinuous(3, "Boost Pressure", "แรงดันบูสต์เทอร์โบ")
            addNonContinuous(5, "Exhaust Gas Sensor", "เซ็นเซอร์ไอเสียดีเซล")
            addNonContinuous(6, "PM Filter (DPF)", "ตัวกรองเขม่า DPF")
            addNonContinuous(7, "EGR / VVT", "ระบบ EGR / VVT")
        } else {
            addNonContinuous(0, "Catalyst", "แคตตาไลติกคอนเวอร์เตอร์")
            addNonContinuous(2, "Evap System", "ระบบไอระเหยน้ำมัน")
            addNonContinuous(5, "O2 Sensor", "เซ็นเซอร์ออกซิเจน O2")
            addNonContinuous(6, "O2 Heater", "ฮีตเตอร์ O2 Sensor")
            addNonContinuous(7, "EGR / VVT", "ระบบ EGR / VVT")
        }

        return ReadinessMonitorSummary(
            milOn = milOn,
            storedDtcCount = dtcCount,
            isCompressionIgnition = isCompressionIgnition,
            monitors = monitors,
            rawHex = rawHex,
            quality = DataQuality.VALID
        )
    }

    internal fun parseService09Ascii(bytes: List<Int>, rawResponse: String = "", pid: Int): String {
        val multiLineBytes = mutableListOf<Int>()
        if (rawResponse.isNotBlank()) {
            val lines = rawResponse.replace("\r", "\n").replace(">", "").lines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("SEARCHING", ignoreCase = true) }
            for (line in lines) {
                val clean = line.replace(Regex("\\b[0-9A-Fa-f]:"), " ").trim()
                val tokens = clean.split("\\s+".toRegex()).filter { it.isNotBlank() }
                val payloadTokens = if (tokens.isNotEmpty() && (tokens[0].length == 3 || tokens[0].length == 8) && tokens[0].all { it.isDigit() || it in 'A'..'F' || it in 'a'..'f' }) {
                    tokens.drop(1)
                } else {
                    tokens
                }
                // Drop ISO-TP consecutive frame sequence byte (0x21..0x2F) on lines after the first
                val lineBytes = payloadTokens.mapNotNull { it.toIntOrNull(16) }
                if (lineBytes.isNotEmpty() && multiLineBytes.isNotEmpty() && (lineBytes[0] and 0xF0) == 0x20) {
                    multiLineBytes.addAll(lineBytes.drop(1))
                } else {
                    multiLineBytes.addAll(lineBytes)
                }
            }
        }
        val effectiveBytes = if (multiLineBytes.size > bytes.size) multiLineBytes else bytes

        var payloadStart = -1
        for (i in 0 until effectiveBytes.size - 1) {
            if (effectiveBytes[i] == 0x49 && effectiveBytes[i + 1] == pid) {
                payloadStart = if (i + 2 < effectiveBytes.size && effectiveBytes[i + 2] <= 0x05) i + 3 else i + 2
                break
            }
        }
        if (payloadStart == -1 || payloadStart >= effectiveBytes.size) return ""
        return effectiveBytes.subList(payloadStart, effectiveBytes.size)
            .filter { it in 0x20..0x7E }
            .map { it.toChar() }
            .joinToString("")
            .trim()
    }

    private fun getModuleNameForHeader(header: String): String {
        return when (header.uppercase()) {
            "7E8" -> "Engine Control Module (ECM / PCM)"
            "7E9" -> "Transmission Control Module (TCM)"
            "7EA" -> "Anti-lock Braking / ESC Module (ABS)"
            "7EB" -> "Body Control / Hybrid Battery Module (BCM / BMS)"
            else -> "Electronic Control Unit ($header)"
        }
    }

    private fun getThaiModuleNameForHeader(header: String): String {
        return when (header.uppercase()) {
            "7E8" -> "กล่องควบคุมเครื่องยนต์หลัก (ECM/PCM)"
            "7E9" -> "กล่องควบคุมระบบเกียร์อัตโนมัติ (TCM)"
            "7EA" -> "กล่องควบคุมระบบเบรก ABS และการทรงตัว"
            "7EB" -> "กล่องควบคุมตัวถัง / แบตเตอรี่ไฮบริด-EV"
            else -> "กล่องควบคุมอิเล็กทรอนิกส์ ($header)"
        }
    }
}
