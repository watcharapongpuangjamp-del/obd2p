package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.export.ExportFormat
import com.example.core.export.PreparedExportArtifact
import com.example.ui.DiagnosticTab
import com.example.ui.DiagnosticViewModel
import com.example.ui.MainBottomNavigation
import com.example.ui.components.AdapterConnectionDialog
import com.example.ui.components.EvidenceDetailDialog
import com.example.ui.components.ExportPreviewDialog
import com.example.ui.tabs.AiMechanicTab
import com.example.ui.tabs.DashboardTab
import com.example.ui.tabs.DtcScanTab
import com.example.ui.tabs.EcuDiscoveryTab
import com.example.ui.tabs.EvidenceLogTab
import com.example.ui.tabs.HistoryExportTab
import com.example.ui.theme.ThaiCarTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      ThaiCarTheme {
        val viewModel: DiagnosticViewModel = viewModel()
        val uiState by viewModel.uiState.collectAsState()
        val context = LocalContext.current
        @Suppress("DEPRECATION")
        val clipboardManager = LocalClipboardManager.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }

        var artifactAwaitingUri by remember { mutableStateOf<PreparedExportArtifact?>(null) }

        fun writeArtifactToUri(uri: Uri?, artifact: PreparedExportArtifact?) {
          if (uri == null || artifact == null) {
            viewModel.onExportSavedResult(false, artifact?.fileName ?: "")
            return
          }
          scope.launch {
            val savedOk = withContext(Dispatchers.IO) {
              runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                  stream.write(artifact.content.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open output stream")
              }.isSuccess
            }
            viewModel.onExportSavedResult(savedOk, artifact.fileName)
          }
        }

        val createJsonLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
          writeArtifactToUri(uri, artifactAwaitingUri)
          artifactAwaitingUri = null
        }

        val createCsvLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
          writeArtifactToUri(uri, artifactAwaitingUri)
          artifactAwaitingUri = null
        }

        LaunchedEffect(uiState.pendingSaveArtifact) {
          val pending = uiState.pendingSaveArtifact ?: return@LaunchedEffect
          artifactAwaitingUri = pending
          viewModel.consumePendingSaveArtifact()
          when (pending.format) {
            ExportFormat.JSON -> createJsonLauncher.launch(pending.fileName)
            ExportFormat.CSV -> createCsvLauncher.launch(pending.fileName)
          }
        }

        LaunchedEffect(uiState.userNoticeMessage) {
          val msg = uiState.userNoticeMessage ?: return@LaunchedEffect
          snackbarHostState.showSnackbar(msg)
          viewModel.dismissNotice()
        }

        val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestMultiplePermissions()
        ) {
          viewModel.onBluetoothPermissionUpdated()
        }

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          bottomBar = {
            MainBottomNavigation(
              currentTab = uiState.currentTab,
              onTabSelected = { viewModel.selectTab(it) },
              faultCount = uiState.dtcScanResult.totalFaults
            )
          }
        ) { innerPadding ->
          when (uiState.currentTab) {
            DiagnosticTab.DASHBOARD -> {
              DashboardTab(
                uiState = uiState,
                onOpenAdapterManager = { viewModel.setAdapterSheetVisible(true) },
                onTogglePolling = { viewModel.toggleTelemetryPolling() },
                onSelectChartPid = { pidHex -> viewModel.selectChartPid(pidHex) },
                modifier = Modifier.padding(innerPadding)
              )
            }
            DiagnosticTab.DTC_SCAN -> {
              DtcScanTab(
                uiState = uiState,
                onScanClick = { viewModel.scanDtcs() },
                onClearClick = { viewModel.requestClearTroubleCodes() },
                onConfirmClear = { viewModel.executeClearTroubleCodes() },
                onDismissConfirmDialog = { viewModel.dismissClearConfirmDialog() },
                onDismissClearResult = { viewModel.dismissClearResult() },
                onLookupQueryChange = { query -> viewModel.updateDtcLookupQuery(query) },
                onLookupSubmit = { viewModel.lookupDtc() },
                onLookupSuggestionClick = { code -> viewModel.lookupDtc(code) },
                onClearLookup = { viewModel.clearDtcLookup() },
                onInspectDtcEvidence = { dtc ->
                  viewModel.inspectEvidenceByRef(
                    evidenceRef = dtc.evidenceRef,
                    fallbackCode = dtc.code,
                    fallbackEcuId = dtc.ecuId,
                    fallbackRawHex = dtc.rawHex
                  )
                },
                onEvidenceClick = { evidenceRef ->
                  viewModel.inspectEvidenceByRef(evidenceRef = evidenceRef)
                },
                modifier = Modifier.padding(innerPadding)
              )
            }
            DiagnosticTab.AI_MECHANIC -> {
              AiMechanicTab(
                uiState = uiState,
                onGenerateReportClick = { viewModel.generateAiReport() },
                modifier = Modifier.padding(innerPadding)
              )
            }
            DiagnosticTab.EVIDENCE_LOG -> {
              EvidenceLogTab(
                uiState = uiState,
                onEvidenceClick = { viewModel.showEvidenceDetail(it) },
                modifier = Modifier.padding(innerPadding)
              )
            }
            DiagnosticTab.ECU_DISCOVERY -> {
              EcuDiscoveryTab(
                uiState = uiState,
                onRescanEcus = { viewModel.rescanEcus() },
                modifier = Modifier.padding(innerPadding)
              )
            }
            DiagnosticTab.HISTORY_EXPORT -> {
              HistoryExportTab(
                uiState = uiState,
                onExportActiveSession = { format, saveDirectly ->
                  viewModel.exportActiveSession(format, saveDirectly)
                },
                onExportSavedSession = { session, format, saveDirectly ->
                  viewModel.exportSavedSession(session, format, saveDirectly)
                },
                onSelectSession = { sessionId ->
                  viewModel.selectHistorySession(sessionId)
                },
                onRequestDeleteSession = { sessionId ->
                  viewModel.requestDeleteSession(sessionId)
                },
                onConfirmDeleteSession = {
                  viewModel.confirmDeleteSession()
                },
                onDismissDeleteSession = {
                  viewModel.dismissDeleteSession()
                },
                modifier = Modifier.padding(innerPadding)
              )
            }
          }

          if (uiState.isAdapterSheetVisible) {
            AdapterConnectionDialog(
              uiState = uiState,
              onDismiss = { viewModel.setAdapterSheetVisible(false) },
              onRefreshAdapters = { viewModel.refreshAdapters() },
              onRequestBluetoothPermissions = {
                bluetoothPermissionLauncher.launch(viewModel.requiredBluetoothPermissions())
              },
              onRequestUsbPermission = { deviceId ->
                viewModel.requestUsbPermission(deviceId)
              },
              onConnectAdapter = { type, targetId ->
                viewModel.connectAdapter(type, targetId)
              },
              onReconnect = { viewModel.reconnectAdapter() },
              onDisconnect = { viewModel.disconnect() },
              onRequestStandardPid = { pidHex ->
                viewModel.requestStandardPid(pidHex)
              }
            )
          }

          val activeEvidence = uiState.selectedEvidence
          if (uiState.isEvidenceDialogVisible && activeEvidence != null) {
            EvidenceDetailDialog(
              evidence = activeEvidence,
              onDismiss = { viewModel.dismissEvidenceDialog() },
              onOpenEvidenceTab = { viewModel.selectTab(DiagnosticTab.EVIDENCE_LOG) }
            )
          }

          val previewArtifact = uiState.preparedExport
          if (uiState.isExportPreviewVisible && previewArtifact != null) {
            ExportPreviewDialog(
              artifact = previewArtifact,
              onSaveToDevice = { viewModel.savePreparedExport() },
              onCopyContent = {
                clipboardManager.setText(AnnotatedString(previewArtifact.content))
                viewModel.notifyExportCopied(previewArtifact.format.label)
              },
              onShareContent = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, previewArtifact.fileName)
                  putExtra(Intent.EXTRA_TEXT, previewArtifact.content)
                }
                context.startActivity(
                  Intent.createChooser(shareIntent, "Share ${previewArtifact.format.label}")
                )
              },
              onDismiss = { viewModel.dismissExportPreview() }
            )
          }
        }
      }
    }
  }
}
