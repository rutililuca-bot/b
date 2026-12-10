package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.Operator
import com.example.engine.ShiftScheduleConfig
import com.example.engine.UtcDate
import com.example.export.ExportUtils
import com.example.ui.theme.JetBrainsMonoFontFamily

enum class PdfExportScope {
    TEAM,
    SINGLE_OPERATOR,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfExportSheet(
    config: ShiftScheduleConfig,
    selectedYear: Int,
    selectedMonth: Int,
    onStepMonth: (Int) -> Unit,
    onDownloadPdf: (scope: PdfExportScope, operator: Operator?) -> Unit,
    onSharePdf: (scope: PdfExportScope, operator: Operator?) -> Unit,
    onOpenWhatsApp: (scope: PdfExportScope, operator: Operator?) -> Unit,
    onSendEmail: (scope: PdfExportScope, operator: Operator?) -> Unit,
    onSystemPrint: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val enabledOperators = remember(config.operators) {
        config.operators
            .filter { it.enabled }
            .sortedBy { if (it.isJolly) 1 else 0 }
    }

    var exportScope by remember { mutableStateOf(PdfExportScope.TEAM) }
    var selectedOperator by remember(enabledOperators) {
        mutableStateOf(enabledOperators.firstOrNull())
    }
    var operatorMenuExpanded by remember { mutableStateOf(false) }

    val monthLabel = UtcDate.monthLabelIt(selectedYear, selectedMonth)
    val fileNamePreview = if (exportScope == PdfExportScope.TEAM || selectedOperator == null) {
        ExportUtils.pdfTeamFileName(selectedYear, selectedMonth)
    } else {
        ExportUtils.pdfOperatorFileName(selectedOperator!!.name, selectedYear, selectedMonth)
    }

    val singleOpSummary = remember(
        config,
        selectedYear,
        selectedMonth,
        exportScope,
        selectedOperator,
    ) {
        if (exportScope == PdfExportScope.SINGLE_OPERATOR && selectedOperator != null) {
            ExportUtils.buildOperatorPdfReportData(
                year = selectedYear,
                month = selectedMonth,
                operator = selectedOperator!!,
                anchorISO = config.anchorISO,
                overrides = config.overrides,
            ).summary
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Esporta & Condividi PDF",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            // Reference month row
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { onStepMonth(-1) },
                        modifier = Modifier.testTag("pdf_prev_month_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Mese precedente",
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Mese di riferimento",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = monthLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onStepMonth(1) },
                        modifier = Modifier.testTag("pdf_next_month_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Mese successivo",
                        )
                    }
                }
            }

            // Scope selection
            Text(
                text = "Cosa vuoi esportare?",
                style = MaterialTheme.typography.titleSmall,
            )

            ScopeOptionCard(
                selected = exportScope == PdfExportScope.TEAM,
                title = "Tutta la Squadra (Griglia completa A4 Orizzontale)",
                subtitle = "Tabella mensile colorata ad alto contrasto con Ore, Notti e legenda orari",
                testTag = "pdf_scope_team",
                onClick = { exportScope = PdfExportScope.TEAM },
            )

            ScopeOptionCard(
                selected = exportScope == PdfExportScope.SINGLE_OPERATOR,
                title = "Singolo Operatore (Scheda personale A4 Verticale)",
                subtitle = "Dettaglio giorno per giorno con orari esatti, note/cambi e riepilogo personale",
                testTag = "pdf_scope_single",
                onClick = { exportScope = PdfExportScope.SINGLE_OPERATOR },
            )

            AnimatedVisibility(visible = exportScope == PdfExportScope.SINGLE_OPERATOR) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = operatorMenuExpanded,
                        onExpandedChange = { operatorMenuExpanded = !operatorMenuExpanded },
                    ) {
                        OutlinedTextField(
                            value = selectedOperator?.let {
                                if (it.isJolly) "${it.name} (Jolly)" else it.name
                            } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Seleziona operatore") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = operatorMenuExpanded)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("pdf_operator_dropdown"),
                        )
                        ExposedDropdownMenu(
                            expanded = operatorMenuExpanded,
                            onDismissRequest = { operatorMenuExpanded = false },
                        ) {
                            enabledOperators.forEach { op ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (op.isJolly) "${op.name} (Jolly)" else op.name,
                                            fontWeight = if (op.id == selectedOperator?.id) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                        )
                                    },
                                    onClick = {
                                        selectedOperator = op
                                        operatorMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    singleOpSummary?.let { sum ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Anteprima ${sum.operator.name}: ${sum.totalHours}h • Notti ${sum.nightCount} • Domeniche ${sum.sundaysWorked} • Ferie ${sum.ferieCount} • Perm. ${sum.permCount}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            // Target file preview pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = fileNamePreview,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Primary actions: Download PDF & Share PDF
            Button(
                onClick = { onDownloadPdf(exportScope, selectedOperator) },
                enabled = exportScope == PdfExportScope.TEAM || selectedOperator != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("download_pdf_button"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scarica PDF")
            }

            FilledTonalButton(
                onClick = { onSharePdf(exportScope, selectedOperator) },
                enabled = exportScope == PdfExportScope.TEAM || selectedOperator != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_pdf_button"),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Condividi PDF (WhatsApp / Mail / Altro)")
            }

            // Quick text send row: Open WhatsApp & Send via Email
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onOpenWhatsApp(exportScope, selectedOperator) },
                    enabled = exportScope == PdfExportScope.TEAM || selectedOperator != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pdf_open_whatsapp_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apri WhatsApp", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onSendEmail(exportScope, selectedOperator) },
                    enabled = exportScope == PdfExportScope.TEAM || selectedOperator != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pdf_send_email_button"),
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Invia via Email", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            TextButton(
                onClick = onSystemPrint,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("pdf_system_print_button"),
            ) {
                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stampa di sistema")
            }
        }
    }
}

@Composable
private fun ScopeOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
