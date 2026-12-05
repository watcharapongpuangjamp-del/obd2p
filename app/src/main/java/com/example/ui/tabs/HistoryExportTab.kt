package com.example.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.export.ExportFormat
import com.example.core.model.DataProvenance
import com.example.data.local.DiagnosticSessionEntity
import com.example.ui.DiagnosticUiState
import com.example.ui.components.ProvenanceBadge
import com.example.ui.theme.CarbonDark
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceBorderDark
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextMutedDark
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextSecondaryDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryExportTab(
    uiState: DiagnosticUiState,
    onExportActiveSession: (ExportFormat, Boolean) -> Unit,
    onExportSavedSession: (DiagnosticSessionEntity, ExportFormat, Boolean) -> Unit,
    onSelectSession: (String) -> Unit,
    onRequestDeleteSession: (String) -> Unit,
    onConfirmDeleteSession: () -> Unit,
    onDismissDeleteSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.history_export_title),
                        color = TextPrimaryDark,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${uiState.savedSessions.size} Saved Sessions | JSON + CSV Ready",
                        color = TextMutedDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (uiState.isExportGenerating) {
                    CircularProgressIndicator(
                        color = CyberCyan,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            ActiveSessionExportCard(
                uiState = uiState,
                onSaveJson = { onExportActiveSession(ExportFormat.JSON, true) },
                onSaveCsv = { onExportActiveSession(ExportFormat.CSV, true) },
                onPreviewJson = { onExportActiveSession(ExportFormat.JSON, false) },
                onPreviewCsv = { onExportActiveSession(ExportFormat.CSV, false) }
            )

            if (uiState.savedSessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = "History Empty",
                            tint = TextMutedDark,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Saved Diagnostic Sessions",
                            color = TextPrimaryDark,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.history_empty_tip),
                            color = TextMutedDark,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = uiState.savedSessions.sortedByDescending { it.startTime },
                        key = { it.sessionId }
                    ) { session ->
                        val isExpanded = uiState.selectedHistorySessionId == session.sessionId
                        val isCurrentActive = session.sessionId == uiState.activeSessionId
                        SessionCard(
                            session = session,
                            isCurrentActive = isCurrentActive,
                            isExpanded = isExpanded,
                            isBusy = uiState.isExportGenerating,
                            onToggleExpand = { onSelectSession(session.sessionId) },
                            onSaveJson = { onExportSavedSession(session, ExportFormat.JSON, true) },
                            onSaveCsv = { onExportSavedSession(session, ExportFormat.CSV, true) },
                            onPreviewJson = { onExportSavedSession(session, ExportFormat.JSON, false) },
                            onDeleteClick = { onRequestDeleteSession(session.sessionId) }
                        )
                    }
                }
            }
        }
    }

    if (uiState.sessionDeleteConfirmId != null) {
        AlertDialog(
            onDismissRequest = onDismissDeleteSession,
            containerColor = SurfaceDark,
            title = {
                Text(
                    text = stringResource(R.string.history_delete_confirm_title),
                    color = CrimsonAlert,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.history_delete_confirm_body),
                    color = TextSecondaryDark,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDeleteSession,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_delete_session_button")
                ) {
                    Text(text = stringResource(R.string.history_delete_session), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteSession,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(text = "CANCEL", color = TextPrimaryDark)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveSessionExportCard(
    uiState: DiagnosticUiState,
    onSaveJson: () -> Unit,
    onSaveCsv: () -> Unit,
    onPreviewJson: () -> Unit,
    onPreviewCsv: () -> Unit
) {
    val sampleCount = remember(uiState.validatedSnapshot, uiState.telemetryMap) {
        val historyCount = uiState.validatedSnapshot.channels.values.sumOf {
            if (it.history.isNotEmpty()) it.history.size else 1
        }
        maxOf(historyCount, uiState.telemetryMap.size)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceDark)
            .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.history_active_session_title),
                    color = CyberCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${uiState.selectedProfile.make} ${uiState.selectedProfile.model}",
                    color = TextPrimaryDark,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "VIN: ${uiState.vehicleVin.ifBlank { uiState.selectedProfile.vin }}",
                    color = TextMutedDark,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            ProvenanceBadge(provenance = uiState.validatedSnapshot.provenance)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(CarbonDark)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatItem(label = "Evidence Frames", value = "${uiState.evidenceLogs.size}", color = CyberCyan)
            StatItem(label = "Telemetry Samples", value = "$sampleCount", color = NeonEmerald)
            StatItem(
                label = "Active Faults",
                value = "${uiState.dtcScanResult.totalFaults}",
                color = if (uiState.dtcScanResult.totalFaults > 0) CrimsonAlert else NeonEmerald
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSaveJson,
                enabled = !uiState.isExportGenerating,
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("export_active_json_button")
            ) {
                Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.history_save_json), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onSaveCsv,
                enabled = !uiState.isExportGenerating,
                colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("export_active_csv_button")
            ) {
                Icon(imageVector = Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.history_save_csv), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onPreviewJson,
                enabled = !uiState.isExportGenerating,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_active_json_button")
            ) {
                Icon(imageVector = Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp), tint = CyberCyan)
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.history_preview_json), color = CyberCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = onPreviewCsv,
                enabled = !uiState.isExportGenerating,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_active_csv_button")
            ) {
                Icon(imageVector = Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp), tint = NeonEmerald)
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.history_preview_csv), color = NeonEmerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionCard(
    session: DiagnosticSessionEntity,
    isCurrentActive: Boolean,
    isExpanded: Boolean,
    isBusy: Boolean,
    onToggleExpand: () -> Unit,
    onSaveJson: () -> Unit,
    onSaveCsv: () -> Unit,
    onPreviewJson: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val timeStr = remember(session.startTime) {
        SimpleDateFormat("MMM dd, yyyy - HH:mm", Locale.US).format(Date(session.startTime))
    }
    val prov = remember(session.provenance) {
        try {
            DataProvenance.valueOf(session.provenance)
        } catch (_: Exception) {
            DataProvenance.SIMULATOR
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceVariantDark)
            .border(
                width = 1.dp,
                color = if (isExpanded) CyberCyan.copy(alpha = 0.65f) else SurfaceBorderDark,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onToggleExpand)
            .padding(14.dp)
            .testTag("saved_session_card_${session.sessionId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = CyberBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timeStr,
                    color = TextPrimaryDark,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isCurrentActive) "LIVE" else session.status,
                    color = if (isCurrentActive || session.status == "ACTIVE") NeonEmerald else TextMutedDark,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse Session" else "Expand Session",
                    tint = TextSecondaryDark,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${session.vehicleMake} ${session.vehicleModel}",
                    color = CyberCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "VIN: ${session.vin.takeIf { it.isNotBlank() } ?: "Unknown"}",
                    color = TextMutedDark,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            ProvenanceBadge(provenance = prov)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(text = "Frames", color = TextMutedDark, fontSize = 10.sp)
                Text(text = "${session.totalFrames}", color = TextPrimaryDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Column {
                Text(text = "Adapter", color = TextMutedDark, fontSize = 10.sp)
                Text(text = session.adapterName, color = TextSecondaryDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = "Faults", color = TextMutedDark, fontSize = 10.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (session.faultCount > 0) {
                        Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = "${session.faultCount}",
                        color = if (session.faultCount > 0) CrimsonAlert else NeonEmerald,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Protocol: ${session.protocol} | ID: ${session.sessionId}",
                    color = TextMutedDark,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveJson,
                        enabled = !isBusy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("session_save_json_${session.sessionId}")
                    ) {
                        Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp), tint = CyberCyan)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "JSON", color = CyberCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onSaveCsv,
                        enabled = !isBusy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("session_save_csv_${session.sessionId}")
                    ) {
                        Icon(imageVector = Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(14.dp), tint = NeonEmerald)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "CSV", color = NeonEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onPreviewJson,
                        enabled = !isBusy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("session_preview_${session.sessionId}")
                    ) {
                        Icon(imageVector = Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextPrimaryDark)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "PREVIEW", color = TextPrimaryDark, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    if (!isCurrentActive) {
                        OutlinedButton(
                            onClick = onDeleteClick,
                            enabled = !isBusy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("session_delete_${session.sessionId}")
                        ) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete Session", modifier = Modifier.size(14.dp), tint = CrimsonAlert)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.history_delete_session), color = CrimsonAlert, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column {
        Text(text = label, color = TextMutedDark, fontSize = 10.sp)
        Text(
            text = value,
            color = color,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
