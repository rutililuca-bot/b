package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.MonthlyOperatorSummary
import com.example.engine.UtcDate
import com.example.ui.ShiftUiState
import com.example.ui.components.OlimpicoGoldPrimaryButton
import com.example.ui.components.OlimpicoNavySecondaryButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlySummaryScreen(
    state: ShiftUiState,
    onStepMonth: (Int) -> Unit,
    onExportCsvFile: () -> Unit,
    onShareCsv: () -> Unit,
    onOpenPdfExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grid = state.monthlyGrid
    val palette = LocalShiftPalette.current
    val tableHScroll = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Month Header + Export/Print Actions
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, palette.cardBorderGold),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { onStepMonth(-1) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mese precedente")
                            }
                            Text(
                                text = "RIEPILOGO ${UtcDate.monthLabelIt(grid.year, grid.month).uppercase()}",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                ),
                            )
                            IconButton(
                                onClick = { onStepMonth(1) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mese successivo")
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OlimpicoGoldPrimaryButton(
                                onClick = onOpenPdfExport,
                                modifier = Modifier.testTag("open_pdf_export_button"),
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Esporta PDF / Condividi", fontWeight = FontWeight.Bold)
                            }
                            OlimpicoNavySecondaryButton(
                                onClick = onExportCsvFile,
                                modifier = Modifier.testTag("export_csv_button"),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Esporta CSV", fontWeight = FontWeight.SemiBold)
                            }
                            OlimpicoNavySecondaryButton(
                                onClick = onShareCsv,
                                modifier = Modifier.testTag("share_csv_button"),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Condividi CSV", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Consolidated Table
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, palette.cardBorderGold),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(tableHScroll),
                    ) {
                        // Header
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(vertical = 10.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TableCellText("Operatore", 132.dp, bold = true, alignStart = true)
                            TableCellText("Ore", 64.dp, bold = true)
                            TableCellText("M", 46.dp, bold = true)
                            TableCellText("P", 46.dp, bold = true)
                            TableCellText("N", 46.dp, bold = true)
                            TableCellText("Extra", 54.dp, bold = true)
                            TableCellText("Dom", 52.dp, bold = true)
                            TableCellText("Ferie", 54.dp, bold = true)
                            TableCellText("Mal", 50.dp, bold = true)
                            TableCellText("Perm", 54.dp, bold = true)
                            TableCellText("Cambi", 68.dp, bold = true)
                            TableCellText("Rip.<8h", 58.dp, bold = true)
                        }
                        HorizontalDivider()

                        grid.summaries.forEach { s ->
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TableCellText(s.operator.name, 132.dp, bold = true, alignStart = true)
                                TableCellText("${s.totalHours}h", 64.dp, bold = true, mono = true)
                                TableCellText("${s.morningCount}", 46.dp, mono = true)
                                TableCellText("${s.afternoonCount}", 46.dp, mono = true)
                                TableCellText("${s.nightCount}", 46.dp, mono = true)
                                TableCellText("${s.extraCount}", 54.dp, mono = true)
                                TableCellText("${s.sundaysWorked}", 52.dp, mono = true)
                                TableCellText("${s.ferieCount}", 54.dp, mono = true)
                                TableCellText("${s.malCount}", 50.dp, mono = true)
                                TableCellText("${s.permCount}", 54.dp, mono = true)
                                val swapLabel = formatSwapBalanceCell(s)
                                Text(
                                    text = swapLabel,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (s.swapsGiven > 0 || s.swapsTaken > 0) FontWeight.Bold else FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = when {
                                        s.swapBalance > 0 -> palette.okGreen
                                        s.swapBalance < 0 -> palette.alertRed
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(68.dp),
                                )
                                Text(
                                    text = "${s.impossibleRestCount}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (s.impossibleRestCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (s.impossibleRestCount > 0) palette.alertRed else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(58.dp),
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        }

                        // Team Totals Footer
                        val totalHours = grid.summaries.sumOf { it.totalHours }
                        val totalM = grid.summaries.sumOf { it.morningCount }
                        val totalP = grid.summaries.sumOf { it.afternoonCount }
                        val totalN = grid.summaries.sumOf { it.nightCount }
                        val totalExtra = grid.summaries.sumOf { it.extraCount }
                        val totalSun = grid.summaries.sumOf { it.sundaysWorked }
                        val totalFerie = grid.summaries.sumOf { it.ferieCount }
                        val totalMal = grid.summaries.sumOf { it.malCount }
                        val totalPerm = grid.summaries.sumOf { it.permCount }
                        val totalSwaps = grid.summaries.sumOf { it.swapsTaken }

                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(vertical = 10.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TableCellText("Totale Sala", 132.dp, bold = true, alignStart = true)
                            TableCellText("${totalHours}h", 64.dp, bold = true, mono = true)
                            TableCellText("$totalM", 46.dp, bold = true, mono = true)
                            TableCellText("$totalP", 46.dp, bold = true, mono = true)
                            TableCellText("$totalN", 46.dp, bold = true, mono = true)
                            TableCellText("$totalExtra", 54.dp, bold = true, mono = true)
                            TableCellText("$totalSun", 52.dp, bold = true, mono = true)
                            TableCellText("$totalFerie", 54.dp, bold = true, mono = true)
                            TableCellText("$totalMal", 50.dp, bold = true, mono = true)
                            TableCellText("$totalPerm", 54.dp, bold = true, mono = true)
                            TableCellText("$totalSwaps", 68.dp, bold = true, mono = true)
                            TableCellText("${grid.impossibleRestTotal}", 58.dp, bold = true, mono = true)
                        }
                    }
                }
            }

            // Per-Operator Detail Cards for Quick Glance on Phone
            items(grid.summaries, key = { it.operator.id }) { summary ->
                OperatorSummaryCard(summary = summary)
            }
        }
    }
}

@Composable
private fun TableCellText(
    text: String,
    width: Dp,
    bold: Boolean = false,
    mono: Boolean = false,
    alignStart: Boolean = false,
) {
    Text(
        text = text,
        style = if (mono) {
            MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            )
        } else {
            MaterialTheme.typography.bodyMedium.copy(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            )
        },
        textAlign = if (alignStart) TextAlign.Start else TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OperatorSummaryCard(summary: MonthlyOperatorSummary) {
    val palette = LocalShiftPalette.current
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (summary.impossibleRestCount > 0) palette.alertRed else palette.cardBorderGold,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summary.operator.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "${summary.totalHours} ore",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricChip("Notti", summary.nightCount)
                MetricChip("Domeniche", summary.sundaysWorked)
                MetricChip("Ferie", summary.ferieCount)
                MetricChip("Malattia", summary.malCount)
                MetricChip("Extra", summary.extraCount)
                MetricChip("Permessi", summary.permCount)
                MetricChipText("Cambi", "${formatSwapBalanceCell(summary)} (${summary.swapsTaken} rec/${summary.swapsGiven} ced)")
            }
        }
    }
}

private fun formatSwapBalanceCell(s: MonthlyOperatorSummary): String = when {
    s.swapsGiven == 0 && s.swapsTaken == 0 -> "0"
    s.swapBalance > 0 -> "+${s.swapBalance}"
    s.swapBalance < 0 -> "${s.swapBalance}"
    else -> "0(${s.swapsTaken}↔)"
}

@Composable
private fun MetricChip(label: String, count: Int) {
    MetricChipText(label = label, valueText = count.toString())
}

@Composable
private fun MetricChipText(label: String, valueText: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = "$label: $valueText",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
