package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.engine.AppThemeMode
import com.example.engine.DailyCoverageResult
import com.example.ui.theme.OlimpicoGold
import com.example.engine.Operator
import com.example.engine.ResolvedCell
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftScheduleConfig
import com.example.engine.UtcDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette

@Composable
fun rememberAsyncImageBitmap(@DrawableRes resId: Int): ImageBitmap? {
    val context = LocalContext.current
    val state by produceState<ImageBitmap?>(initialValue = null, key1 = resId) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 2
                }
                BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }
    return state
}

@Composable
fun ShiftCodePill(
    code: ShiftCode,
    isOverride: Boolean = false,
    hasError: Boolean = false,
    hasCustomTime: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShiftPalette.current
    val style = palette.styleFor(code)
    val bg = if (hasError) palette.alertRedContainer else style.container
    val fg = if (hasError) palette.alertOnRedContainer else style.content
    val borderColor = if (hasError) palette.alertRed else style.accent
    val outerShape = RoundedCornerShape(if (compact) 8.dp else 10.dp)
    val innerShape = RoundedCornerShape(if (compact) 6.dp else 8.dp)
    val showDoubleBorder = style.hasDoubleBorder && !hasError

    Box(
        modifier = modifier
            .clip(outerShape)
            .background(bg)
            .border(
                width = if (hasError) 2.dp else 1.5.dp,
                color = borderColor,
                shape = outerShape,
            )
            .then(
                if (showDoubleBorder) {
                    Modifier
                        .padding(if (compact) 2.dp else 2.5.dp)
                        .border(
                            width = 1.dp,
                            color = borderColor.copy(alpha = 0.9f),
                            shape = innerShape,
                        )
                        .padding(horizontal = if (compact) 4.dp else 7.dp, vertical = if (compact) 2.dp else 3.5.dp)
                } else {
                    Modifier.padding(horizontal = if (compact) 6.dp else 10.dp, vertical = if (compact) 4.dp else 6.dp)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        val displayCode = if (compact) {
            when (code) {
                ShiftCode.PERM -> "PR"
                ShiftCode.FERIE -> "FE"
                ShiftCode.EXTRA -> "EX"
                ShiftCode.MAL -> "MA"
                ShiftCode.RIP -> "RI"
                else -> code.name
            }
        } else {
            code.name
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = displayCode,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 11.5.sp else 13.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = fg,
                maxLines = 1,
            )
            if (hasCustomTime && !compact && !hasError) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = "Orario personalizzato",
                    tint = fg.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp),
                )
            }
            if (hasError) {
                Text(
                    text = "!",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                    ),
                    color = palette.alertRed,
                )
            }
        }

        if (isOverride || hasCustomTime) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (hasError) palette.alertRed else style.content)
            )
        }
    }
}

@Composable
fun CoverageBanner(
    date: UtcDate,
    coverage: DailyCoverageResult,
    onOpenTwoShiftCoverage: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShiftPalette.current
    val hasAlert = coverage.hasAnyAlert

    val containerColor = if (hasAlert) palette.alertRedContainer else palette.okGreenContainer
    val borderColor = if (hasAlert) palette.alertRed else palette.okGreen.copy(alpha = 0.45f)
    val contentColor = if (hasAlert) palette.alertOnRedContainer else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (hasAlert) Icons.Filled.Error else Icons.Filled.CheckCircle,
                    contentDescription = if (hasAlert) "Allerta copertura" else "Copertura completa",
                    tint = if (hasAlert) palette.alertRed else palette.okGreen,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            hasAlert -> "Attenzione copertura ${date.toDisplayItalian()}"
                            coverage.isTwoShiftMode -> "Copertura H24 Completa (Modalità 2 Turni)"
                            else -> "Copertura H24 completa (M + P + N)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor,
                    )
                    if (!coverage.isComplete) {
                        if (coverage.uncoveredWindows.isNotEmpty()) {
                            Text(
                                text = "Ore scoperte: ${coverage.uncoveredWindows.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertRed,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else if (coverage.missing.isNotEmpty()) {
                            Text(
                                text = "Turni scoperti: ${
                                    coverage.missing.joinToString(", ") {
                                        val def = ShiftEngine.definitionOf(it)
                                        "${def.label} (${it.name})"
                                    }
                                }",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertRed,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (coverage.impossibleRestOperators.isNotEmpty()) {
                        val restText = if (coverage.restViolationMessages.isNotEmpty()) {
                            coverage.restViolationMessages.entries.joinToString(" • ") { (opId, msg) ->
                                val opName = coverage.impossibleRestOperators.firstOrNull { it.id == opId }?.name ?: opId
                                "$opName: $msg"
                            }
                        } else {
                            "Riposo insufficiente (< 8h): ${coverage.impossibleRestOperators.joinToString(", ") { it.name }}"
                        }
                        Text(
                            text = restText,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.alertRed,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (!coverage.isComplete && onOpenTwoShiftCoverage != null) {
                OlimpicoGoldPrimaryButton(
                    onClick = onOpenTwoShiftCoverage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_two_shift_coverage_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Copri giornata su 2 turni (es. 06-18 / 18-06)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class PendingUnsafeShiftChoice(
    val code: ShiftCode,
    val customStart: String?,
    val customEnd: String?,
    val customHours: Int?,
    val warningText: String,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CellQuickMenuSheet(
    config: ShiftScheduleConfig,
    cell: ResolvedCell,
    onApplyShift: (ShiftCode, note: String?, customStart: String?, customEnd: String?, customHours: Int?) -> Unit,
    onResetToBase: () -> Unit,
    onRequestSwap: () -> Unit,
    onRestartCycleHere: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteInput by remember(cell.operator.id, cell.date) { mutableStateOf(cell.note.orEmpty()) }
    var pendingUnsafeChoice by remember(cell.operator.id, cell.date) {
        mutableStateOf<PendingUnsafeShiftChoice?>(null)
    }

    val initialShowCustom = cell.hasCustomTime ||
        cell.effectiveShift == ShiftCode.D12 ||
        cell.effectiveShift == ShiftCode.N12
    var showCustomEditor by remember(cell.operator.id, cell.date) {
        mutableStateOf(initialShowCustom)
    }
    var customCode by remember(cell.operator.id, cell.date) {
        mutableStateOf(
            if (ShiftEngine.definitionOf(cell.effectiveShift).isWorking) {
                cell.effectiveShift
            } else {
                ShiftCode.D12
            }
        )
    }
    var customStart by remember(cell.operator.id, cell.date) {
        mutableStateOf(cell.effectiveStart ?: "06:00")
    }
    var customEnd by remember(cell.operator.id, cell.date) {
        mutableStateOf(cell.effectiveEnd ?: "18:00")
    }

    val baseDef = ShiftEngine.definitionOf(cell.baseShift)
    val effectiveDef = ShiftEngine.definitionOf(cell.effectiveShift)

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cell.operator.name,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    val timeSubtitle = if (effectiveDef.isWorking) {
                        "${cell.effectiveTimeRange} (${cell.effectiveHours}h)"
                    } else {
                        "Base: ${baseDef.label} (${cell.baseShift.name})"
                    }
                    Text(
                        text = "${cell.date.fullWeekdayIt()} ${cell.date.toDisplayItalian()} • $timeSubtitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ShiftCodePill(
                    code = cell.effectiveShift,
                    isOverride = cell.isOverride,
                    hasError = cell.hasImpossibleRest,
                    hasCustomTime = cell.hasCustomTime,
                )
            }

            if (cell.hasImpossibleRest && cell.restWarning != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.alertRedContainer,
                    border = BorderStroke(1.dp, palette.alertRed),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = palette.alertRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = cell.restWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.alertOnRedContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onRequestSwap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("request_swap_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Chiedi Cambio Turno")
                }
                OutlinedButton(
                    onClick = onRestartCycleHere,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restart_cycle_here_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Autorenew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Riparti ciclo da qui")
                }
            }

            AnimatedVisibility(visible = pendingUnsafeChoice != null) {
                pendingUnsafeChoice?.let { choice ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.alertRedContainer,
                        border = BorderStroke(1.5.dp, palette.alertRed),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "Avviso riposo insufficiente",
                                    tint = palette.alertRed,
                                )
                                Text(
                                    text = "Riposo insufficiente (< 8h)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.alertRed,
                                )
                            }
                            Text(
                                text = choice.warningText,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertOnRedContainer,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { pendingUnsafeChoice = null },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Annulla")
                                }
                                Button(
                                    onClick = {
                                        onApplyShift(
                                            choice.code,
                                            noteInput,
                                            choice.customStart,
                                            choice.customEnd,
                                            choice.customHours,
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.alertRed,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("force_unsafe_shift_button"),
                                ) {
                                    Text("Applica e segnala")
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("Nota eccezione (opzionale)") },
                placeholder = { Text("Es. Cambio con Operatore 2") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cell_note_input"),
            )

            Text(
                text = "Turni Prolungati (12h) & Orario Personalizzato",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(ShiftCode.D12, ShiftCode.N12).forEach { code ->
                    val def = ShiftEngine.definitionOf(code)
                    val warning = ShiftEngine.wouldCauseImpossibleRest(
                        config = config,
                        operator = cell.operator,
                        date = cell.date,
                        candidateShift = code,
                        customStart = def.start,
                        customEnd = def.end,
                    )
                    QuickShiftOptionButton(
                        code = code,
                        isSelected = showCustomEditor && customCode == code,
                        warningText = warning,
                        onClick = {
                            customCode = code
                            customStart = def.start ?: "06:00"
                            customEnd = def.end ?: "18:00"
                            showCustomEditor = true
                            pendingUnsafeChoice = null
                        },
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (!showCustomEditor) {
                        val baseWorking = if (ShiftEngine.definitionOf(cell.effectiveShift).isWorking) {
                            cell.effectiveShift
                        } else {
                            ShiftCode.D12
                        }
                        customCode = baseWorking
                        customStart = cell.effectiveStart ?: "06:00"
                        customEnd = cell.effectiveEnd ?: "18:00"
                    }
                    showCustomEditor = !showCustomEditor
                    pendingUnsafeChoice = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_time_toggle_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (showCustomEditor) {
                        "Nascondi Orario Personalizzato"
                    } else {
                        "Turno con Orario Personalizzato"
                    }
                )
            }

            AnimatedVisibility(visible = showCustomEditor) {
                val computedHours = ShiftEngine.computeDurationHours(customStart, customEnd)
                val customRestWarning = ShiftEngine.wouldCauseImpossibleRest(
                    config = config,
                    operator = cell.operator,
                    date = cell.date,
                    candidateShift = customCode,
                    customStart = customStart,
                    customEnd = customEnd,
                )
                val customStyle = palette.styleFor(customCode)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        width = if (customRestWarning != null) 1.5.dp else 1.dp,
                        color = if (customRestWarning != null) palette.alertRed else customStyle.accent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_time_editor_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Configura orario (${customCode.name})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                ShiftCode.D12,
                                ShiftCode.N12,
                                ShiftCode.M,
                                ShiftCode.P,
                                ShiftCode.N,
                                ShiftCode.EXTRA,
                            ).forEach { candidate ->
                                FilterChip(
                                    selected = customCode == candidate,
                                    onClick = {
                                        customCode = candidate
                                        val cDef = ShiftEngine.definitionOf(candidate)
                                        if (cDef.start != null && cDef.end != null) {
                                            customStart = cDef.start
                                            customEnd = cDef.end
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = candidate.name,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    },
                                    modifier = Modifier.testTag("custom_code_chip_${candidate.name}"),
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val quickTimePairs = listOf(
                                "06:00-18:00" to ("06:00" to "18:00"),
                                "18:00-06:00" to ("18:00" to "06:00"),
                                "07:00-19:00" to ("07:00" to "19:00"),
                                "14:00-02:00" to ("14:00" to "02:00"),
                                "22:00-10:00" to ("22:00" to "10:00"),
                            )
                            quickTimePairs.forEach { (label, pair) ->
                                FilterChip(
                                    selected = customStart == pair.first && customEnd == pair.second,
                                    onClick = {
                                        customStart = pair.first
                                        customEnd = pair.second
                                    },
                                    label = { Text(label, fontFamily = JetBrainsMonoFontFamily) },
                                    modifier = Modifier.testTag("custom_time_preset_$label"),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TimeSlotDropdown(
                                label = "Ora inizio",
                                value = customStart,
                                onSelect = { customStart = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cell_custom_start_dropdown"),
                            )
                            TimeSlotDropdown(
                                label = "Ora fine",
                                value = customEnd,
                                onSelect = { customEnd = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cell_custom_end_dropdown"),
                            )
                        }

                        Text(
                            text = "Durata calcolata: $computedHours ore ($customStart – $customEnd)",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("custom_duration_label"),
                        )

                        if (customRestWarning != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.alertRedContainer,
                                border = BorderStroke(1.dp, palette.alertRed),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = customRestWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.alertOnRedContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val hrs = computedHours.coerceIn(1, 24)
                                if (customRestWarning != null) {
                                    pendingUnsafeChoice = PendingUnsafeShiftChoice(
                                        code = customCode,
                                        customStart = customStart,
                                        customEnd = customEnd,
                                        customHours = hrs,
                                        warningText = customRestWarning,
                                    )
                                } else {
                                    onApplyShift(customCode, noteInput, customStart, customEnd, hrs)
                                }
                            },
                            enabled = computedHours > 0,
                            colors = if (customRestWarning != null) {
                                ButtonDefaults.buttonColors(
                                    containerColor = palette.alertRed,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_custom_time_button"),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (customRestWarning != null) {
                                    "Applica $customCode (${computedHours}h) con segnalazione"
                                } else {
                                    "Applica ${customCode.name} ($customStart–$customEnd • ${computedHours}h)"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Text(
                text = "Eccezioni rapide",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val quickExceptions = listOf(ShiftCode.FERIE, ShiftCode.MAL, ShiftCode.EXTRA)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickExceptions.forEach { code ->
                    QuickShiftOptionButton(
                        code = code,
                        isSelected = cell.effectiveShift == code && !cell.hasCustomTime,
                        warningText = null,
                        onClick = { onApplyShift(code, noteInput, null, null, null) },
                    )
                }
            }

            Text(
                text = "Cambio turno / riposo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val shiftChanges = listOf(
                ShiftCode.M,
                ShiftCode.P,
                ShiftCode.N,
                ShiftCode.PERM,
                ShiftCode.RIP,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shiftChanges.forEach { code ->
                    val warning = ShiftEngine.wouldCauseImpossibleRest(
                        config = config,
                        operator = cell.operator,
                        date = cell.date,
                        candidateShift = code,
                    )
                    QuickShiftOptionButton(
                        code = code,
                        isSelected = cell.effectiveShift == code && !cell.hasCustomTime,
                        warningText = warning,
                        onClick = {
                            if (warning != null) {
                                pendingUnsafeChoice = PendingUnsafeShiftChoice(
                                    code = code,
                                    customStart = null,
                                    customEnd = null,
                                    customHours = null,
                                    warningText = warning,
                                )
                            } else {
                                onApplyShift(code, noteInput, null, null, null)
                            }
                        },
                    )
                }
            }

            if (cell.isOverride) {
                HorizontalDivider()
                OutlinedButton(
                    onClick = onResetToBase,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_cell_override_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Ripristina ciclo base (${cell.baseShift.name})")
                }
            }
        }
    }
}

@Composable
private fun QuickShiftOptionButton(
    code: ShiftCode,
    isSelected: Boolean,
    warningText: String?,
    onClick: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val style = palette.styleFor(code)
    val def = ShiftEngine.definitionOf(code)
    val hasWarning = warningText != null
    val outerShape = RoundedCornerShape(12.dp)
    val innerShape = RoundedCornerShape(9.dp)
    val showDoubleBorder = style.hasDoubleBorder && !hasWarning
    val resolvedBorderColor = when {
        hasWarning -> palette.alertRed
        isSelected -> style.content
        else -> style.accent
    }

    Box(
        modifier = Modifier
            .clip(outerShape)
            .background(if (hasWarning) palette.alertRedContainer else style.container)
            .border(
                width = if (isSelected || hasWarning) 2.5.dp else 1.5.dp,
                color = resolvedBorderColor,
                shape = outerShape,
            )
            .clickable(onClick = onClick)
            .testTag("shift_option_${code.name}")
            .then(
                if (showDoubleBorder) {
                    Modifier
                        .padding(3.dp)
                        .border(
                            width = 1.dp,
                            color = resolvedBorderColor.copy(alpha = 0.9f),
                            shape = innerShape,
                        )
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                } else {
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                }
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = code.name,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (hasWarning) palette.alertRed else style.content,
                )
                Text(
                    text = def.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (hasWarning) palette.alertOnRedContainer else style.content,
                )
            }
            Text(
                text = if (hasWarning) "Riposo < 8h" else def.timeRange,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (hasWarning) palette.alertRed else style.content.copy(alpha = 0.9f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperatorEditSheet(
    operator: Operator,
    anchorDate: UtcDate,
    onSave: (name: String, offset: Int, enabled: Boolean) -> Unit,
    onReprogramCycle: () -> Unit,
    onOpenBulkSwap: () -> Unit,
    onDeleteJolly: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(operator.id) { mutableStateOf(operator.name) }
    var offset by remember(operator.id) { mutableIntStateOf(operator.cycleOffset) }
    var enabled by remember(operator.id) { mutableStateOf(operator.enabled) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = if (operator.isJolly) "Configura Operatore Jolly" else "Modifica Operatore",
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome operatore") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("operator_name_input"),
            )

            if (operator.isJolly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Jolly attivo in griglia", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Il Jolly ha base fissa in Riposo (RIP) ed è pronto per sostituzioni ed eccezioni",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        modifier = Modifier.testTag("jolly_enabled_switch"),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sfasamento ciclo (offset rispetto al ${anchorDate.toDisplayItalian()})",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (0..7).forEach { candidateOffset ->
                            val shiftOnAnchor = ShiftEngine.BASE_CYCLE[candidateOffset]
                            FilterChip(
                                selected = offset == candidateOffset,
                                onClick = { offset = candidateOffset },
                                label = {
                                    Text(
                                        "+$candidateOffset (${shiftOnAnchor.name})",
                                        fontFamily = JetBrainsMonoFontFamily,
                                    )
                                },
                                modifier = Modifier.testTag("offset_chip_$candidateOffset"),
                            )
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onReprogramCycle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("operator_reprogram_cycle_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Riprogrammazione Automatica Ciclo")
            }

            OutlinedButton(
                onClick = onOpenBulkSwap,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("operator_bulk_swap_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Scambio Multiplo / in Blocco")
            }

            if (operator.isJolly && onDeleteJolly != null) {
                val palette = LocalShiftPalette.current
                OutlinedButton(
                    onClick = onDeleteJolly,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.alertRed),
                    border = BorderStroke(1.dp, palette.alertRed.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_jolly_from_edit_button"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Rimuovi questo Operatore Jolly")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Annulla")
                }
                Button(
                    onClick = { onSave(name, offset, enabled) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_operator_button"),
                ) {
                    Text("Salva")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndBackupSheet(
    config: ShiftScheduleConfig,
    userEmail: String?,
    isOnline: Boolean,
    selectedYear: Int,
    selectedMonth: Int,
    onUpdateAnchorDate: (UtcDate) -> Unit,
    onAddJolly: () -> Unit,
    onRemoveJolly: (operatorId: String) -> Unit,
    onRenameOperator: (operatorId: String, newName: String) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onExportJsonFile: () -> Unit,
    onShareJson: () -> Unit,
    onImportJsonFile: () -> Unit,
    onClearMonthOverrides: () -> Unit,
    onResetDefault: () -> Unit,
    onOpenBulkSwap: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var anchorInput by remember(config.anchorISO) { mutableStateOf(config.anchorISO) }
    val parsedAnchor = UtcDate.parseIso(anchorInput)
    val jollyOps = remember(config.operators) { config.operators.filter { it.isJolly } }
    var editingJollyId by remember { mutableStateOf<String?>(null) }
    var editingJollyName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Configurazione & Cloud", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isOnline) "Sincronizzazione Cloud Attiva" else "Connessione Cloud...",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = userEmail ?: "Account Google connesso",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Text("Esci")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tema interfaccia", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.id}"),
                        )
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Data di ancoraggio ciclo (YYYY-MM-DD)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Riferimento UTC da cui si calcolano gli sfasamenti 0, 2, 4, 6 del ciclo di 8 giorni.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = anchorInput,
                        onValueChange = { anchorInput = it },
                        singleLine = true,
                        isError = parsedAnchor == null,
                        supportingText = if (parsedAnchor == null) {
                            { Text("Formato richiesto: YYYY-MM-DD") }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { parsedAnchor?.let(onUpdateAnchorDate) },
                        enabled = parsedAnchor != null && parsedAnchor.toIsoString() != config.anchorISO,
                    ) {
                        Text("Applica")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gestione Squadra — Operatori Jolly / Extra", style = MaterialTheme.typography.titleSmall)
                Text(
                    "I Jolly partono sempre in Riposo (RIP) e si aggiungono in fondo alla griglia senza alterare il ciclo H24 dei 4 titolari.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (jollyOps.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Nessun operatore Jolly configurato. Aggiungine uno qui sotto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        jollyOps.forEach { jollyOp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, OlimpicoGold.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("jolly_item_${jollyOp.id}"),
                            ) {
                                if (editingJollyId == jollyOp.id) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = editingJollyName,
                                            onValueChange = { editingJollyName = it },
                                            singleLine = true,
                                            label = { Text("Nome Jolly") },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("rename_jolly_input_${jollyOp.id}"),
                                        )
                                        IconButton(
                                            onClick = {
                                                onRenameOperator(jollyOp.id, editingJollyName)
                                                editingJollyId = null
                                            },
                                            modifier = Modifier.testTag("confirm_rename_jolly_${jollyOp.id}"),
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = "Salva nome")
                                        }
                                        IconButton(onClick = { editingJollyId = null }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Annulla rinomina")
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = jollyOp.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = "Base: RIP (Disponibile per extra/sostituzioni)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    editingJollyId = jollyOp.id
                                                    editingJollyName = jollyOp.name
                                                },
                                                modifier = Modifier.testTag("edit_jolly_name_${jollyOp.id}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = "Rinomina ${jollyOp.name}",
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveJolly(jollyOp.id) },
                                                modifier = Modifier.testTag("delete_jolly_${jollyOp.id}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = "Rimuovi ${jollyOp.name}",
                                                    tint = palette.alertRed,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OlimpicoGoldPrimaryButton(
                    onClick = onAddJolly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_jolly_operator_button"),
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "+ Aggiungi Operatore Jolly",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }

                FilledTonalButton(
                    onClick = onOpenBulkSwap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_bulk_swap_from_settings_button"),
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scambio Multiplo / in Blocco")
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Backup JSON (solo config + eccezioni)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Eccezioni salvate in memoria: ${config.overrides.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onExportJsonFile,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_json_button"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Esporta JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onImportJsonFile,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_json_button"),
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importa JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TextButton(
                    onClick = onShareJson,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Condividi JSON")
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onClearMonthOverrides,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Pulisci ${UtcDate.MONTH_NAMES_IT[selectedMonth - 1]}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onResetDefault,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Reset default", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
